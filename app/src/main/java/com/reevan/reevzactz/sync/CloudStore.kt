package com.reevan.reevzactz.sync

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * What the phone keeps about the cloud, in the app's private preferences (never backed up:
 * `data_extraction_rules`): the signed-in session and where the next pull starts. Never the
 * password, and never the short-lived JWT. Written in the background (`apply`): if the app dies
 * first, the next sync just pulls again, or asks to sign in again.
 */
class CloudStore(private val prefs: SharedPreferences) {

    val session: CloudSession?
        get() {
            val cookie = prefs.getString(COOKIE, null) ?: return null
            return CloudSession(cookie, prefs.getString(USER_ID, "").orEmpty(), prefs.getString(EMAIL, "").orEmpty())
        }

    /** The email last signed in with, to offer when signing in again. */
    val lastEmail: String get() = prefs.getString(EMAIL, "").orEmpty()

    /** The newest cloud `updated_at` seen; null before the first pull. */
    var cursor: String?
        get() = prefs.getString(CURSOR, null)
        set(value) = prefs.edit { putString(CURSOR, value) }

    /** A new session: everything is pulled afresh. */
    fun signedIn(session: CloudSession) {
        prefs.edit {
            putString(COOKIE, session.cookie)
            putString(USER_ID, session.userId)
            putString(EMAIL, session.email)
            remove(CURSOR)
        }
    }

    fun renewCookie(cookie: String) {
        prefs.edit { putString(COOKIE, cookie) }
    }

    /** Forgets the session (the email stays, to offer next time). */
    fun signedOut() {
        prefs.edit {
            remove(COOKIE)
            remove(USER_ID)
            remove(CURSOR)
        }
    }

    private companion object {
        const val COOKIE = "session_cookie"
        const val USER_ID = "user_id"
        const val EMAIL = "email"
        const val CURSOR = "pull_cursor"
    }
}
