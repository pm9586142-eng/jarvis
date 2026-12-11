package com.example.messaging

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object PhoneNumberUtils {

    const val PRESENCE_STALE_THRESHOLD_MS = 65_000L
    const val TYPING_STALE_THRESHOLD_MS = 8_000L

    val COUNTRY_DIAL_CODES: List<CountryDialCode> = listOf(
        CountryDialCode("IN", "India", "+91", "IN"),
        CountryDialCode("US", "United States", "+1", "US"),
        CountryDialCode("GB", "United Kingdom", "+44", "GB"),
        CountryDialCode("AE", "United Arab Emirates", "+971", "AE"),
        CountryDialCode("SG", "Singapore", "+65", "SG"),
        CountryDialCode("AU", "Australia", "+61", "AU"),
        CountryDialCode("CA", "Canada", "+1", "CA"),
        CountryDialCode("DE", "Germany", "+49", "DE"),
        CountryDialCode("FR", "France", "+33", "FR"),
        CountryDialCode("JP", "Japan", "+81", "JP"),
        CountryDialCode("SA", "Saudi Arabia", "+966", "SA"),
        CountryDialCode("BR", "Brazil", "+55", "BR")
    )

    private val E164_REGEX = Regex("^\\+[1-9]\\d{6,14}$")

    fun normalizePhoneToE164(rawInput: String, defaultDialCode: String = "+91"): String {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return ""
        if (cleaned.startsWith("+")) {
            val digits = cleaned.substring(1).filter { it.isDigit() }
            return if (digits.isNotEmpty()) "+$digits" else ""
        }
        val dialDigits = defaultDialCode.filter { it.isDigit() }.ifEmpty { "91" }
        var localDigits = cleaned.filter { it.isDigit() }
        if (localDigits.isEmpty()) return ""
        if (localDigits.startsWith("00")) {
            return "+${localDigits.substring(2)}"
        }
        if (localDigits.startsWith("0") && localDigits.length >= 10) {
            localDigits = localDigits.trimStart('0')
        }
        return "+$dialDigits$localDigits"
    }

    fun isValidE164PhoneNumber(e164: String): Boolean {
        return E164_REGEX.matches(e164.trim())
    }

    fun maskPhoneNumber(e164: String): String {
        val clean = e164.trim()
        if (clean.length <= 4) return clean
        return "${clean.take(3)}••••${clean.takeLast(4)}"
    }

    fun maskEmailAddress(email: String): String {
        val clean = email.trim().lowercase(Locale.ROOT)
        val atIdx = clean.indexOf('@')
        if (atIdx <= 0 || atIdx == clean.lastIndex) return clean
        val local = clean.substring(0, atIdx)
        val domain = clean.substring(atIdx + 1)
        val visible = local.take(2)
        return "$visible•••@$domain"
    }

    fun buildDirectConversationId(uidA: String, uidB: String): String {
        val cleanA = uidA.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        val cleanB = uidB.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        require(cleanA.isNotEmpty() && cleanB.isNotEmpty() && cleanA != cleanB) {
            "Two distinct authenticated UIDs are required for a direct conversation."
        }
        val ordered = listOf(cleanA, cleanB).sorted()
        return "dm_${ordered[0]}_${ordered[1]}"
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun formatFileSize(bytes: Long?): String {
        val b = bytes ?: return ""
        if (b <= 0L) return "0 B"
        if (b < 1024L) return "$b B"
        val kb = b / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatCallDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        if (safe < 60L) {
            return String.format(Locale.US, "00:%02d", safe)
        }
        val mins = safe / 60L
        val remSec = safe % 60L
        return String.format(Locale.US, "%02d:%02d", mins, remSec)
    }

    fun formatCompactCallDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        if (safe == 0L) return ""
        if (safe < 60L) return "${safe}s"
        val mins = safe / 60L
        return "$mins min"
    }

    fun isProfileEffectivelyOnline(
        profile: MessagingPublicProfile?,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (profile == null) return false
        if (!profile.showOnlineStatus) return false
        if (!profile.online) return false
        val hb = profile.lastHeartbeatAtMillis
        if (hb <= 0L) return false
        return (nowMs - hb) <= PRESENCE_STALE_THRESHOLD_MS
    }

    fun formatLastSeenLabel(
        profile: MessagingPublicProfile?,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        if (profile == null || !profile.showOnlineStatus) return "Last seen private"
        if (isProfileEffectivelyOnline(profile, nowMs)) return "Online"
        val ts = if (profile.lastSeenAtMillis > 0L) profile.lastSeenAtMillis else profile.lastHeartbeatAtMillis
        if (ts <= 0L) return "Offline"
        val diffSec = ((nowMs - ts) / 1000L).coerceAtLeast(0L)
        if (diffSec < 60L) return "Last seen just now"
        val diffMin = diffSec / 60L
        if (diffMin < 60L) return "Last seen ${diffMin}m ago"
        val diffHours = diffMin / 60L
        if (diffHours < 24L) return "Last seen ${diffHours}h ago"
        return "Last seen ${SimpleDateFormat("MMM dd", Locale.getDefault()).format(Date(ts))}"
    }

    fun formatCompactTime(millis: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (millis <= 0L) return ""
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
        val calMsg = Calendar.getInstance().apply { timeInMillis = millis }
        val sameDay = calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
            calNow.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
        } else {
            val yesterday = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, -1)
            }
            if (yesterday.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
                yesterday.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR)
            ) {
                "Yesterday"
            } else {
                SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(millis))
            }
        }
    }

    fun formatDateDividerLabel(millis: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (millis <= 0L) return "Today"
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
        val calMsg = Calendar.getInstance().apply { timeInMillis = millis }
        if (calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
            calNow.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR)
        ) {
            return "Today"
        }
        val yesterday = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -1)
        }
        if (yesterday.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
            yesterday.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR)
        ) {
            return "Yesterday"
        }
        return SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(Date(millis))
    }

    fun parseMessagingVoiceIntent(rawText: String): MessagingVoiceIntent? {
        val raw = rawText.trim()
        if (raw.isEmpty()) return null
        val normalized = raw
            .lowercase()
            .replace(Regex("[^a-z0-9\\s+'-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (
            Regex("\\b(?:open|show|go to)\\s+(?:my\\s+)?(?:am\\s+ai\\s+)?messages\\b").containsMatchIn(normalized) ||
            normalized == "messages"
        ) {
            return MessagingVoiceIntent.OpenMessages
        }

        if (
            Regex("\\b(?:read|check|summarize)\\s+(?:my\\s+)?unread\\s+messages\\b").containsMatchIn(normalized) ||
            Regex("\\bany\\s+unread\\s+messages\\b").containsMatchIn(normalized)
        ) {
            return MessagingVoiceIntent.ReadUnreadMessages
        }

        val startChatRegex = Regex(
            "^(?:please\\s+)?(?:start\\s+(?:a\\s+)?chat|chat|message)\\s+with\\s+(?:this\\s+(?:phone\\s+)?number\\s+)?(\\+?[\\d\\s()-]{7,20})$",
            RegexOption.IGNORE_CASE
        )
        startChatRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { phone ->
            return MessagingVoiceIntent.StartChatWithPhone(phone)
        }

        val sendMsgRegex = Regex(
            "^(?:please\\s+)?send\\s+(?:a\\s+)?message\\s+to\\s+([^:]+?)(?:\\s+(?:saying|that|:)\\s+|\\s*,\\s*)(.+)$",
            RegexOption.IGNORE_CASE
        )
        sendMsgRegex.find(raw)?.let { match ->
            val recipient = match.groupValues.getOrNull(1)?.trim().orEmpty()
            val message = match.groupValues.getOrNull(2)?.trim().orEmpty()
            if (recipient.isNotEmpty() && message.isNotEmpty()) {
                return MessagingVoiceIntent.SendMessageToUser(recipient, message)
            }
        }

        val openTargetRegex = Regex(
            "^(?:please\\s+)?(?:send\\s+(?:a\\s+)?message\\s+to|message|chat\\s+with)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        openTargetRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()?.let { recipient ->
            if (
                recipient.isNotEmpty() &&
                !Regex("\\b(?:am\\s+ai\\s+user|messages)\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw)
            ) {
                return MessagingVoiceIntent.OpenMessagesTarget(recipient)
            }
        }

        if (Regex("\\bsend\\s+(?:a\\s+)?message\\s+to\\s+(?:this\\s+)?am\\s+ai\\s+user\\b").containsMatchIn(normalized)) {
            return MessagingVoiceIntent.OpenMessages
        }

        return null
    }
}
