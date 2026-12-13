package com.reevan.reevzactz.sync

import java.time.Instant
import java.time.OffsetDateTime
import java.util.Base64

/*
 * The pure parts of talking to Neon, pinned by CloudFormatTest: reading what comes back, and
 * where the next pull starts.
 */

/**
 * The session cookie among [setCookies] (`Set-Cookie` values) as `name=value`, to send back as
 * it came. "" if Neon Auth cleared it (the session ended); null if there is none.
 */
fun sessionCookie(setCookies: List<String>): String? =
    setCookies
        .map { it.substringBefore(';').trim() }
        .firstOrNull { it.substringBefore('=').endsWith(".session_token") }
        ?.let { pair -> if (pair.substringAfter('=').isEmpty()) "" else pair }

/** When [jwt] runs out (its `exp`), or null if it can't be read. */
fun jwtExpiry(jwt: String): Instant? = runCatching {
    val payload = String(Base64.getUrlDecoder().decode(jwt.split('.')[1]))
    Regex(""""exp"\s*:\s*(\d+)""").find(payload)?.groupValues?.get(1)?.toLong()?.let(Instant::ofEpochSecond)
}.getOrNull()

/** What to show when Neon Auth turns a sign-in down: its error [code], [message] and HTTP [status]. */
fun authErrorMessage(code: String?, message: String?, status: Int): String = when {
    code == "INVALID_EMAIL_OR_PASSWORD" -> "Wrong email or password."
    code != null && code.startsWith("USER_ALREADY_EXISTS") -> "There's already an account with that email. Sign in instead."
    code == "PASSWORD_TOO_SHORT" -> "The password needs at least 8 characters."
    code == "PASSWORD_TOO_LONG" -> "That password is too long."
    code == "INVALID_EMAIL" -> "That doesn't look like an email address."
    status == 429 -> "Too many tries. Wait a minute and try again."
    !message.isNullOrBlank() -> message
    else -> "The cloud said no (error $status). Try again."
}

/**
 * Pulls overlap the last one by this much: a change stamped just before the newest one seen may
 * have been saved (committed) just after it was read. Pulling a change twice does nothing.
 */
const val PULL_OVERLAP_SECONDS = 10L

/** Where the next pull starts, given the newest change seen ([cursor], the cloud's `updated_at`). */
fun pullFrom(cursor: String): String = OffsetDateTime.parse(cursor).minusSeconds(PULL_OVERLAP_SECONDS).toString()

/** The later of two `updated_at`s; [cursor] may be null (nothing seen yet). */
fun laterOf(cursor: String?, seen: String): String =
    if (cursor == null || OffsetDateTime.parse(seen).isAfter(OffsetDateTime.parse(cursor))) seen else cursor
