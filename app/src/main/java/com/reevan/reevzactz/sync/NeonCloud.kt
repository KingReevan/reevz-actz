package com.reevan.reevzactz.sync

import com.reevan.reevzactz.data.Act
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate

/**
 * The production branch's public endpoints (`neon neon-auth status`, `neon data-api get`). Not
 * secrets: the Data API answers only a signed-in user's token, and row-level security limits that
 * to the user's own rows (`cloud/schema.sql`). No database credentials are ever in the app.
 */
const val NEON_AUTH_URL = "https://ep-steep-moon-bizw4lju.neonauth.c-5.ap-southeast-1.aws.neon.tech/neondb/auth"
const val NEON_DATA_API_URL = "https://ep-steep-moon-bizw4lju.apirest.c-5.ap-southeast-1.aws.neon.tech/neondb/rest/v1"

/**
 * A native app has no web origin, and Neon Auth wants one on sign-up; it trusts localhost origins
 * (`neon neon-auth domain allow-localhost`, on by default). If that is ever turned off, creating
 * an account from the app stops working (signing in still works).
 */
private const val APP_ORIGIN = "http://localhost"

/**
 * [CloudApi] over HTTPS with the platform's own HttpURLConnection and org.json — no extra
 * libraries. Neon Auth (Managed Better Auth) keeps the session in a cookie, which the app stores
 * and sends back itself; `get-session` answers with a short-lived JWT for the Data API.
 */
class NeonCloud(
    private val authUrl: String = NEON_AUTH_URL,
    private val dataUrl: String = NEON_DATA_API_URL,
) : CloudApi {

    override suspend fun signIn(email: String, password: String): CloudSession =
        session(auth("POST", "/sign-in/email", JSONObject().put("email", email).put("password", password)))

    override suspend fun signUp(email: String, password: String): CloudSession {
        // Neon Auth wants a name; the app never shows one.
        val body = JSONObject().put("email", email).put("password", password).put("name", email.substringBefore('@'))
        return session(auth("POST", "/sign-up/email", body))
    }

    override suspend fun signOut(cookie: String) {
        auth("POST", "/sign-out", JSONObject(), cookie)
    }

    override suspend fun token(cookie: String): CloudToken? {
        val reply = request("GET", "$authUrl/get-session", cookie = cookie, origin = APP_ORIGIN)
        if (reply.status == 401 || reply.body.trim() == "null") return null
        reply.orAuthError()
        val renewed = sessionCookie(reply.headers("set-cookie"))
        if (renewed == "") return null
        val jwt = reply.headers("set-auth-jwt").firstOrNull() ?: throw CloudError("The cloud sent no token. Try again.")
        // Neon's tokens last 15 minutes; if the expiry can't be read, assume less.
        return CloudToken(jwt, jwtExpiry(jwt) ?: Instant.now().plusSeconds(600), renewed)
    }

    override suspend fun push(jwt: String, acts: List<Act>) {
        val rows = JSONArray()
        acts.forEach { act ->
            rows.put(
                JSONObject()
                    .put("id", act.uuid)
                    .put("day", act.day.toString())
                    .put("position", act.position)
                    .put("text", act.text)
                    .put("done", act.done)
                    .put("deleted", act.deleted),
            )
        }
        // An upsert: new rows are added, ones the cloud has are overwritten (the latest wins).
        request("POST", "$dataUrl/acts", rows.toString(), jwt = jwt, prefer = "resolution=merge-duplicates,return=minimal")
            .orDataError()
    }

    override suspend fun pull(jwt: String, since: String?, fromDay: LocalDate, limit: Int): List<CloudAct> {
        val query = buildString {
            append("select=id,day,position,text,done,deleted,updated_at")
            append("&day=gte.").append(fromDay)
            if (since != null) append("&updated_at=gt.").append(URLEncoder.encode(since, "UTF-8"))
            append("&order=updated_at.asc,id.asc&limit=").append(limit)
        }
        val reply = request("GET", "$dataUrl/acts?$query", jwt = jwt).orDataError()
        val rows = JSONArray(reply.body)
        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            CloudAct(
                act = Act(
                    day = LocalDate.parse(row.getString("day")),
                    position = row.getInt("position"),
                    text = row.getString("text"),
                    done = row.getBoolean("done"),
                    uuid = row.getString("id"),
                    deleted = row.getBoolean("deleted"),
                ),
                updatedAt = row.getString("updated_at"),
            )
        }
    }

    // ---- HTTP ---------------------------------------------------------------------------------

    private class Reply(val status: Int, val body: String, private val headers: Map<String, List<String>>) {
        fun headers(name: String): List<String> = headers[name].orEmpty()
        val ok: Boolean get() = status in 200..299

        fun error(): Pair<String?, String?> = runCatching {
            val json = JSONObject(body)
            json.optString("code").ifEmpty { null } to json.optString("message").ifEmpty { null }
        }.getOrDefault(null to null)

        fun orAuthError(): Reply {
            if (ok) return this
            val (code, message) = error()
            throw CloudError(authErrorMessage(code, message, status))
        }

        fun orDataError(): Reply {
            if (ok) return this
            if (status == 401) throw SessionExpired()
            throw CloudError(error().second ?: "The cloud said no (error $status).")
        }
    }

    private suspend fun auth(method: String, path: String, body: JSONObject, cookie: String? = null): Reply =
        request(method, authUrl + path, body.toString(), cookie = cookie, origin = APP_ORIGIN).orAuthError()

    private fun session(reply: Reply): CloudSession {
        val cookie = sessionCookie(reply.headers("set-cookie"))?.ifEmpty { null }
            ?: throw CloudError("Signed in, but no session came back. Try again.")
        val user = JSONObject(reply.body).getJSONObject("user")
        return CloudSession(cookie = cookie, userId = user.getString("id"), email = user.getString("email"))
    }

    private suspend fun request(
        method: String,
        url: String,
        body: String? = null,
        cookie: String? = null,
        jwt: String? = null,
        origin: String? = null,
        prefer: String? = null,
    ): Reply = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            cookie?.let { connection.setRequestProperty("Cookie", it) }
            jwt?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            origin?.let { connection.setRequestProperty("Origin", it) }
            prefer?.let { connection.setRequestProperty("Prefer", it) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val headers = connection.headerFields
                .filterKeys { it != null }
                .entries
                .groupBy({ it.key.lowercase() }, { it.value })
                .mapValues { (_, values) -> values.flatten() }
            Reply(status, text, headers)
        } finally {
            connection.disconnect()
        }
    }
}
