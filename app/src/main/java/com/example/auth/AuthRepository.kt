package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.sync.FirestoreErrorHandler
import com.example.data.sync.OperationType
import com.example.security.NetworkPolicyGuard.withNetworkPolicyGuard
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AmAiUserProfile(
    val id: String = "",
    val fullName: String = "",
    val displayName: String = "",
    val email: String = "",
    val age: Int? = null,
    val avatarUrl: String = "",
    val phoneNumber: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val emailVerified: Boolean = false,
    val googleLinked: Boolean = false,
    val hasPassword: Boolean = false,
    val authProviders: List<String> = emptyList(),
    val primaryProvider: String = "google",
    val createdAt: String = "",
    val joinedAt: String = "",
    val updatedAt: String = "",
    val lastLoginAt: String = "",
    val loginCount: Int = 1
) {
    fun initials(): String {
        val clean = displayName.ifBlank { fullName }.trim()
        if (clean.isBlank()) return "AM"
        val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.US)
            clean.length >= 2 -> clean.take(2).uppercase(Locale.US)
            else -> clean.uppercase(Locale.US)
        }
    }

    fun formattedJoinedDate(): String {
        val raw = joinedAt.ifBlank { createdAt }
        if (raw.isBlank()) return "Today"
        return try {
            val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            val cleaned = raw.substringBefore('.').substringBefore('Z')
            val date = iso.parse(cleaned)
            if (date != null) {
                SimpleDateFormat("MMM dd, yyyy", Locale.US).format(date)
            } else raw.take(10)
        } catch (_: Exception) {
            raw.take(10).ifBlank { "Today" }
        }
    }
}

data class AuthUiState(
    val user: AmAiUserProfile? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val pendingVerificationEmail: String? = null,
    val previewCodeHint: String? = null,
    val lastSignInWasNewUser: Boolean = false,
    val pendingGreetingText: String? = null
)

