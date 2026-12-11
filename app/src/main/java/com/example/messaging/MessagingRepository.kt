package com.example.messaging

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import com.example.R
import com.example.data.sync.FirestoreErrorHandler
import com.example.data.sync.OperationType
import com.example.security.NetworkPolicyGuard.withNetworkPolicyGuard
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class MessagingRepository(
    context: Context,
    private val backendUrlProvider: () -> String
) {
    private val appContext = context.applicationContext
    private val notifyScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .withNetworkPolicyGuard()
        .build()

    private val auth: FirebaseAuth? by lazy {
        runCatching { Firebase.auth }.getOrNull()
    }

    val firestore: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = appContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }

    private val storage by lazy {
        runCatching { Firebase.storage }.getOrNull()
    }

    private val fcm by lazy {
        runCatching { FirebaseMessaging.getInstance() }.getOrNull()
    }

    fun currentUid(): String = auth?.currentUser?.uid?.trim().orEmpty()

    private fun requireUid(): String {
        val uid = currentUid()
        if (uid.isBlank()) throw IllegalStateException("Google Sign-In is required for AM AI Messages.")
        return uid
    }

    private fun makeId(prefix: String): String {
        val rand = Random.nextInt(100_000, 999_999)
        return "${prefix}_${System.currentTimeMillis()}_$rand"
            .replace(Regex("[^a-zA-Z0-9_-]"), "")
    }

    suspend fun ensureMessagingProfile(
        displayName: String? = null,
        avatarUrl: String? = null,
        countryCode: String = "+91"
    ): Result<Pair<MessagingPublicProfile, PrivateMessagingConfig>> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val fbUser = auth?.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google to activate AM AI Messages."))
        val uid = fbUser.uid
        var op = OperationType.GET
        val pubPath = "messagingUsers/$uid"

        return try {
            val pubRef = db.collection("messagingUsers").document(uid)
            val privRef = db.collection("users").document(uid).collection("private").document("messaging")

            val pubSnap = pubRef.get().await()
            val privSnap = privRef.get().await()

            val nowMs = System.currentTimeMillis()
            val authPhone = fbUser.phoneNumber?.trim().orEmpty()
            val phoneVerified = authPhone.isNotBlank() && PhoneNumberUtils.isValidE164PhoneNumber(authPhone)
            val phoneHash = if (phoneVerified) PhoneNumberUtils.sha256Hex(authPhone) else ""
            val phoneLast4 = if (phoneVerified) authPhone.takeLast(4) else ""

            val showPreviews = privSnap.getBoolean("showPreviews") ?: true
            val showOnlineStatus = privSnap.getBoolean("showOnlineStatus") ?: true
            val sendReadReceipts = privSnap.getBoolean("sendReadReceipts") ?: true
            val allowGroupInvites = privSnap.getBoolean("allowGroupInvites") ?: true
            val resolvedCountry = privSnap.getString("countryCode")?.takeIf { it.isNotBlank() } ?: countryCode

            val cleanName = (displayName?.takeIf { it.isNotBlank() }
                ?: fbUser.displayName?.takeIf { it.isNotBlank() }
                ?: pubSnap.getString("displayName")?.takeIf { it.isNotBlank() }
                ?: "AM AI User").trim().take(100)

            val cleanAvatar = (avatarUrl?.takeIf { it.isNotBlank() }
                ?: fbUser.photoUrl?.toString()?.takeIf { it.isNotBlank() }
                ?: pubSnap.getString("avatarUrl")
                ?: "").trim().take(1024)

            val bio = (pubSnap.getString("bio")?.takeIf { it.isNotBlank() }
                ?: "Available on AM AI Messages").take(160)

            if (!pubSnap.exists()) {
                op = OperationType.CREATE
                val payload = hashMapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to cleanName,
                    "avatarUrl" to cleanAvatar,
                    "phoneLast4" to phoneLast4,
                    "phoneHash" to phoneHash,
                    "phoneVerified" to phoneVerified,
                    "bio" to bio,
                    "online" to true,
                    "lastHeartbeatAtMillis" to nowMs,
                    "lastSeenAtMillis" to nowMs,
                    "showOnlineStatus" to showOnlineStatus,
                    "sendReadReceipts" to sendReadReceipts,
                    "showPreviews" to showPreviews,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                pubRef.set(payload).await()
            } else {
                op = OperationType.UPDATE
                val updates = hashMapOf<String, Any>(
                    "displayName" to cleanName,
                    "avatarUrl" to cleanAvatar,
                    "phoneLast4" to phoneLast4,
                    "phoneHash" to phoneHash,
                    "phoneVerified" to phoneVerified,
                    "online" to true,
                    "lastHeartbeatAtMillis" to nowMs,
                    "lastSeenAtMillis" to nowMs,
                    "showOnlineStatus" to showOnlineStatus,
                    "sendReadReceipts" to sendReadReceipts,
                    "showPreviews" to showPreviews,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                pubRef.update(updates).await()
            }

            op = OperationType.WRITE
            val privPayload = hashMapOf<String, Any>(
                "userId" to uid,
                "phoneNumberE164" to authPhone,
                "countryCode" to resolvedCountry,
                "phoneHash" to phoneHash,
                "phoneVerified" to phoneVerified,
                "showPreviews" to showPreviews,
                "showOnlineStatus" to showOnlineStatus,
                "sendReadReceipts" to sendReadReceipts,
                "allowGroupInvites" to allowGroupInvites,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            privRef.set(privPayload).await()

            if (phoneVerified && phoneHash.isNotEmpty()) {
                val dirPayload = hashMapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to cleanName,
                    "avatarUrl" to cleanAvatar,
                    "phoneLast4" to phoneLast4,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("phoneDirectory").document(phoneHash).set(dirPayload).await()
            }

            Result.success(
                MessagingPublicProfile(
                    uid = uid,
                    displayName = cleanName,
                    avatarUrl = cleanAvatar,
                    phoneLast4 = phoneLast4,
                    phoneHash = phoneHash,
                    phoneVerified = phoneVerified,
                    bio = bio,
                    online = true,
                    lastHeartbeatAtMillis = nowMs,
                    lastSeenAtMillis = nowMs,
                    showOnlineStatus = showOnlineStatus,
                    sendReadReceipts = sendReadReceipts,
                    showPreviews = showPreviews
                ) to PrivateMessagingConfig(
                    userId = uid,
                    phoneNumberE164 = authPhone,
                    countryCode = resolvedCountry,
                    phoneHash = phoneHash,
                    phoneVerified = phoneVerified,
                    showPreviews = showPreviews,
                    showOnlineStatus = showOnlineStatus,
                    sendReadReceipts = sendReadReceipts,
                    allowGroupInvites = allowGroupInvites
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, op, pubPath)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        resendToken: PhoneAuthProvider.ForceResendingToken?,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken?) -> Unit,
        onAutoVerifiedCredential: (PhoneAuthCredential) -> Unit,
        onError: (String) -> Unit
    ) {
        val firebaseAuth = auth
        if (firebaseAuth == null || firebaseAuth.currentUser == null) {
            onError("Sign in with Google before linking your phone number.")
            return
        }
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onAutoVerifiedCredential(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                onError(e.message ?: "Phone verification failed. Ensure Phone Auth is enabled in Firebase Console.")
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId, token)
            }
        }
        val builder = PhoneAuthOptions.newBuilder(firebaseAuth)
            .setPhoneNumber(phoneE164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    suspend fun linkPhoneCredential(credential: PhoneAuthCredential): Result<Unit> {
        val fbUser = auth?.currentUser
            ?: return Result.failure(IllegalStateException("Google Sign-In required."))
        return try {
            fbUser.linkWithCredential(credential).await()
            fbUser.getIdToken(true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            Result.failure(
                IllegalStateException(
                    "This mobile number is already linked to another AM AI account.",
                    e
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.message ?: "Invalid or expired OTP code.", e)
            )
        }
    }

    suspend fun registerFcmToken(): Result<Unit> {
        val db = firestore ?: return Result.success(Unit)
        val uid = currentUid()
        if (uid.isBlank()) return Result.success(Unit)
        return try {
            @Suppress("DEPRECATION")
            val token = fcm?.token?.await()?.trim().orEmpty()
            if (token.length < 10) return Result.success(Unit)
            val tokenId = "android_${PhoneNumberUtils.sha256Hex("android_$token").take(32)}"
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "token" to token,
                "platform" to "ANDROID",
                "deviceLabel" to "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("fcmTokens").document(tokenId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "FCM token registration skipped: ${e.message}")
            Result.success(Unit)
        }
    }

    suspend fun updatePresenceHeartbeat(online: Boolean) {
        val db = firestore ?: return
        val uid = currentUid()
        if (uid.isBlank()) return
        val nowMs = System.currentTimeMillis()
        try {
            db.collection("messagingUsers").document(uid).update(
                mapOf(
                    "online" to online,
                    "lastHeartbeatAtMillis" to if (online) nowMs else 0L,
                    "lastSeenAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // ignore transient presence errors during offline/background
        }
    }

    suspend fun updatePrivacySettings(
        showPreviews: Boolean,
        showOnlineStatus: Boolean,
        sendReadReceipts: Boolean,
        allowGroupInvites: Boolean
    ): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val uid = requireUid()
        return try {
            db.collection("users").document(uid)
                .collection("private").document("messaging")
                .update(
                    mapOf(
                        "showPreviews" to showPreviews,
                        "showOnlineStatus" to showOnlineStatus,
                        "sendReadReceipts" to sendReadReceipts,
                        "allowGroupInvites" to allowGroupInvites,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            db.collection("messagingUsers").document(uid)
                .update(
                    mapOf(
                        "showPreviews" to showPreviews,
                        "showOnlineStatus" to showOnlineStatus,
                        "sendReadReceipts" to sendReadReceipts,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "users/$uid/private/messaging")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun lookupUserByPhone(
        rawInput: String,
        defaultDialCode: String = "+91"
    ): Result<PhoneLookupResult> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        requireUid()
        val phoneE164 = PhoneNumberUtils.normalizePhoneToE164(rawInput, defaultDialCode)
        if (!PhoneNumberUtils.isValidE164PhoneNumber(phoneE164)) {
            return Result.failure(IllegalArgumentException("Enter a valid international mobile number with country code."))
        }
        val phoneHash = PhoneNumberUtils.sha256Hex(phoneE164)
        return try {
            val snap = db.collection("phoneDirectory").document(phoneHash).get().await()
            if (!snap.exists()) {
                Result.success(
                    PhoneLookupResult(
                        registered = false,
                        phoneE164 = phoneE164,
                        phoneHash = phoneHash
                    )
                )
            } else {
                Result.success(
                    PhoneLookupResult(
                        registered = true,
                        uid = snap.getString("uid").orEmpty(),
                        displayName = snap.getString("displayName") ?: "AM AI User",
                        avatarUrl = snap.getString("avatarUrl").orEmpty(),
                        phoneLast4 = snap.getString("phoneLast4") ?: phoneE164.takeLast(4),
                        phoneE164 = phoneE164,
                        phoneHash = phoneHash
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, "phoneDirectory/$phoneHash")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun createOrOpenDirectConversation(
        targetUid: String,
        targetName: String,
        targetAvatarUrl: String,
        targetPhoneLast4: String,
        currentDisplayName: String,
        currentAvatarUrl: String
    ): Result<String> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val myUid = requireUid()
        return try {
            val convId = PhoneNumberUtils.buildDirectConversationId(myUid, targetUid)
            val convRef = db.collection("conversations").document(convId)
            val snap = convRef.get().await()
            if (snap.exists()) {
                return Result.success(convId)
            }
            val participants = listOf(myUid, targetUid).sorted()
            val targetMap = hashMapOf<String, Any>(
                "displayName" to targetName.ifBlank { "AM AI User" }.take(100),
                "avatarUrl" to targetAvatarUrl.take(1024)
            ).apply {
                if (targetPhoneLast4.isNotBlank()) put("phoneLast4", targetPhoneLast4.take(4))
            }
            val meMap = hashMapOf<String, Any>(
                "displayName" to currentDisplayName.ifBlank { "AM AI User" }.take(100),
                "avatarUrl" to currentAvatarUrl.take(1024)
            )
            val payload = hashMapOf<String, Any>(
                "type" to "DIRECT",
                "title" to "",
                "photoUrl" to "",
                "participantUids" to participants,
                "adminUids" to listOf(myUid),
                "createdByUid" to myUid,
                "participantProfiles" to mapOf(
                    myUid to meMap,
                    targetUid to targetMap
                ),
                "unreadCounts" to mapOf(
                    myUid to 0,
                    targetUid to 0
                ),
                "lastMessageId" to "",
                "lastMessageText" to "",
                "lastMessageType" to "TEXT",
                "lastMessageSenderUid" to myUid,
                "lastMessageAtMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            convRef.set(payload).await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "conversations")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun createGroupConversation(
        title: String,
        members: List<Pair<String, ParticipantSummary>>,
        currentDisplayName: String,
        currentAvatarUrl: String,
        photoUri: Uri? = null
    ): Result<String> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val myUid = requireUid()
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.length < 2) {
            return Result.failure(IllegalArgumentException("Group name must be at least 2 characters."))
        }
        val memberList = members.filter { it.first.isNotBlank() && it.first != myUid }
        if (memberList.isEmpty()) {
            return Result.failure(IllegalArgumentException("Add at least one registered AM AI member."))
        }

        return try {
            val photoUrl = if (photoUri != null) {
                uploadAvatarFromUri(myUid, photoUri).getOrNull().orEmpty()
            } else {
                ""
            }
            val groupId = makeId("grp")
            val participants = (listOf(myUid) + memberList.map { it.first }).distinct().take(100)
            val profiles = mutableMapOf<String, Map<String, Any>>(
                myUid to mapOf(
                    "displayName" to currentDisplayName.ifBlank { "AM AI User" }.take(100),
                    "avatarUrl" to currentAvatarUrl.take(1024)
                )
            )
            val unreads = mutableMapOf<String, Int>(myUid to 0)
            memberList.forEach { (uid, summary) ->
                profiles[uid] = hashMapOf<String, Any>(
                    "displayName" to summary.displayName.ifBlank { "AM AI User" }.take(100),
                    "avatarUrl" to summary.avatarUrl.take(1024)
                )
                unreads[uid] = 0
            }

            val payload = hashMapOf<String, Any>(
                "type" to "GROUP",
                "title" to cleanTitle,
                "photoUrl" to photoUrl,
                "participantUids" to participants,
                "adminUids" to listOf(myUid),
                "createdByUid" to myUid,
                "participantProfiles" to profiles,
                "unreadCounts" to unreads,
                "lastMessageId" to "",
                "lastMessageText" to "Group \"$cleanTitle\" created",
                "lastMessageType" to "SYSTEM",
                "lastMessageSenderUid" to myUid,
                "lastMessageAtMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("conversations").document(groupId).set(payload).await()
            Result.success(groupId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "conversations")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun addGroupMembers(
        conversation: MessagingConversation,
        members: List<Pair<String, ParticipantSummary>>
    ): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        requireUid()
        return try {
            val mergedUids = (conversation.participantUids + members.map { it.first }).distinct().take(100)
            val profilesMap = conversation.participantProfiles.mapValues { (_, v) ->
                hashMapOf<String, Any>(
                    "displayName" to v.displayName,
                    "avatarUrl" to v.avatarUrl
                ).apply { if (v.phoneLast4.isNotBlank()) put("phoneLast4", v.phoneLast4) }
            }.toMutableMap()
            val unreadsMap = conversation.unreadCounts.toMutableMap()
            members.forEach { (uid, summary) ->
                profilesMap[uid] = hashMapOf(
                    "displayName" to summary.displayName,
                    "avatarUrl" to summary.avatarUrl
                )
                if (!unreadsMap.containsKey(uid)) unreadsMap[uid] = 0
            }
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "participantUids" to mergedUids,
                    "participantProfiles" to profilesMap,
                    "unreadCounts" to unreadsMap,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}"), e))
        }
    }

    suspend fun removeGroupMember(
        conversation: MessagingConversation,
        targetUid: String
    ): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        requireUid()
        return try {
            val nextParticipants = conversation.participantUids.filter { it != targetUid }
            var nextAdmins = conversation.adminUids.filter { it != targetUid }
            if (nextAdmins.isEmpty() && nextParticipants.isNotEmpty()) {
                nextAdmins = listOf(nextParticipants.first())
            }
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "participantUids" to nextParticipants,
                    "adminUids" to nextAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}"), e))
        }
    }

    suspend fun promoteGroupAdmin(
        conversation: MessagingConversation,
        targetUid: String
    ): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        requireUid()
        return try {
            val nextAdmins = (conversation.adminUids + targetUid).distinct()
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "adminUids" to nextAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}"), e))
        }
    }

    suspend fun updateGroupTitle(conversationId: String, title: String): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        requireUid()
        val clean = title.trim().take(120)
        if (clean.length < 2) return Result.failure(IllegalArgumentException("Group name too short."))
        return try {
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "title" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId"), e))
        }
    }

    private suspend fun uploadAvatarFromUri(uid: String, uri: Uri): Result<String> {
        val store = storage ?: return Result.failure(IllegalStateException("Cloud Storage unavailable"))
        return try {
            val bytes = withContext(Dispatchers.IO) {
                appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } ?: return Result.failure(IllegalArgumentException("Unable to read image."))
            if (bytes.size > 5 * 1024 * 1024) {
                return Result.failure(IllegalArgumentException("Group photo exceeds 5 MB limit."))
            }
            val ref = store.reference.child("messaging_avatars/$uid/${System.currentTimeMillis()}_group.jpg")
            val meta = StorageMetadata.Builder().setContentType("image/jpeg").build()
            ref.putBytes(bytes, meta).await()
            val url = ref.downloadUrl.await().toString()
            Result.success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadAttachmentFromUri(
        conversationId: String,
        uri: Uri,
        explicitType: MessagingMessageType? = null,
        onProgress: (Int) -> Unit = {}
    ): Result<Pair<MessagingMessageType, MediaAttachmentUpload>> {
        val store = storage ?: return Result.failure(IllegalStateException("Firebase Storage unavailable"))
        val uid = requireUid()
        val resolver: ContentResolver = appContext.contentResolver

        return try {
            val mimeType = resolver.getType(uri)?.ifBlank { null } ?: "application/octet-stream"
            val fileName = resolveFileName(resolver, uri)
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .take(120)
                .ifBlank { "attachment_${System.currentTimeMillis()}" }
            val bytes = withContext(Dispatchers.IO) {
                resolver.openInputStream(uri)?.use { it.readBytes() }
            } ?: return Result.failure(IllegalArgumentException("Unable to open selected file."))

            if (bytes.size > MAX_MEDIA_BYTES) {
                return Result.failure(IllegalArgumentException("Attachment exceeds 25 MB limit."))
            }

            val resolvedType = explicitType ?: when {
                mimeType.startsWith("image/") -> MessagingMessageType.IMAGE
                mimeType.startsWith("video/") -> MessagingMessageType.VIDEO
                mimeType.startsWith("audio/") -> MessagingMessageType.AUDIO
                else -> MessagingMessageType.DOCUMENT
            }

            val path = "messaging_media/$conversationId/$uid/${System.currentTimeMillis()}_$fileName"
            val ref = store.reference.child(path)
            val meta = StorageMetadata.Builder().setContentType(mimeType).build()
            val task = ref.putBytes(bytes, meta)
            task.addOnProgressListener { snap ->
                if (snap.totalByteCount > 0) {
                    onProgress(((snap.bytesTransferred * 100L) / snap.totalByteCount).toInt().coerceIn(0, 100))
                }
            }
            task.await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Result.success(
                resolvedType to MediaAttachmentUpload(
                    url = downloadUrl,
                    storagePath = path,
                    mimeType = mimeType,
                    fileName = fileName,
                    sizeBytes = bytes.size.toLong()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Media upload failed.", e))
        }
    }

    suspend fun uploadVoiceNoteFile(
        conversationId: String,
        audioFile: File,
        durationMs: Long,
        onProgress: (Int) -> Unit = {}
    ): Result<MediaAttachmentUpload> {
        val store = storage ?: return Result.failure(IllegalStateException("Firebase Storage unavailable"))
        val uid = requireUid()
        if (!audioFile.exists() || audioFile.length() <= 0L) {
            return Result.failure(IllegalArgumentException("Voice note recording is empty."))
        }
        if (audioFile.length() > MAX_MEDIA_BYTES) {
            return Result.failure(IllegalArgumentException("Voice note exceeds 25 MB limit."))
        }
        return try {
            val safeName = "voice_${System.currentTimeMillis()}.m4a"
            val path = "messaging_media/$conversationId/$uid/$safeName"
            val ref = store.reference.child(path)
            val meta = StorageMetadata.Builder().setContentType("audio/mp4").build()
            val task = ref.putFile(Uri.fromFile(audioFile), meta)
            task.addOnProgressListener { snap ->
                if (snap.totalByteCount > 0) {
                    onProgress(((snap.bytesTransferred * 100L) / snap.totalByteCount).toInt().coerceIn(0, 100))
                }
            }
            task.await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Result.success(
                MediaAttachmentUpload(
                    url = downloadUrl,
                    storagePath = path,
                    mimeType = "audio/mp4",
                    fileName = safeName,
                    sizeBytes = audioFile.length(),
                    durationMs = durationMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Voice note upload failed.", e))
        }
    }

    private fun resolveFileName(resolver: ContentResolver, uri: Uri): String {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "file_${System.currentTimeMillis()}"
    }

    suspend fun sendChatMessage(
        conversation: MessagingConversation,
        senderName: String,
        type: MessagingMessageType,
        text: String,
        replyTo: MessagingChatMessage? = null,
        forwardedFromUid: String? = null,
        media: MediaAttachmentUpload? = null
    ): Result<String> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val myUid = requireUid()
        val msgId = makeId("msg")
        val nowMs = System.currentTimeMillis()
        val cleanText = text.trim().take(8000)
        val recipientUid = if (conversation.type == "DIRECT") {
            conversation.participantUids.firstOrNull { it != myUid }.orEmpty()
        } else {
            ""
        }

        val payload = hashMapOf<String, Any>(
            "conversationId" to conversation.id,
            "senderUid" to myUid,
            "senderName" to senderName.ifBlank { "AM AI User" }.take(100),
            "recipientUid" to recipientUid,
            "type" to type.name,
            "text" to cleanText,
            "reactions" to emptyMap<String, List<String>>(),
            "deliveredToUids" to listOf(myUid),
            "readByUids" to listOf(myUid),
            "deletedForUids" to emptyList<String>(),
            "deletedForEveryone" to false,
            "clientCreatedAtMillis" to nowMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (replyTo != null) {
            payload["replyToMessageId"] = replyTo.id
            payload["replyToSenderName"] = replyTo.senderName.take(100)
            payload["replyToPreview"] = replyTo.text.ifBlank { "[${replyTo.type.name}]" }.take(300)
        }
        if (!forwardedFromUid.isNullOrBlank()) {
            payload["forwardedFromUid"] = forwardedFromUid
        }
        if (media != null) {
            payload["mediaUrl"] = media.url
            payload["mediaStoragePath"] = media.storagePath
            payload["mediaMimeType"] = media.mimeType
            payload["mediaFileName"] = media.fileName.take(255)
            payload["mediaSizeBytes"] = media.sizeBytes
            if (media.durationMs != null) {
                payload["mediaDurationMs"] = media.durationMs
            }
        }

        return try {
            db.collection("conversations").document(conversation.id)
                .collection("messages").document(msgId)
                .set(payload)
                .await()

            val summaryText = cleanText.ifBlank {
                when (type) {
                    MessagingMessageType.VOICE -> "Voice message"
                    MessagingMessageType.IMAGE -> "Photo"
                    MessagingMessageType.VIDEO -> "Video"
                    MessagingMessageType.DOCUMENT -> media?.fileName ?: "Document"
                    MessagingMessageType.AUDIO -> "Audio message"
                    else -> "Message"
                }
            }.take(500)

            val nextUnreads = conversation.unreadCounts.toMutableMap()
            val recipients = mutableListOf<String>()
            conversation.participantUids.forEach { pUid ->
                if (pUid == myUid) {
                    nextUnreads[pUid] = 0
                } else {
                    nextUnreads[pUid] = (nextUnreads[pUid] ?: 0) + 1
                    recipients.add(pUid)
                }
            }

            db.collection("conversations").document(conversation.id)
                .update(
                    mapOf(
                        "lastMessageId" to msgId,
                        "lastMessageText" to summaryText,
                        "lastMessageType" to type.name,
                        "lastMessageSenderUid" to myUid,
                        "lastMessageAtMillis" to nowMs,
                        "unreadCounts" to nextUnreads,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            dispatchPushNotification(
                conversationId = conversation.id,
                recipientUids = recipients,
                senderName = senderName.ifBlank { "AM AI User" },
                messagePreview = summaryText.take(140),
                messageType = type
            )
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "conversations/${conversation.id}/messages")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    private fun dispatchPushNotification(
        conversationId: String,
        recipientUids: List<String>,
        senderName: String,
        messagePreview: String,
        messageType: MessagingMessageType
    ) {
        val baseUrl = backendUrlProvider().trim().trimEnd('/')
        if (baseUrl.isBlank() || recipientUids.isEmpty()) return
        val user = auth?.currentUser ?: return
        notifyScope.launch {
            runCatching {
                val idToken = user.getIdToken(false).await().token ?: return@runCatching
                val body = JSONObject().apply {
                    put("conversationId", conversationId)
                    put("recipientUids", JSONArray(recipientUids))
                    put("senderName", senderName)
                    put("messagePreview", messagePreview)
                    put("messageType", messageType.name)
                }.toString()
                val req = Request.Builder()
                    .url("$baseUrl/api/messages/notify")
                    .addHeader("X-Firebase-Id-Token", idToken)
                    .post(body.toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(req).execute().close()
            }
        }
    }

    suspend fun editChatMessage(conversationId: String, messageId: String, newText: String): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        requireUid()
        return try {
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to newText.trim().take(8000),
                        "editedAtMillis" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/$messageId"), e))
        }
    }

    suspend fun deleteChatMessage(
        conversationId: String,
        message: MessagingChatMessage,
        forEveryone: Boolean
    ): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val uid = requireUid()
        val msgRef = db.collection("conversations").document(conversationId)
            .collection("messages").document(message.id)
        return try {
            if (forEveryone && message.senderUid == uid) {
                msgRef.update(
                    mapOf(
                        "deletedForEveryone" to true,
                        "text" to "This message was deleted",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val nextDeleted = (message.deletedForUids + uid).distinct()
                msgRef.update(
                    mapOf(
                        "deletedForUids" to nextDeleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}"), e))
        }
    }

    suspend fun toggleMessageReaction(
        conversationId: String,
        message: MessagingChatMessage,
        emoji: String
    ): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val uid = requireUid()
        val updated = message.reactions.toMutableMap()
        val currentUsers = (updated[emoji] ?: emptyList()).toMutableSet()
        if (!currentUsers.add(uid)) {
            currentUsers.remove(uid)
        }
        if (currentUsers.isEmpty()) updated.remove(emoji) else updated[emoji] = currentUsers.toList()
        return try {
            db.collection("conversations").document(conversationId)
                .collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactions" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}"), e))
        }
    }

    suspend fun markConversationMessagesRead(
        conversation: MessagingConversation,
        messages: List<MessagingChatMessage>,
        sendReadReceipts: Boolean
    ) {
        val db = firestore ?: return
        val uid = currentUid()
        if (uid.isBlank()) return

        if ((conversation.unreadCounts[uid] ?: 0) > 0) {
            val nextUnread = conversation.unreadCounts.toMutableMap().apply { put(uid, 0) }
            runCatching {
                db.collection("conversations").document(conversation.id)
                    .update(
                        mapOf(
                            "unreadCounts" to nextUnread,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        }

        messages.filter { it.senderUid != uid }.takeLast(30).forEach { msg ->
            val needsDelivered = uid !in msg.deliveredToUids
            val needsRead = sendReadReceipts && uid !in msg.readByUids
            if (!needsDelivered && !needsRead) return@forEach
            val patch = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (needsDelivered) patch["deliveredToUids"] = (msg.deliveredToUids + uid).distinct()
            if (needsRead) patch["readByUids"] = (msg.readByUids + uid).distinct()
            runCatching {
                db.collection("conversations").document(conversation.id)
                    .collection("messages").document(msg.id)
                    .update(patch)
                    .await()
            }
        }
    }

    suspend fun setTypingStatus(conversationId: String, displayName: String, typing: Boolean) {
        val db = firestore ?: return
        val uid = currentUid()
        if (uid.isBlank() || conversationId.isBlank()) return
        runCatching {
            db.collection("conversations").document(conversationId)
                .collection("typing").document(uid)
                .set(
                    mapOf(
                        "uid" to uid,
                        "displayName" to displayName.take(100),
                        "typing" to typing,
                        "updatedAtMillis" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun blockUser(blockedUid: String, blockedDisplayName: String, reason: String = "Blocked by user"): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val uid = requireUid()
        if (blockedUid.isBlank() || blockedUid == uid) return Result.success(Unit)
        return try {
            db.collection("users").document(uid)
                .collection("blockedUsers").document(blockedUid)
                .set(
                    mapOf(
                        "userId" to uid,
                        "blockedUid" to blockedUid,
                        "blockedDisplayName" to blockedDisplayName.take(100),
                        "reason" to reason.take(300),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "users/$uid/blockedUsers/$blockedUid"), e))
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val uid = requireUid()
        return try {
            db.collection("users").document(uid)
                .collection("blockedUsers").document(blockedUid)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, "users/$uid/blockedUsers/$blockedUid"), e))
        }
    }

    suspend fun reportAbuse(
        reportedUid: String,
        conversationId: String? = null,
        messageId: String? = null,
        reason: String,
        details: String? = null
    ): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val uid = requireUid()
        val reportId = makeId("rep")
        val payload = hashMapOf<String, Any>(
            "reporterUid" to uid,
            "reportedUid" to reportedUid,
            "reason" to reason.trim().ifBlank { "Spam or abuse" }.take(120),
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (!conversationId.isNullOrBlank()) payload["conversationId"] = conversationId.take(128)
        if (!messageId.isNullOrBlank()) payload["messageId"] = messageId.take(128)
        if (!details.isNullOrBlank()) payload["details"] = details.trim().take(1000)

        return try {
            db.collection("reports").document(reportId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "reports/$reportId"), e))
        }
    }

    fun observeConversations(uid: String): Flow<List<MessagingConversation>> = callbackFlow {
        val db = firestore
        if (db == null || uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection("conversations")
            .whereArrayContains("participantUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().map { doc -> doc.toConversation() }
                    .sortedByDescending { it.lastMessageAtMillis }
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeMessages(conversationId: String): Flow<List<MessagingChatMessage>> = callbackFlow {
        val db = firestore
        if (db == null || conversationId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection("conversations").document(conversationId)
            .collection("messages")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val items = snap?.documents.orEmpty().map { it.toChatMessage(conversationId) }
                    .sortedBy { it.clientCreatedAtMillis }
                trySend(items)
            }
        awaitClose { listener.remove() }
    }

    fun observeTypingStates(conversationId: String, myUid: String): Flow<List<TypingState>> = callbackFlow {
        val db = firestore
        if (db == null || conversationId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection("conversations").document(conversationId)
            .collection("typing")
            .addSnapshotListener { snap, _ ->
                val now = System.currentTimeMillis()
                val active = snap?.documents.orEmpty().mapNotNull { doc ->
                    val uid = doc.getString("uid").orEmpty()
                    val typing = doc.getBoolean("typing") == true
                    val updated = doc.getLong("updatedAtMillis") ?: 0L
                    if (uid.isNotBlank() && uid != myUid && typing && (now - updated) <= PhoneNumberUtils.TYPING_STALE_THRESHOLD_MS) {
                        TypingState(
                            uid = uid,
                            displayName = doc.getString("displayName") ?: "Someone",
                            typing = true,
                            updatedAtMillis = updated
                        )
                    } else null
                }
                trySend(active)
            }
        awaitClose { listener.remove() }
    }

    fun observePeerProfile(peerUid: String): Flow<MessagingPublicProfile?> = callbackFlow {
        val db = firestore
        if (db == null || peerUid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = db.collection("messagingUsers").document(peerUid)
            .addSnapshotListener { snap, _ ->
                if (snap == null || !snap.exists()) {
                    trySend(null)
                } else {
                    trySend(snap.toPublicProfile(peerUid))
                }
            }
        awaitClose { listener.remove() }
    }

    fun observeBlockedUsers(uid: String): Flow<List<BlockedUserEntry>> = callbackFlow {
        val db = firestore
        if (db == null || uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection("users").document(uid)
            .collection("blockedUsers")
            .addSnapshotListener { snap, _ ->
                val items = snap?.documents.orEmpty().map { d ->
                    BlockedUserEntry(
                        userId = d.getString("userId") ?: uid,
                        blockedUid = d.getString("blockedUid") ?: d.id,
                        blockedDisplayName = d.getString("blockedDisplayName") ?: "Blocked User",
                        reason = d.getString("reason").orEmpty(),
                        createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    )
                }
                trySend(items)
            }
        awaitClose { listener.remove() }
    }

    fun observeIncomingCalls(conversationIds: List<String>, myUid: String): Flow<CallSignalingSession?> = callbackFlow {
        val db = firestore
        if (db == null || myUid.isBlank() || conversationIds.isEmpty()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val activeByConv = mutableMapOf<String, CallSignalingSession>()
        val registrations = conversationIds.take(15).map { convId ->
            db.collection("conversations").document(convId)
                .collection("calls")
                .addSnapshotListener { snap, _ ->
                    val now = System.currentTimeMillis()
                    val found = snap?.documents.orEmpty().firstNotNullOfOrNull { doc ->
                        val calleeUid = doc.getString("calleeUid").orEmpty()
                        val status = doc.getString("status").orEmpty()
                        val started = doc.getLong("startedAtMillis") ?: 0L
                        if (calleeUid == myUid && status == "RINGING" && (now - started) < 90_000L) {
                            CallSignalingSession(
                                id = doc.id,
                                conversationId = convId,
                                callerUid = doc.getString("callerUid").orEmpty(),
                                callerName = doc.getString("callerName") ?: "AM AI User",
                                calleeUid = myUid,
                                calleeName = doc.getString("calleeName").orEmpty(),
                                callType = CallType.fromString(doc.getString("callType")),
                                status = CallStatus.RINGING,
                                offerSdp = doc.getString("offerSdp"),
                                startedAtMillis = started
                            )
                        } else null
                    }
                    if (found != null) activeByConv[convId] = found else activeByConv.remove(convId)
                    trySend(activeByConv.values.firstOrNull())
                }
        }
        awaitClose { registrations.forEach { it.remove() } }
    }

    private fun DocumentSnapshot.toPublicProfile(fallbackUid: String): MessagingPublicProfile {
        return MessagingPublicProfile(
            uid = getString("uid") ?: fallbackUid,
            displayName = getString("displayName") ?: "AM AI User",
            avatarUrl = getString("avatarUrl").orEmpty(),
            phoneLast4 = getString("phoneLast4").orEmpty(),
            phoneHash = getString("phoneHash").orEmpty(),
            phoneVerified = getBoolean("phoneVerified") == true,
            bio = getString("bio").orEmpty(),
            online = getBoolean("online") == true,
            lastHeartbeatAtMillis = getLong("lastHeartbeatAtMillis") ?: 0L,
            lastSeenAtMillis = getLong("lastSeenAtMillis") ?: 0L,
            showOnlineStatus = getBoolean("showOnlineStatus") ?: true,
            sendReadReceipts = getBoolean("sendReadReceipts") ?: true,
            showPreviews = getBoolean("showPreviews") ?: true
        )
    }

    private fun DocumentSnapshot.toConversation(): MessagingConversation {
        val profilesRaw = get("participantProfiles") as? Map<*, *>
        val profiles = profilesRaw?.mapNotNull { (k, v) ->
            val key = k as? String ?: return@mapNotNull null
            val map = v as? Map<*, *> ?: return@mapNotNull null
            key to ParticipantSummary(
                displayName = map["displayName"] as? String ?: "AM AI User",
                avatarUrl = map["avatarUrl"] as? String ?: "",
                phoneLast4 = map["phoneLast4"] as? String ?: ""
            )
        }?.toMap().orEmpty()

        val unreadsRaw = get("unreadCounts") as? Map<*, *>
        val unreads = unreadsRaw?.mapNotNull { (k, v) ->
            val key = k as? String ?: return@mapNotNull null
            val count = (v as? Number)?.toInt() ?: 0
            key to count
        }?.toMap().orEmpty()

        return MessagingConversation(
            id = id,
            type = if (getString("type") == "GROUP") "GROUP" else "DIRECT",
            title = getString("title").orEmpty(),
            photoUrl = getString("photoUrl").orEmpty(),
            participantUids = (get("participantUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            adminUids = (get("adminUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            createdByUid = getString("createdByUid").orEmpty(),
            participantProfiles = profiles,
            unreadCounts = unreads,
            lastMessageId = getString("lastMessageId").orEmpty(),
            lastMessageText = getString("lastMessageText").orEmpty(),
            lastMessageType = getString("lastMessageType") ?: "TEXT",
            lastMessageSenderUid = getString("lastMessageSenderUid").orEmpty(),
            lastMessageAtMillis = getLong("lastMessageAtMillis") ?: 0L
        )
    }

    private fun DocumentSnapshot.toChatMessage(convId: String): MessagingChatMessage {
        val reactionsRaw = get("reactions") as? Map<*, *>
        val reactions = reactionsRaw?.mapNotNull { (k, v) ->
            val emoji = k as? String ?: return@mapNotNull null
            val list = (v as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            emoji to list
        }?.toMap().orEmpty()

        val createdTs = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val fallbackMillis = createdTs?.toDate()?.time ?: System.currentTimeMillis()
        return MessagingChatMessage(
            id = id,
            conversationId = getString("conversationId") ?: convId,
            senderUid = getString("senderUid").orEmpty(),
            senderName = getString("senderName") ?: "AM AI User",
            recipientUid = getString("recipientUid").orEmpty(),
            type = MessagingMessageType.fromString(getString("type")),
            text = getString("text").orEmpty(),
            mediaUrl = getString("mediaUrl"),
            mediaStoragePath = getString("mediaStoragePath"),
            mediaMimeType = getString("mediaMimeType"),
            mediaFileName = getString("mediaFileName"),
            mediaSizeBytes = (get("mediaSizeBytes") as? Number)?.toLong(),
            mediaDurationMs = (get("mediaDurationMs") as? Number)?.toLong(),
            replyToMessageId = getString("replyToMessageId"),
            replyToSenderName = getString("replyToSenderName"),
            replyToPreview = getString("replyToPreview"),
            forwardedFromUid = getString("forwardedFromUid"),
            reactions = reactions,
            deliveredToUids = (get("deliveredToUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            readByUids = (get("readByUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            deletedForUids = (get("deletedForUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            deletedForEveryone = getBoolean("deletedForEveryone") == true,
            editedAtMillis = (get("editedAtMillis") as? Number)?.toLong(),
            clientCreatedAtMillis = (get("clientCreatedAtMillis") as? Number)?.toLong() ?: fallbackMillis,
            pendingLocal = metadata.hasPendingWrites()
        )
    }

    companion object {
        private const val TAG = "MessagingRepository"
        const val MAX_MEDIA_BYTES = 25 * 1024 * 1024
    }
}
