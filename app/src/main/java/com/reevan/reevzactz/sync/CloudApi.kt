package com.reevan.reevzactz.sync

import com.reevan.reevzactz.data.Act
import java.time.Instant
import java.time.LocalDate

/**
 * The cloud as the app sees it: Neon Auth for signing in, the Neon Data API for the activities
 * ([NeonCloud]). An interface so CloudSyncTest can stand in for it.
 *
 * Failures: [CloudError] carries a message to show; [SessionExpired] means the JWT ran out
 * mid-sync; anything else (an IOException) means the cloud couldn't be reached.
 */
interface CloudApi {

    suspend fun signIn(email: String, password: String): CloudSession

    suspend fun signUp(email: String, password: String): CloudSession

    /** Ends [cookie]'s session in the cloud. */
    suspend fun signOut(cookie: String)

    /** A fresh JWT for [cookie]'s session (which this also keeps alive), or null if it has ended. */
    suspend fun token(cookie: String): CloudToken?

    /** Saves [acts] in the cloud as they are here — added, changed or removed (`deleted`). */
    suspend fun push(jwt: String, acts: List<Act>)

    /**
     * Up to [limit] activities of days from [fromDay] on, changed in the cloud after [since]
     * (an `updated_at`; null for all), oldest change first.
     */
    suspend fun pull(jwt: String, since: String?, fromDay: LocalDate, limit: Int): List<CloudAct>
}

/** A signed-in session: [cookie] is Neon Auth's session token, kept on the phone. */
data class CloudSession(val cookie: String, val userId: String, val email: String)

/** A Data API token and when it runs out. [cookie] is set when Neon Auth renewed the session's. */
data class CloudToken(val jwt: String, val expiresAt: Instant, val cookie: String? = null)

/** An activity as the cloud has it, and when it last changed there (the cloud's clock). */
data class CloudAct(val act: Act, val updatedAt: String)

/** Something the cloud refused, with [message] fit to show. */
class CloudError(message: String) : Exception(message)

/** The Data API turned the JWT down (it expired); a fresh one is needed. */
class SessionExpired : Exception()
