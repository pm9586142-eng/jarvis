package com.example.data.sync

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"

    fun buildStructuredErrorJson(
        exception: Throwable,
        operationType: OperationType,
        path: String?
    ): String {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val providerArray = JSONArray().apply {
            currentUser?.providerData?.forEach { info ->
                put(JSONObject().apply {
                    put("providerId", info.providerId)
                    put("displayName", info.displayName ?: JSONObject.NULL)
                    put("email", info.email ?: JSONObject.NULL)
                    put("photoUrl", info.photoUrl?.toString() ?: JSONObject.NULL)
                })
            }
        }
        val authInfo = JSONObject().apply {
            put("userId", currentUser?.uid ?: JSONObject.NULL)
            put("email", currentUser?.email ?: JSONObject.NULL)
            put("emailVerified", currentUser?.isEmailVerified ?: false)
            put("isAnonymous", currentUser?.isAnonymous ?: false)
            put("tenantId", currentUser?.tenantId ?: JSONObject.NULL)
            put("providerInfo", providerArray)
        }
        val payload = JSONObject().apply {
            put("error", exception.message ?: exception::class.java.simpleName)
            put("operationType", operationType.name.lowercase())
            put("path", path ?: JSONObject.NULL)
            put("authInfo", authInfo)
        }
        return payload.toString()
    }

    fun handleFirestoreError(
        exception: Throwable,
        operationType: OperationType,
        path: String?
    ): String {
        val json = buildStructuredErrorJson(exception, operationType, path)
        Log.e(TAG, "Firestore Error: $json")
        return toUserFriendlyMessage(exception)
    }

    fun toUserFriendlyMessage(exception: Throwable): String {
        val firestoreEx = exception as? FirebaseFirestoreException
            ?: exception.cause as? FirebaseFirestoreException
        return when (firestoreEx?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Cloud permission denied. Sign in again with Google to resume sync."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Authentication expired. Sign in with Google to sync cloud data."
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Cloud sync temporarily unavailable offline; changes remain queued locally."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                "Cloud sync quota reached temporarily; retrying later."
            else -> exception.message?.take(140)?.ifBlank { null }
                ?: "Unable to complete cloud sync right now."
        }
    }
}