class AuthRepository(
    context: Context,
    private val backendUrlProvider: () -> String
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .withNetworkPolicyGuard()
        .build()

    private val firebaseAuth: FirebaseAuth? by lazy {
        runCatching { Firebase.auth }.getOrNull()
    }

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = appContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }

    private val _state = MutableStateFlow(AuthUiState(user = restoreCachedProfile()))
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val _firebaseUserUid = MutableStateFlow<String?>(null)
    val firebaseUserUid: StateFlow<String?> = _firebaseUserUid.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val fbUser = auth.currentUser
        _firebaseUserUid.value = fbUser?.uid
        if (fbUser != null && _state.value.user == null) {
            val mapped = profileFromFirebaseUser(fbUser)
            cacheUserSession(mapped, prefs.getString(KEY_SESSION_TOKEN, "").orEmpty(), rememberMe = true)
            _state.value = _state.value.copy(user = mapped)
        }
    }

    init {
        firebaseAuth?.let { auth ->
            _firebaseUserUid.value = auth.currentUser?.uid
            auth.addAuthStateListener(authStateListener)
        }
        syncFromFirebaseUserIfAvailable()
    }

    fun currentFirebaseUid(): String? = _firebaseUserUid.value ?: firebaseAuth?.currentUser?.uid

    fun clearNotices() {
        _state.value = _state.value.copy(errorMessage = null, infoMessage = null)
    }

    fun consumePendingGreeting(): String? {
        val text = _state.value.pendingGreetingText
        if (text != null) {
            _state.value = _state.value.copy(pendingGreetingText = null)
        }
        return text
    }

    fun buildPersonalizedGreeting(user: AmAiUserProfile?, isFirstRegistration: Boolean = false): String {
        val name = (user?.displayName ?: user?.fullName ?: "").trim()
        if (name.isBlank()) {
            return "Hello Sir, welcome back. Shall I open your AM AI Dashboard?"
        }
        return if (isFirstRegistration) {
            "Hello $name, welcome to AM AI. Your personal AI assistant is ready."
        } else {
            "Hello $name, welcome back. How are you today?"
        }
    }

    suspend fun attemptSilentRestore() {
        val token = prefs.getString(KEY_SESSION_TOKEN, "").orEmpty()
        val baseUrl = resolveBackendUrl()
        if (token.isNotBlank() && baseUrl.isNotBlank()) {
            val res = withContext(Dispatchers.IO) {
                executeJsonRequest("$baseUrl/api/auth/me", method = "GET", sessionToken = token)
            }
            if (res.optBoolean("ok", false) && res.has("user")) {
                val restored = parseUser(res.getJSONObject("user"))
                cacheUserSession(restored, token, rememberMe = true)
                _state.value = _state.value.copy(user = restored)
                return
            }
        }
        syncFromFirebaseUserIfAvailable()
    }

    suspend fun trySilentGoogleSignIn(activityContext: Context): Boolean {
        if (_state.value.user != null && currentFirebaseUid() != null) return true
        return try {
            val webClientId = resolveGoogleWebClientId(activityContext) ?: return false
            val credentialContext = findActivity(activityContext) ?: activityContext
            val credentialManager = CredentialManager.create(credentialContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(credentialContext, request)
            val customCred = result.credential as? CustomCredential
            if (customCred?.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(customCred.data)
                completeGoogleSignIn(googleCred.idToken, rememberMe = true, silent = true)
            } else false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun signInWithGoogle(activityContext: Context, rememberMe: Boolean = true): Boolean {
        _state.value = _state.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
        return try {
            val webClientId = resolveGoogleWebClientId(activityContext)
            if (webClientId == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = "Google Sign-In is not configured: missing google_web_client_id in auth_config.xml."
                )
                return false
            }
            val credentialContext = findActivity(activityContext) ?: activityContext
            val credentialManager = CredentialManager.create(credentialContext)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()
            val result = credentialManager.getCredential(credentialContext, request)
            val customCred = result.credential as? CustomCredential
            if (customCred?.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(customCred.data)
                completeGoogleSignIn(googleCred.idToken, rememberMe = rememberMe, silent = false)
            } else {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = "Unsupported credential type returned by Google."
                )
                false
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google sign-in cancelled by user: ${e.message}")
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = activityContext.getString(R.string.auth_cancelled_notice)
            )
            false
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential available: ${e.message}")
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = "No Google account found on this device. Add a Google account or continue with Email."
            )
            false
        } catch (ex: GetCredentialException) {
            Log.e(TAG, "CredentialManager error during Google sign-in", ex)
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = ex.message ?: "Google Sign-In could not complete."
            )
            false
        } catch (e: CancellationException) {
            throw e
        } catch (ex: Exception) {
            Log.e(TAG, "Unexpected Google sign-in failure", ex)
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = ex.message ?: "Unexpected Google Sign-In failure."
            )
            false
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    private suspend fun completeGoogleSignIn(
        idToken: String,
        rememberMe: Boolean,
        silent: Boolean
    ): Boolean {
        var firebaseIsNew = false
        var fbProfile: AmAiUserProfile? = null
        val auth = firebaseAuth
        if (auth != null) {
            val authResult = runCatching {
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            }.getOrNull()
            val fbUser = authResult?.user ?: auth.currentUser
            if (fbUser != null) {
                firebaseIsNew = authResult?.additionalUserInfo?.isNewUser == true
                syncUserDocToFirestore(fbUser.uid, fbUser.displayName ?: fbUser.email?.substringBefore('@') ?: "AM AI User")
                fbProfile = profileFromFirebaseUser(fbUser)
            }
        }

        val baseUrl = resolveBackendUrl()
        if (baseUrl.isNotBlank()) {
            val body = JSONObject().apply {
                put("idToken", idToken)
                put("rememberMe", rememberMe)
            }
            val backendRes = withContext(Dispatchers.IO) {
                executeJsonRequest("$baseUrl/api/auth/google", "POST", body)
            }
            if (backendRes.optBoolean("ok", false) && backendRes.has("user")) {
                val user = parseUser(backendRes.getJSONObject("user"))
                val token = backendRes.optString("token", "")
                val isNew = backendRes.optBoolean("isNewUser", firebaseIsNew)
                cacheUserSession(user, token, rememberMe)
                _state.value = _state.value.copy(
                    user = user,
                    isLoading = false,
                    errorMessage = null,
                    lastSignInWasNewUser = isNew,
                    pendingGreetingText = if (silent) null else buildPersonalizedGreeting(user, isNew)
                )
                return true
            }
            if (fbProfile == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = backendRes.optString("error", "Google authentication failed.")
                )
                return false
            }
        }

        if (fbProfile != null) {
            cacheUserSession(fbProfile, "", rememberMe)
            _state.value = _state.value.copy(
                user = fbProfile,
                isLoading = false,
                errorMessage = null,
                lastSignInWasNewUser = firebaseIsNew,
                pendingGreetingText = if (silent) null else buildPersonalizedGreeting(fbProfile, firebaseIsNew)
            )
            return true
        }

        _state.value = _state.value.copy(
            isLoading = false,
            errorMessage = "Configure BACKEND_URL or Firebase to complete Google Sign-In."
        )
        return false
    }

    suspend fun registerWithEmail(
        fullName: String,
        email: String,
        age: Int,
        password: String,
        confirmPassword: String,
        avatarUrl: String = "",
        phoneNumber: String = "",
        dateOfBirth: String = "",
        gender: String = ""
    ): Boolean {
        val baseUrl = resolveBackendUrl()
        if (baseUrl.isBlank()) {
            _state.value = _state.value.copy(errorMessage = "Server URL is not configured for Email Sign-Up.")
            return false
        }
        _state.value = _state.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
        val body = JSONObject().apply {
            put("fullName", fullName.trim())
            put("email", email.trim())
            put("age", age)
            put("password", password)
            put("confirmPassword", confirmPassword)
            if (avatarUrl.isNotBlank()) put("avatarUrl", avatarUrl.trim())
            if (phoneNumber.isNotBlank()) put("phoneNumber", phoneNumber.trim())
            if (dateOfBirth.isNotBlank()) put("dateOfBirth", dateOfBirth.trim())
            if (gender.isNotBlank()) put("gender", gender.trim())
        }
        val res = withContext(Dispatchers.IO) {
            executeJsonRequest("$baseUrl/api/auth/register", "POST", body)
        }
        return if (res.optBoolean("ok", false)) {
            _state.value = _state.value.copy(
                isLoading = false,
                pendingVerificationEmail = res.optString("email", email.trim()),
                previewCodeHint = res.optString("previewCode", "").ifBlank { null },
                infoMessage = res.optString("message", "Verification code sent to your email.")
            )
            true
        } else {
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = res.optString("error", "Could not create account.")
            )
            false
        }
    }

    suspend fun verifyEmailCode(email: String, code: String, rememberMe: Boolean = true): Boolean {
        val baseUrl = resolveBackendUrl()
        if (baseUrl.isBlank()) return false
        _state.value = _state.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
        val body = JSONObject().apply {
            put("email", email.trim())
            put("code", code.trim())
            put("rememberMe", rememberMe)
        }
        val res = withContext(Dispatchers.IO) {
            executeJsonRequest("$baseUrl/api/auth/verify-email", "POST", body)
        }
        return if (res.optBoolean("ok", false) && res.has("user")) {
            val user = parseUser(res.getJSONObject("user"))
            val token = res.optString("token", "")
            val isNew = res.optBoolean("isNewUser", true)
            cacheUserSession(user, token, rememberMe)
            _state.value = _state.value.copy(
                user = user,
                isLoading = false,
                pendingVerificationEmail = null,
                previewCodeHint = null,
                lastSignInWasNewUser = isNew,
                pendingGreetingText = buildPersonalizedGreeting(user, isNew)
            )
            true
        } else {
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = res.optString("error", "Invalid or expired verification code.")
            )
            false
        }
    }

    suspend fun resendVerification(email: String): Boolean {
        val baseUrl = resolveBackendUrl()
        if (baseUrl.isBlank()) return false
        _state.value = _state.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
        val res = withContext(Dispatchers.IO) {
            executeJsonRequest("$baseUrl/api/auth/resend-verification", "POST", JSONObject().put("email", email.trim()))
        }
        return if (res.optBoolean("ok", false)) {
            _state.value = _state.value.copy(
                isLoading = false,
                previewCodeHint = res.optString("previewCode", "").ifBlank { null },
                infoMessage = res.optString("message", "Verification code resent.")
            )
            true
        } else {
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = res.optString("error", "Could not resend code.")
            )
            false
        }
    }

    suspend fun loginWithEmail(email: String, password: String, rememberMe: Boolean = true): Boolean {
        val baseUrl = resolveBackendUrl()
        if (baseUrl.isBlank()) {
            _state.value = _state.value.copy(errorMessage = "Server URL is required for Email Sign-In.")
            return false
        }
        _state.value = _state.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("rememberMe", rememberMe)
        }
        val res = withContext(Dispatchers.IO) {
            executeJsonRequest("$baseUrl/api/auth/login", "POST", body)
        }
        return if (res.optBoolean("ok", false) && res.has("user")) {
            val user = parseUser(res.getJSONObject("user"))
            val token = res.optString("token", "")
            cacheUserSession(user, token, rememberMe)
            _state.value = _state.value.copy(
                user = user,
                isLoading = false,
                pendingVerificationEmail = null,
                lastSignInWasNewUser = false,
                pendingGreetingText = buildPersonalizedGreeting(user, false)
            )
            true
        } else {
            val code = res.optString("code", "")
            _state.value = _state.value.copy(
                isLoading = false,
                pendingVerificationEmail = if (code == "EMAIL_NOT_VERIFIED") email.trim() else null,
                errorMessage = res.optString("error", "Sign-in failed.")
            )
            false
        }
    }

    suspend fun forgotPassword(email: String): Boolean {
        val baseUrl = resolveBackendUrl()
        if (baseUrl.isBlank()) return false
        _state.value = _state.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
        val res = withContext(Dispatchers.IO) {
            executeJsonRequest("$baseUrl/api/auth/forgot-password", "POST", JSONObject().put("email", email.trim()))
        }
        return if (res.optBoolean("ok", false)) {
            _state.value = _state.value.copy(
                isLoading = false,
                previewCodeHint = res.optString("previewCode", "").ifBlank { null },
                infoMessage = res.optString("message", "Password reset code sent.")
            )
            true
        } else {
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = res.optString("error", "Could not start password reset.")
            )
            false
        }
    }

    suspend fun resetPassword(
        email: String,
        code: String,
        newPassword: String,
        confirmPassword: String
    ): Boolean {
        val baseUrl = resolveBackendUrl()
        if (baseUrl.isBlank()) return false
        _state.value = _state.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
        val body = JSONObject().apply {
            put("email", email.trim())
            put("code", code.trim())
            put("newPassword", newPassword)
            put("confirmPassword", confirmPassword)
        }
        val res = withContext(Dispatchers.IO) {
            executeJsonRequest("$baseUrl/api/auth/reset-password", "POST", body)
        }
        return if (res.optBoolean("ok", false)) {
            _state.value = _state.value.copy(
                isLoading = false,
                previewCodeHint = null,
                infoMessage = res.optString("message", "Password updated. You can now sign in.")
            )
            true
        } else {
            _state.value = _state.value.copy(
                isLoading = false,
                errorMessage = res.optString("error", "Password reset failed.")
            )
            false
        }
    }

    suspend fun updateProfile(
        displayName: String,
        age: Int? = null,
        avatarUrl: String? = null,
        phoneNumber: String? = null,
        dateOfBirth: String? = null,
        gender: String? = null
    ): Boolean {
        val current = _state.value.user ?: return false
        val cleanName = displayName.trim()
        if (cleanName.length < 2) {
            _state.value = _state.value.copy(errorMessage = "Display name must be at least 2 characters.")
            return false
        }
        _state.value = _state.value.copy(isLoading = true, errorMessage = null, infoMessage = null)

        // 1. Update Firebase Auth + Firestore profile if signed in with Firebase
        val fbUser = firebaseAuth?.currentUser
        if (fbUser != null) {
            runCatching {
                val req = UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
                fbUser.updateProfile(req).await()
                syncUserDocToFirestore(fbUser.uid, cleanName)
            }
        }

        // 2. Update backend persistent store when signed in with session token
        val token = prefs.getString(KEY_SESSION_TOKEN, "").orEmpty()
        val baseUrl = resolveBackendUrl()
        if (token.isNotBlank() && baseUrl.isNotBlank()) {
            val body = JSONObject().apply {
                put("fullName", cleanName)
                put("displayName", cleanName)
                if (age != null) put("age", age)
                if (avatarUrl != null) put("avatarUrl", avatarUrl)
                if (phoneNumber != null) put("phoneNumber", phoneNumber)
                if (dateOfBirth != null) put("dateOfBirth", dateOfBirth)
                if (gender != null) put("gender", gender)
            }
            val res = withContext(Dispatchers.IO) {
                executeJsonRequest("$baseUrl/api/auth/profile", "PATCH", body, sessionToken = token)
            }
            if (res.optBoolean("ok", false) && res.has("user")) {
                val updated = parseUser(res.getJSONObject("user"))
                cacheUserSession(updated, token, rememberMe = true)
                _state.value = _state.value.copy(
                    user = updated,
                    isLoading = false,
                    infoMessage = "Profile updated."
                )
                return true
            } else if (fbUser == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = res.optString("error", "Could not update profile.")
                )
                return false
            }
        }

        // Fallback local/Firebase update when standalone
        val updatedLocal = current.copy(
            fullName = cleanName,
            displayName = cleanName,
            age = age ?: current.age,
            avatarUrl = avatarUrl ?: current.avatarUrl,
            phoneNumber = phoneNumber ?: current.phoneNumber,
            dateOfBirth = dateOfBirth ?: current.dateOfBirth,
            gender = gender ?: current.gender
        )
        cacheUserSession(updatedLocal, token, rememberMe = true)
        _state.value = _state.value.copy(
            user = updatedLocal,
            isLoading = false,
            infoMessage = "Profile name updated."
        )
        return true
    }

    suspend fun logout(onBeforeSignOut: (suspend () -> Unit)? = null) {
        val token = prefs.getString(KEY_SESSION_TOKEN, "").orEmpty()
        val baseUrl = resolveBackendUrl()
        if (token.isNotBlank() && baseUrl.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    executeJsonRequest("$baseUrl/api/auth/logout", "POST", JSONObject(), sessionToken = token)
                }
            }
        }
        withContext(NonCancellable) {
            runCatching { onBeforeSignOut?.invoke() }
            runCatching {
                CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
            }
            runCatching { firebaseAuth?.signOut() }
        }
        _firebaseUserUid.value = null
        clearCachedSession()
        _state.value = AuthUiState(user = null)
    }

    suspend fun deleteAccount(
        password: String = "",
        onBeforeDelete: (suspend (String) -> Unit)? = null
    ): Boolean {
        val token = prefs.getString(KEY_SESSION_TOKEN, "").orEmpty()
        val baseUrl = resolveBackendUrl()
        _state.value = _state.value.copy(isLoading = true, errorMessage = null)
        if (token.isNotBlank() && baseUrl.isNotBlank()) {
            val res = withContext(Dispatchers.IO) {
                executeJsonRequest(
                    "$baseUrl/api/auth/account",
                    "DELETE",
                    JSONObject().put("password", password),
                    sessionToken = token
                )
            }
            if (!res.optBoolean("ok", false)) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = res.optString("error", "Could not delete account.")
                )
                return false
            }
        }
        val fbUser = firebaseAuth?.currentUser
        if (fbUser != null) {
            withContext(NonCancellable) {
                runCatching { onBeforeDelete?.invoke(fbUser.uid) }
                try {
                    firestore?.collection("users")?.document(fbUser.uid)?.delete()?.await()
                } catch (e: Exception) {
                    FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, "users/${fbUser.uid}")
                }
                runCatching { fbUser.delete().await() }
            }
        }
        withContext(NonCancellable) {
            runCatching {
                CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
            }
            runCatching { firebaseAuth?.signOut() }
        }
        _firebaseUserUid.value = null
        clearCachedSession()
        _state.value = AuthUiState(user = null, infoMessage = "Account deleted cleanly.")
        return true
    }

    private fun syncFromFirebaseUserIfAvailable() {
        val fbUser = firebaseAuth?.currentUser ?: return
        if (_state.value.user == null) {
            val mapped = profileFromFirebaseUser(fbUser)
            cacheUserSession(mapped, prefs.getString(KEY_SESSION_TOKEN, "").orEmpty(), rememberMe = true)
            _state.value = _state.value.copy(user = mapped)
        }
    }

    private suspend fun syncUserDocToFirestore(uid: String, displayName: String) {
        val db = firestore ?: return
        val path = "users/$uid"
        var op = OperationType.GET
        try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val cleanName = displayName.trim().ifBlank { "AM AI User" }.take(100)
            if (!snap.exists()) {
                op = OperationType.CREATE
                val payload = hashMapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "lastSyncAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                op = OperationType.UPDATE
                val updates = hashMapOf<String, Any>(
                    "displayName" to cleanName,
                    "lastSyncAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, op, path)
        }
    }

    private fun profileFromFirebaseUser(fbUser: com.google.firebase.auth.FirebaseUser): AmAiUserProfile {
        val createdMs = fbUser.metadata?.creationTimestamp ?: System.currentTimeMillis()
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date(createdMs))
        val name = fbUser.displayName?.takeIf { it.isNotBlank() }
            ?: fbUser.email?.substringBefore('@')
            ?: "AM AI User"
        return AmAiUserProfile(
            id = fbUser.uid,
            fullName = name,
            displayName = name,
            email = fbUser.email.orEmpty(),
            avatarUrl = fbUser.photoUrl?.toString().orEmpty(),
            emailVerified = true,
            googleLinked = true,
            hasPassword = false,
            authProviders = listOf("google"),
            primaryProvider = "google",
            createdAt = iso,
            joinedAt = iso,
            updatedAt = iso
        )
    }

    private fun resolveBackendUrl(): String =
        backendUrlProvider().trim().trimEnd('/')

    private fun executeJsonRequest(
        url: String,
        method: String,
        body: JSONObject? = null,
        sessionToken: String = ""
    ): JSONObject {
        return try {
            val builder = Request.Builder().url(url)
            if (sessionToken.isNotBlank()) {
                builder.addHeader("X-AM-Auth-Token", sessionToken)
            }
            when (method) {
                "GET" -> builder.get()
                "DELETE" -> builder.delete((body?.toString() ?: "{}").toRequestBody(jsonMediaType))
                "PATCH" -> builder.patch((body?.toString() ?: "{}").toRequestBody(jsonMediaType))
                else -> builder.post((body?.toString() ?: "{}").toRequestBody(jsonMediaType))
            }
            client.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (raw.isNotBlank()) JSONObject(raw) else JSONObject().put("ok", response.isSuccessful)
            }
        } catch (ex: Exception) {
            JSONObject()
                .put("ok", false)
                .put("error", ex.message ?: "Network error contacting AM AI server.")
        }
    }

    private fun parseUser(json: JSONObject): AmAiUserProfile {
        val providers = mutableListOf<String>()
        val arr = json.optJSONArray("authProviders") ?: JSONArray()
        for (i in 0 until arr.length()) {
            arr.optString(i)?.takeIf { it.isNotBlank() }?.let { providers.add(it) }
        }
        val name = json.optString("displayName", json.optString("fullName", "AM AI User"))
        val joined = json.optString("joinedAt", json.optString("createdAt", ""))
        return AmAiUserProfile(
            id = json.optString("id", ""),
            fullName = json.optString("fullName", name),
            displayName = name,
            email = json.optString("email", ""),
            age = if (json.isNull("age")) null else json.optInt("age"),
            avatarUrl = json.optString("avatarUrl", ""),
            phoneNumber = json.optString("phoneNumber", ""),
            dateOfBirth = json.optString("dateOfBirth", ""),
            gender = json.optString("gender", ""),
            emailVerified = json.optBoolean("emailVerified", true),
            googleLinked = json.optBoolean("googleLinked", false),
            hasPassword = json.optBoolean("hasPassword", false),
            authProviders = providers.ifEmpty { listOf("email") },
            primaryProvider = json.optString("primaryProvider", "email"),
            createdAt = json.optString("createdAt", joined),
            joinedAt = joined,
            updatedAt = json.optString("updatedAt", joined),
            lastLoginAt = json.optString("lastLoginAt", joined),
            loginCount = json.optInt("loginCount", 1)
        )
    }

    private fun cacheUserSession(user: AmAiUserProfile, token: String, rememberMe: Boolean) {
        if (!rememberMe) {
            prefs.edit().remove(KEY_SESSION_TOKEN).remove(KEY_CACHED_PROFILE_JSON).apply()
            return
        }
        val json = JSONObject().apply {
            put("id", user.id)
            put("fullName", user.fullName)
            put("displayName", user.displayName)
            put("email", user.email)
            if (user.age != null) put("age", user.age)
            put("avatarUrl", user.avatarUrl)
            put("phoneNumber", user.phoneNumber)
            put("dateOfBirth", user.dateOfBirth)
            put("gender", user.gender)
            put("emailVerified", user.emailVerified)
            put("googleLinked", user.googleLinked)
            put("hasPassword", user.hasPassword)
            put("authProviders", JSONArray(user.authProviders))
            put("primaryProvider", user.primaryProvider)
            put("createdAt", user.createdAt)
            put("joinedAt", user.joinedAt)
            put("updatedAt", user.updatedAt)
        }
        prefs.edit()
            .putString(KEY_CACHED_PROFILE_JSON, json.toString())
            .apply {
                if (token.isNotBlank()) putString(KEY_SESSION_TOKEN, token)
            }
            .apply()
    }

    private fun restoreCachedProfile(): AmAiUserProfile? {
        val raw = prefs.getString(KEY_CACHED_PROFILE_JSON, "").orEmpty()
        if (raw.isBlank()) return null
        return runCatching { parseUser(JSONObject(raw)) }.getOrNull()
    }

    fun getSessionToken(): String = prefs.getString(KEY_SESSION_TOKEN, "").orEmpty()

    private fun clearCachedSession() {
        prefs.edit().remove(KEY_SESSION_TOKEN).remove(KEY_CACHED_PROFILE_JSON).apply()
    }

    companion object {
        private const val TAG = "Auth"
        private const val AUTH_PREFS = "am_ai_auth_prefs_v1"
        private const val KEY_SESSION_TOKEN = "session_token"
        private const val KEY_CACHED_PROFILE_JSON = "cached_profile_json"

        fun resolveGoogleWebClientId(context: Context): String? {
            val configured = runCatching {
                context.getString(R.string.google_web_client_id).trim()
            }.getOrNull().orEmpty()
            return configured.takeIf { isValidGoogleWebClientId(it) }
        }

        fun isValidGoogleWebClientId(value: String): Boolean {
            val clean = value.trim()
            if (clean.isBlank()) return false
            if (clean.equals("UNSET", ignoreCase = true)) return false
            if (clean.startsWith("MY_", ignoreCase = true)) return false
            return clean.endsWith(".apps.googleusercontent.com", ignoreCase = true)
        }
    }
}
