package com.reevan.reevzactz

import com.reevan.reevzactz.sync.authErrorMessage
import com.reevan.reevzactz.sync.jwtExpiry
import com.reevan.reevzactz.sync.laterOf
import com.reevan.reevzactz.sync.pullFrom
import com.reevan.reevzactz.sync.sessionCookie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Base64

/** Reading what Neon sends back, and where pulls start (sync/CloudFormat.kt). */
class CloudFormatTest {

    @Test
    fun sessionCookie_isTheSessionTokenPair_asSent() {
        val headers = listOf(
            "other=1; Path=/",
            "__Secure-neon-auth.session_token=abc.def%2B; Max-Age=604800; Path=/; HttpOnly; Secure; SameSite=None",
        )
        assertEquals("__Secure-neon-auth.session_token=abc.def%2B", sessionCookie(headers))
        // Cleared: the session has ended.
        assertEquals("", sessionCookie(listOf("__Secure-neon-auth.session_token=; Max-Age=0; Path=/")))
        assertNull(sessionCookie(listOf("other=1")))
        assertNull(sessionCookie(emptyList()))
    }

    @Test
    fun jwtExpiry_readsExp() {
        fun part(json: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
        val jwt = part("""{"alg":"EdDSA"}""") + "." + part("""{"sub":"u1","role":"authenticated","exp":1797148674}""") + ".sig"
        assertEquals(Instant.ofEpochSecond(1797148674), jwtExpiry(jwt))
        assertNull(jwtExpiry("not a jwt"))
    }

    @Test
    fun authErrors_readAsPlainWords() {
        assertEquals("Wrong email or password.", authErrorMessage("INVALID_EMAIL_OR_PASSWORD", "Invalid email or password", 401))
        assertEquals(
            "There's already an account with that email. Sign in instead.",
            authErrorMessage("USER_ALREADY_EXISTS_USE_ANOTHER_EMAIL", "User already exists. Use another email.", 422),
        )
        assertEquals("The password needs at least 8 characters.", authErrorMessage("PASSWORD_TOO_SHORT", null, 400))
        assertEquals("Too many tries. Wait a minute and try again.", authErrorMessage(null, null, 429))
        assertEquals("Something odd", authErrorMessage("ODD", "Something odd", 400))
        assertEquals("The cloud said no (error 500). Try again.", authErrorMessage(null, null, 500))
    }

    @Test
    fun pulls_overlapTheLastOne_andTheCursorNeverGoesBack() {
        val seen = "2026-12-13T07:42:57.661631+00:00"
        assertEquals(
            OffsetDateTime.parse(seen).minusSeconds(10).toInstant(),
            OffsetDateTime.parse(pullFrom(seen)).toInstant(),
        )
        val later = "2026-12-13T07:43:00.000001+00:00"
        assertEquals(later, laterOf(seen, later))
        assertEquals(later, laterOf(later, seen))
        assertEquals(seen, laterOf(null, seen))
    }
}
