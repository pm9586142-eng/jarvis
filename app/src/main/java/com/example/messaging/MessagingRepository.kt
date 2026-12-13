package com.example.messaging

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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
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
import org.webrtc.PeerConnection
import java.io.File
import java.net.URLEncoder
import java.util.Locale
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
        email: String? = null,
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
            val dirRef = db.collection("userDirectory").document(uid)

            val pubSnap = pubRef.get().await()
            val privSnap = privRef.get().await()

            val nowMs = System.currentTimeMillis()
            val authPhone = fbUser.phoneNumber?.trim().orEmpty()
            val phoneVerified = authPhone.isNotBlank() && PhoneNumberUtils.isValidE164PhoneNumber(authPhone)
            val phoneHash = if (phoneVerified) PhoneNumberUtils.sha256Hex(authPhone) else ""
            val phoneLast4 = if (phoneVerified) authPhone.takeLast(4) else ""

            val cleanEmail = (email?.takeIf { it.isNotBlank() }
                ?: fbUser.email?.takeIf { it.isNotBlank() }
                ?: privSnap.getString("email")
                ?: "").trim().lowercase(Locale.ROOT)
            val emailHash = if (cleanEmail.isNotBlank()) PhoneNumberUtils.sha256Hex(cleanEmail) else ""
            val emailMasked = if (cleanEmail.isNotBlank()) PhoneNumberUtils.maskEmailAddress(cleanEmail) else ""

            val showPreviews = privSnap.getBoolean("showPreviews") ?: true
            val showOnlineStatus = privSnap.getBoolean("showOnlineStatus") ?: true
            val sendReadReceipts = privSnap.getBoolean("sendReadReceipts") ?: true
            val themePreference = MessagingThemePreference.fromString(privSnap.getString("themePreference"))
            val resolvedCountry = privSnap.getString("countryCode")?.takeIf { it.isNotBlank() } ?: countryCode

            val cleanName = (displayName?.takeIf { it.isNotBlank() }
                ?: fbUser.displayName?.takeIf { it.isNotBlank() }
                ?: pubSnap.getString("displayName")?.takeIf { it.isNotBlank() }
                ?: cleanEmail.substringBefore('@').takeIf { it.isNotBlank() }
                ?: "AM AI User").trim().take(100)
            val displayNameLower = cleanName.lowercase(Locale.ROOT)

            val cleanAvatar = (avatarUrl?.takeIf { it.isNotBlank() }
                ?: fbUser.photoUrl?.toString()?.takeIf { it.isNotBlank() }
                ?: pubSnap.getString("avatarUrl")
                ?: "").trim().take(1024)

            val bio = (pubSnap.getString("bio")?.takeIf { it.isNotBlank() }
                ?: "Hey there! I am using AM AI").take(160)

            if (!pubSnap.exists()) {
                op = OperationType.CREATE
                val payload = hashMapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to cleanName,
                    "displayNameLower" to displayNameLower,
                    "avatarUrl" to cleanAvatar,
                    "emailMasked" to emailMasked,
                    "emailHash" to emailHash,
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
                    "displayNameLower" to displayNameLower,
                    "avatarUrl" to cleanAvatar,
                    "emailMasked" to emailMasked,
                    "emailHash" to emailHash,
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
                "email" to cleanEmail,
                "phoneNumberE164" to authPhone,
                "countryCode" to resolvedCountry,
                "phoneHash" to phoneHash,
                "phoneVerified" to phoneVerified,
                "showPreviews" to showPreviews,
                "showOnlineStatus" to showOnlineStatus,
                "sendReadReceipts" to sendReadReceipts,
                "themePreference" to themePreference.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            privRef.set(privPayload).await()

            val dirPayload = hashMapOf<String, Any>(
                "uid" to uid,
                "displayName" to cleanName,
                "displayNameLower" to displayNameLower,
                "emailMasked" to emailMasked,
                "emailHash" to emailHash,
                "avatarUrl" to cleanAvatar,
                "bio" to bio,
                "online" to true,
                "lastHeartbeatAtMillis" to nowMs,
                "lastSeenAtMillis" to nowMs,
                "showOnlineStatus" to showOnlineStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            dirRef.set(dirPayload).await()

            syncUserDirectoryToBackend(cleanName, cleanAvatar, cleanEmail, bio)

            Result.success(
                MessagingPublicProfile(
                    uid = uid,
                    displayName = cleanName,
                    displayNameLower = displayNameLower,
                    avatarUrl = cleanAvatar,
                    emailMasked = emailMasked,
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
                    email = cleanEmail,
                    phoneNumberE164 = authPhone,
                    countryCode = resolvedCountry,
                    phoneHash = phoneHash,
                    phoneVerified = phoneVerified,
                    showPreviews = showPreviews,
                    showOnlineStatus = showOnlineStatus,
                    sendReadReceipts = sendReadReceipts,
                    themePreference = themePreference
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, op, pubPath)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    private fun syncUserDirectoryToBackend(
        displayName: String,
        avatarUrl: String,
        email: String,
        bio: String
    ) {
        val baseUrl = backendUrlProvider().trim().trimEnd('/')
        val user = auth?.currentUser ?: return
        if (baseUrl.isBlank()) return
        notifyScope.launch {
            runCatching {
                val idToken = user.getIdToken(false).await().token ?: return@runCatching
                val payload = JSONObject().apply {
                    put("displayName", displayName)
                    put("avatarUrl", avatarUrl)
                    put("email", email)
                    put("bio", bio)
                }.toString()
                val req = Request.Builder()
                    .url("$baseUrl/api/messages/users/register")
                    .addHeader("X-Firebase-Id-Token", idToken)
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(req).execute().close()
            }
        }
    }

    suspend fun searchAmAiUsers(query: String): Result<List<UserDirectoryResult>> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val myUid = requireUid()
        val trimmed = query.trim()
        val qLower = trimmed.lowercase(Locale.ROOT)
        val merged = linkedMapOf<String, UserDirectoryResult>()

        // 1. Try Express directory endpoint first if configured
        val baseUrl = backendUrlProvider().trim().trimEnd('/')
        if (baseUrl.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val idToken = auth?.currentUser?.getIdToken(false)?.await()?.token
                    if (!idToken.isNullOrBlank()) {
                        val encoded = URLEncoder.encode(trimmed, "UTF-8")
                        val req = Request.Builder()
                            .url("$baseUrl/api/messages/users/search?q=$encoded")
                            .addHeader("X-Firebase-Id-Token", idToken)
                            .get()
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val raw = resp.body?.string().orEmpty()
                                val json = JSONObject(raw)
                                val users = json.optJSONArray("users") ?: JSONArray()
                                for (i in 0 until users.length()) {
                                    val obj = users.optJSONObject(i) ?: continue
                                    val uid = obj.optString("uid")
                                    if (uid.isNotBlank() && uid != myUid) {
                                        merged[uid] = UserDirectoryResult(
                                            uid = uid,
                                            displayName = obj.optString("displayName", "AM AI User"),
                                            emailMasked = obj.optString("emailMasked", ""),
                                            avatarUrl = obj.optString("avatarUrl", ""),
                                            bio = obj.optString("bio", ""),
                                            online = obj.optBoolean("online", false),
                                            lastHeartbeatAtMillis = obj.optLong("lastHeartbeatAtMillis", 0L),
                                            lastSeenAtMillis = obj.optLong("lastSeenAtMillis", 0L),
                                            showOnlineStatus = obj.optBoolean("showOnlineStatus", true)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Query Firestore userDirectory for live sync and full coverage
        return try {
            val dirCol = db.collection("userDirectory")
            if (trimmed.contains("@")) {
                val emailHash = PhoneNumberUtils.sha256Hex(qLower)
                val emailSnap = dirCol.whereEqualTo("emailHash", emailHash).limit(10).get().await()
                emailSnap.documents.forEach { doc ->
                    val entry = doc.toDirectoryResult()
                    if (entry.uid.isNotBlank() && entry.uid != myUid) {
                        merged.putIfAbsent(entry.uid, entry)
                    }
                }
            } else if (qLower.isNotBlank()) {
                val prefixSnap = dirCol
                    .orderBy("displayNameLower")
                    .whereGreaterThanOrEqualTo("displayNameLower", qLower)
                    .whereLessThan("displayNameLower", "$qLower\uf8ff")
                    .limit(15)
                    .get()
                    .await()
                prefixSnap.documents.forEach { doc ->
                    val entry = doc.toDirectoryResult()
                    if (entry.uid.isNotBlank() && entry.uid != myUid) {
                        merged.putIfAbsent(entry.uid, entry)
                    }
                }
            }

            // Fill remaining slots with recent directory members (for browse / substring matches)
            val recentSnap = dirCol
                .orderBy("displayNameLower", Query.Direction.ASCENDING)
                .limit(30)
                .get()
                .await()
            recentSnap.documents.forEach { doc ->
                val entry = doc.toDirectoryResult()
                if (entry.uid.isNotBlank() && entry.uid != myUid) {
                    val matches = qLower.isBlank() ||
                        entry.displayName.lowercase(Locale.ROOT).contains(qLower) ||
                        entry.emailMasked.lowercase(Locale.ROOT).contains(qLower)
                    if (matches) {
                        merged.putIfAbsent(entry.uid, entry)
                    }
                }
            }

            Result.success(merged.values.toList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (merged.isNotEmpty()) {
                Result.success(merged.values.toList())
            } else {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, "userDirectory")
                Result.failure(IllegalStateException(msg, e))
            }
        }
    }

    suspend fun fetchIceServers(): List<PeerConnection.IceServer> {
        val fallback = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val baseUrl = backendUrlProvider().trim().trimEnd('/')
        if (baseUrl.isBlank()) return fallback
        val user = auth?.currentUser ?: return fallback

        return withContext(Dispatchers.IO) {
            runCatching {
                val idToken = user.getIdToken(false).await().token ?: return@runCatching fallback
                val req = Request.Builder()
                    .url("$baseUrl/api/messages/ice-servers")
                    .addHeader("X-Firebase-Id-Token", idToken)
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching fallback
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val array = json.optJSONArray("iceServers") ?: return@runCatching fallback
                    val parsed = mutableListOf<PeerConnection.IceServer>()
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val urlsList = mutableListOf<String>()
                        val urlsAny = obj.opt("urls")
                        when (urlsAny) {
                            is JSONArray -> {
                                for (j in 0 until urlsAny.length()) {
                                    urlsAny.optString(j).takeIf { it.isNotBlank() }?.let { urlsList.add(it) }
                                }
                            }
                            is String -> if (urlsAny.isNotBlank()) urlsList.add(urlsAny)
                        }
                        if (urlsList.isEmpty()) continue
                        val builder = PeerConnection.IceServer.builder(urlsList)
                        val username = obj.optString("username").trim()
                        val credential = obj.optString("credential").trim()
                        if (username.isNotBlank()) builder.setUsername(username)
                        if (credential.isNotBlank()) builder.setPassword(credential)
                        parsed.add(builder.createIceServer())
                    }
                    if (parsed.isNotEmpty()) parsed else fallback
                }
            }.getOrDefault(fallback)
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
            val patch = mapOf(
                "online" to online,
                "lastHeartbeatAtMillis" to if (online) nowMs else 0L,
                "lastSeenAtMillis" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("messagingUsers").document(uid).update(patch).await()
            db.collection("userDirectory").document(uid).update(patch).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // ignore transient presence errors during offline/background
        }
    }

    suspend fun updatePrivacySettings(
        showPreviews: Boolean,
        showOnlineStatus: Boolean,
        sendReadReceipts: Boolean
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

            db.collection("userDirectory").document(uid)
                .update(
                    mapOf(
                        "showOnlineStatus" to showOnlineStatus,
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

    suspend fun updateThemePreference(themePreference: MessagingThemePreference): Result<Unit> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val uid = requireUid()
        return try {
            db.collection("users").document(uid)
                .collection("private").document("messaging")
                .update(
                    mapOf(
                        "themePreference" to themePreference.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "users/$uid/private/messaging"), e))
        }
    }

    suspend fun updateBio(newBio: String): Result<String> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val uid = requireUid()
        val cleanBio = newBio.trim().ifBlank { "Hey there! I am using AM AI" }.take(160)
        return try {
            val patch = mapOf(
                "bio" to cleanBio,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("messagingUsers").document(uid).update(patch).await()
            db.collection("userDirectory").document(uid).update(patch).await()
            Result.success(cleanBio)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "messagingUsers/$uid"), e))
        }
    }

    suspend fun createOrOpenDirectConversation(
        targetUid: String,
        targetName: String,
        targetAvatarUrl: String,
        targetEmailMasked: String = "",
        currentDisplayName: String,
        currentAvatarUrl: String,
        currentEmailMasked: String = ""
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
                "avatarUrl" to targetAvatarUrl.take(1024),
                "emailMasked" to targetEmailMasked.take(120)
            )
            val meMap = hashMapOf<String, Any>(
                "displayName" to currentDisplayName.ifBlank { "AM AI User" }.take(100),
                "avatarUrl" to currentAvatarUrl.take(1024),
                "emailMasked" to currentEmailMasked.take(120)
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

    suspend fun inspectAttachmentUri(
        uri: Uri,
        explicitType: MessagingMessageType? = null
    ): Result<StagedAttachment> {
        val resolver: ContentResolver = appContext.contentResolver
        return try {
            val mimeType = (resolver.getType(uri)?.ifBlank { null } ?: "application/octet-stream").lowercase(Locale.ROOT)
            if (!isAllowedAttachmentMime(mimeType)) {
                return Result.failure(IllegalArgumentException("Unsupported file type ($mimeType)."))
            }
            val fileName = resolveFileName(resolver, uri)
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .take(120)
                .ifBlank { "attachment_${System.currentTimeMillis()}" }

            val reportedSize = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) cursor.getLong(idx) else -1L
                } else -1L
            } ?: -1L

            val sizeBytes = if (reportedSize > 0L) {
                reportedSize
            } else {
                withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { stream ->
                        var total = 0L
                        val buf = ByteArray(8192)
                        while (true) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_MEDIA_BYTES) break
                        }
                        total
                    } ?: -1L
                }
            }

            if (sizeBytes <= 0L) {
                return Result.failure(IllegalArgumentException("Unable to read selected attachment."))
            }
            if (sizeBytes > MAX_MEDIA_BYTES) {
                return Result.failure(IllegalArgumentException("Attachment exceeds 25 MB limit."))
            }

            val resolvedType = explicitType ?: when {
                mimeType.startsWith("image/") -> MessagingMessageType.IMAGE
                mimeType.startsWith("video/") -> MessagingMessageType.VIDEO
                mimeType.startsWith("audio/") -> MessagingMessageType.AUDIO
                else -> MessagingMessageType.DOCUMENT
            }

            Result.success(
                StagedAttachment(
                    uri = uri,
                    fileName = fileName,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    messageType = resolvedType
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Unable to inspect file.", e))
        }
    }

    private suspend fun authorizeAttachmentUpload(
        conversationId: String,
        participantUids: List<String>,
        fileName: String,
        mimeType: String,
        sizeBytes: Long
    ): Pair<String, Map<String, String>> {
        val myUid = requireUid()
        val sorted = (participantUids + myUid).distinct().sorted()
        val participantA = sorted.getOrNull(0).orEmpty()
        val participantB = sorted.getOrNull(1).orEmpty()
        val fallbackPath = "messaging_media/$conversationId/$myUid/${System.currentTimeMillis()}_$fileName"
        val fallbackMeta = mapOf(
            "conversationId" to conversationId,
            "senderUid" to myUid,
            "participantA" to participantA,
            "participantB" to participantB
        )

        val baseUrl = backendUrlProvider().trim().trimEnd('/')
        if (baseUrl.isBlank()) return fallbackPath to fallbackMeta
        val user = auth?.currentUser ?: return fallbackPath to fallbackMeta

        return withContext(Dispatchers.IO) {
            try {
                val idToken = user.getIdToken(false).await().token ?: return@withContext fallbackPath to fallbackMeta
                val payload = JSONObject().apply {
                    put("conversationId", conversationId)
                    put("fileName", fileName)
                    put("mimeType", mimeType)
                    put("sizeBytes", sizeBytes)
                }.toString()
                val req = Request.Builder()
                    .url("$baseUrl/api/messages/attachments/authorize")
                    .addHeader("X-Firebase-Id-Token", idToken)
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.code == 403 || resp.code == 400 || resp.code == 413) {
                        val errMsg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                        throw IllegalStateException(errMsg?.ifBlank { null } ?: "Attachment authorization denied.")
                    }
                    if (!resp.isSuccessful) {
                        return@withContext fallbackPath to fallbackMeta
                    }
                    val json = JSONObject(raw)
                    val path = json.optString("storagePath").ifBlank { fallbackPath }
                    val metaObj = json.optJSONObject("customMetadata")
                    val customMeta = if (metaObj != null) {
                        mapOf(
                            "conversationId" to metaObj.optString("conversationId", conversationId),
                            "senderUid" to metaObj.optString("senderUid", myUid),
                            "participantA" to metaObj.optString("participantA", participantA),
                            "participantB" to metaObj.optString("participantB", participantB)
                        )
                    } else {
                        fallbackMeta
                    }
                    path to customMeta
                }
            } catch (e: IllegalStateException) {
                throw e
            } catch (_: Exception) {
                fallbackPath to fallbackMeta
            }
        }
    }

    suspend fun uploadAttachmentFromUri(
        conversationId: String,
        participantUids: List<String>,
        uri: Uri,
        explicitType: MessagingMessageType? = null,
        onProgress: (Int) -> Unit = {}
    ): Result<Pair<MessagingMessageType, MediaAttachmentUpload>> {
        val store = storage ?: return Result.failure(IllegalStateException("Firebase Storage unavailable"))
        requireUid()
        val resolver: ContentResolver = appContext.contentResolver

        return try {
            val mimeType = (resolver.getType(uri)?.ifBlank { null } ?: "application/octet-stream").lowercase(Locale.ROOT)
            if (!isAllowedAttachmentMime(mimeType)) {
                return Result.failure(IllegalArgumentException("Unsupported file type ($mimeType)."))
            }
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

            val (path, customMeta) = authorizeAttachmentUpload(
                conversationId = conversationId,
                participantUids = participantUids,
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = bytes.size.toLong()
            )
            val ref = store.reference.child(path)
            val metaBuilder = StorageMetadata.Builder().setContentType(mimeType)
            customMeta.forEach { (k, v) ->
                if (v.isNotBlank()) metaBuilder.setCustomMetadata(k, v)
            }
            val task = ref.putBytes(bytes, metaBuilder.build())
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
        participantUids: List<String>,
        audioFile: File,
        durationMs: Long,
        onProgress: (Int) -> Unit = {}
    ): Result<MediaAttachmentUpload> {
        val store = storage ?: return Result.failure(IllegalStateException("Firebase Storage unavailable"))
        requireUid()
        if (!audioFile.exists() || audioFile.length() <= 0L) {
            return Result.failure(IllegalArgumentException("Voice note recording is empty."))
        }
        if (audioFile.length() > MAX_MEDIA_BYTES) {
            return Result.failure(IllegalArgumentException("Voice note exceeds 25 MB limit."))
        }
        return try {
            val safeName = "voice_${System.currentTimeMillis()}.m4a"
            val (path, customMeta) = authorizeAttachmentUpload(
                conversationId = conversationId,
                participantUids = participantUids,
                fileName = safeName,
                mimeType = "audio/mp4",
                sizeBytes = audioFile.length()
            )
            val ref = store.reference.child(path)
            val metaBuilder = StorageMetadata.Builder().setContentType("audio/mp4")
            customMeta.forEach { (k, v) ->
                if (v.isNotBlank()) metaBuilder.setCustomMetadata(k, v)
            }
            val task = ref.putFile(Uri.fromFile(audioFile), metaBuilder.build())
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

    suspend fun verifyAttachmentDownloadAccess(
        conversationId: String,
        storagePath: String?
    ): Boolean {
        if (storagePath.isNullOrBlank()) return true
        val baseUrl = backendUrlProvider().trim().trimEnd('/')
        if (baseUrl.isBlank()) return true
        val user = auth?.currentUser ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val idToken = user.getIdToken(false).await().token ?: return@runCatching true
                val convEncoded = URLEncoder.encode(conversationId, "UTF-8")
                val pathEncoded = URLEncoder.encode(storagePath, "UTF-8")
                val req = Request.Builder()
                    .url("$baseUrl/api/messages/attachments/download?conversationId=$convEncoded&storagePath=$pathEncoded")
                    .addHeader("X-Firebase-Id-Token", idToken)
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    resp.isSuccessful
                }
            }.getOrDefault(true)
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
        media: MediaAttachmentUpload? = null,
        callId: String? = null,
        callType: CallType? = null,
        callStatus: CallStatus? = null,
        callDurationSec: Long? = null
    ): Result<String> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        val myUid = requireUid()
        val msgId = makeId("msg")
        val nowMs = System.currentTimeMillis()
        val cleanText = text.trim().take(8000)
        val recipientUid = conversation.participantUids.firstOrNull { it != myUid }.orEmpty()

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
        if (!callId.isNullOrBlank()) payload["callId"] = callId
        if (callType != null) payload["callType"] = callType.name
        if (callStatus != null) payload["callStatus"] = callStatus.name
        if (callDurationSec != null) payload["callDurationSec"] = callDurationSec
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
                when {
                    media?.mimeType.equals("application/vnd.am.location", ignoreCase = true) ->
                        media?.fileName?.let { "Shared Place: $it" } ?: "Shared Place"
                    type == MessagingMessageType.VOICE -> "Voice message"
                    type == MessagingMessageType.IMAGE -> media?.fileName ?: "Photo"
                    type == MessagingMessageType.VIDEO -> media?.fileName ?: "Video"
                    type == MessagingMessageType.DOCUMENT -> media?.fileName ?: "Document"
                    type == MessagingMessageType.AUDIO -> "Audio message"
                    type == MessagingMessageType.CALL_LOG -> "Call"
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

    suspend fun loadOlderMessages(
        conversationId: String,
        beforeClientCreatedAtMillis: Long,
        pageSize: Long = 30L
    ): Result<List<MessagingChatMessage>> {
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        requireUid()
        return try {
            val snap = db.collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("clientCreatedAtMillis", Query.Direction.DESCENDING)
                .whereLessThan("clientCreatedAtMillis", beforeClientCreatedAtMillis)
                .limit(pageSize)
                .get()
                .await()
            val list = snap.documents.map { it.toChatMessage(conversationId) }
                .sortedBy { it.clientCreatedAtMillis }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, "conversations/$conversationId/messages"), e))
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
                val list = snap?.documents.orEmpty()
                    .map { doc -> doc.toConversation() }
                    .filter { it.type == "DIRECT" && it.id.startsWith("dm_") }
                    .sortedByDescending { it.lastMessageAtMillis }
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeMessages(conversationId: String, limitCount: Long = 50L): Flow<List<MessagingChatMessage>> = callbackFlow {
        val db = firestore
        if (db == null || conversationId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection("conversations").document(conversationId)
            .collection("messages")
            .orderBy("clientCreatedAtMillis", Query.Direction.ASCENDING)
            .limitToLast(limitCount)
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

    fun observeCallHistory(
        conversations: List<MessagingConversation>,
        myUid: String
    ): Flow<List<CallHistoryEntry>> = callbackFlow {
        val db = firestore
        if (db == null || myUid.isBlank() || conversations.isEmpty()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val callsByConv = mutableMapOf<String, List<CallHistoryEntry>>()
        val convLookup = conversations.associateBy { it.id }
        val registrations = conversations.take(15).map { conv ->
            db.collection("conversations").document(conv.id)
                .collection("calls")
                .orderBy("startedAtMillis", Query.Direction.DESCENDING)
                .limit(12)
                .addSnapshotListener { snap, _ ->
                    val convObj = convLookup[conv.id]
                    val items = snap?.documents.orEmpty().mapNotNull { doc ->
                        val callerUid = doc.getString("callerUid").orEmpty()
                        val calleeUid = doc.getString("calleeUid").orEmpty()
                        if (callerUid.isBlank() && calleeUid.isBlank()) return@mapNotNull null
                        val isOutgoing = callerUid == myUid
                        val peerUid = if (isOutgoing) calleeUid else callerUid
                        val summary = convObj?.participantProfiles?.get(peerUid)
                        val peerName = summary?.displayName?.takeIf { it.isNotBlank() }
                            ?: (if (isOutgoing) doc.getString("calleeName") else doc.getString("callerName"))
                            ?: "AM AI User"
                        val started = doc.getLong("startedAtMillis") ?: 0L
                        val ended = doc.getLong("endedAtMillis") ?: started
                        val status = CallStatus.fromString(doc.getString("status"))
                        val durationSec = if (status == CallStatus.ENDED && ended > started) {
                            ((ended - started) / 1000L).coerceAtLeast(1L)
                        } else {
                            0L
                        }
                        CallHistoryEntry(
                            id = doc.id,
                            conversationId = conv.id,
                            peerUid = peerUid,
                            peerName = peerName,
                            peerAvatarUrl = summary?.avatarUrl.orEmpty(),
                            callType = CallType.fromString(doc.getString("callType")),
                            isOutgoing = isOutgoing,
                            status = status,
                            durationSec = durationSec,
                            timestampMillis = started
                        )
                    }
                    callsByConv[conv.id] = items
                    val allSorted = callsByConv.values.flatten().sortedByDescending { it.timestampMillis }.take(40)
                    trySend(allSorted)
                }
        }
        awaitClose { registrations.forEach { it.remove() } }
    }

    private fun DocumentSnapshot.toDirectoryResult(): UserDirectoryResult {
        return UserDirectoryResult(
            uid = getString("uid") ?: id,
            displayName = getString("displayName") ?: "AM AI User",
            emailMasked = getString("emailMasked").orEmpty(),
            avatarUrl = getString("avatarUrl").orEmpty(),
            bio = getString("bio").orEmpty(),
            online = getBoolean("online") == true,
            lastHeartbeatAtMillis = getLong("lastHeartbeatAtMillis") ?: 0L,
            lastSeenAtMillis = getLong("lastSeenAtMillis") ?: 0L,
            showOnlineStatus = getBoolean("showOnlineStatus") ?: true
        )
    }

    private fun DocumentSnapshot.toPublicProfile(fallbackUid: String): MessagingPublicProfile {
        return MessagingPublicProfile(
            uid = getString("uid") ?: fallbackUid,
            displayName = getString("displayName") ?: "AM AI User",
            displayNameLower = getString("displayNameLower").orEmpty(),
            avatarUrl = getString("avatarUrl").orEmpty(),
            emailMasked = getString("emailMasked").orEmpty(),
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
                emailMasked = map["emailMasked"] as? String ?: "",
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
            type = "DIRECT",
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
            callId = getString("callId"),
            callType = getString("callType")?.let { CallType.fromString(it) },
            callStatus = getString("callStatus")?.let { CallStatus.fromString(it) },
            callDurationSec = (get("callDurationSec") as? Number)?.toLong(),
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

        private val ALLOWED_MIME_PREFIXES = listOf("image/", "video/", "audio/")
        private val ALLOWED_EXACT_MIMES = setOf(
            "application/pdf",
            "text/plain",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/zip",
            "application/octet-stream"
        )

        fun isAllowedAttachmentMime(mime: String): Boolean {
            val clean = mime.trim().lowercase(Locale.ROOT)
            if (clean.isEmpty()) return false
            if (ALLOWED_MIME_PREFIXES.any { clean.startsWith(it) }) return true
            return clean in ALLOWED_EXACT_MIMES
        }
    }
}
