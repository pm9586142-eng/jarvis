package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.AmAiUserProfile
import com.example.auth.AuthRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthAndProfileTest {

    @Test
    fun personalizedGreeting_formatsRegistrationAndReturningMessages() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AuthRepository(context) { "https://jarvis-gray-three-59.vercel.app" }
        val user = AmAiUserProfile(
            id = "usr_1",
            fullName = "Alex Mercer",
            displayName = "Alex Mercer",
            email = "alex@example.com",
            joinedAt = "2026-06-01T10:00:00Z"
        )

        val firstGreeting = repo.buildPersonalizedGreeting(user, isFirstRegistration = true)
        assertEquals(
            "Hello Alex Mercer, welcome to AM AI. Your personal AI assistant is ready.",
            firstGreeting
        )

        val returningGreeting = repo.buildPersonalizedGreeting(user, isFirstRegistration = false)
        assertEquals(
            "Hello Alex Mercer, welcome back. How are you today?",
            returningGreeting
        )

        val fallbackGreeting = repo.buildPersonalizedGreeting(null, isFirstRegistration = false)
        assertEquals(
            "Hello Sir, welcome back. Shall I open your AM AI Dashboard?",
            fallbackGreeting
        )
    }

    @Test
    fun userProfile_computesInitialsAndJoinedDateCleanly() {
        val multi = AmAiUserProfile(displayName = "Nova Stark", joinedAt = "2026-06-01T10:00:00Z")
        assertEquals("NS", multi.initials())
        assertEquals("Jun 01, 2026", multi.formattedJoinedDate())

        val single = AmAiUserProfile(displayName = "Nova", joinedAt = "")
        assertEquals("NO", single.initials())
        assertEquals("Today", single.formattedJoinedDate())
    }

    @Test
    fun authRepository_resolvesAppOwnedWebClientIdAndEnforcesSafeFirebaseAuth() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resolvedClientId = AuthRepository.resolveGoogleWebClientId(context)
        assertTrue(
            "Expected app-owned google_web_client_id from auth_config.xml",
            !resolvedClientId.isNullOrBlank() && resolvedClientId.endsWith(".apps.googleusercontent.com")
        )
        assertFalse(AuthRepository.isValidGoogleWebClientId("UNSET"))
        assertFalse(AuthRepository.isValidGoogleWebClientId("MY_CLIENT_ID"))
        assertFalse(AuthRepository.isValidGoogleWebClientId(""))

        val authRepoFile = File("app/src/main/java/com/example/auth/AuthRepository.kt")
            .takeIf { it.exists() }
            ?: File("src/main/java/com/example/auth/AuthRepository.kt")
        val content = authRepoFile.readText()

        assertTrue(content.contains("GetSignInWithGoogleOption"))
        assertTrue(content.contains("GetGoogleIdOption"))
        assertTrue(content.contains("R.string.google_web_client_id"))
        assertFalse("Must not depend on plugin-generated default_web_client_id", content.contains("default_web_client_id"))
        assertTrue(content.contains("R.string.firestore_database_id"))
        assertTrue(content.contains("GetCredentialCancellationException"))

        assertFalse(
            "Must never hardcode OAuth client ID in source",
            Regex("""\d+-[a-z0-9]+\.apps\.googleusercontent\.com""").containsMatchIn(content)
        )
        assertFalse("Anonymous Firebase Auth is prohibited", content.contains("signInAnonymously"))
        assertFalse("Firebase signInWithEmailAndPassword must not be used directly", content.contains("signInWithEmailAndPassword"))
    }
}
