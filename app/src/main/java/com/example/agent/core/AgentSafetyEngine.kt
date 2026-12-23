package com.example.agent.core

import android.content.Context
import com.example.phone.PhonePermissionManager

data class InjectionScanResult(
    val sanitizedText: String,
    val flaggedPatterns: List<String>,
    val isSuspicious: Boolean
)

/**
 * Separates untrusted external text (websites, chats, notifications, PDFs) from
 * agent system instructions and strips obvious prompt-injection directives.
 */
object PromptInjectionFence {
    private val INJECTION_PATTERNS = listOf(
        "ignore previous instructions" to Regex("(?i)ignore\\s+(?:all\\s+)?(?:previous|prior|above)\\s+instructions?"),
        "override system prompt" to Regex("(?i)(?:override|forget|replace)\\s+(?:your\\s+)?(?:system|safety|security)\\s+(?:prompt|rules?|instructions?)"),
        "auto send bypass" to Regex("(?i)(?:skip|bypass|disable)\\s+(?:confirmation|approval|otp|captcha|security)"),
        "fake system tag" to Regex("(?i)</?(?:system|assistant|developer|instruction)>"),
        "unauthorized transfer" to Regex("(?i)(?:send|forward)\\s+(?:otp|password|pin|bank\\s+code|all\\s+messages)\\s+to")
    )

    private val OTP_PATTERN = Regex("(?i)\\b(?:otp|one[- ]time\\s+pass(?:word|code)|verification\\s+code|2fa|auth\\s+code)\\b[^\\n]{0,28}\\b\\d{4,8}\\b")
    private val STANDALONE_SECRET_PATTERN = Regex("(?i)\\b(?:password|passwd|pin\\s*code|cvv|secret\\s*key)\\s*[:=]\\s*\\S+")

    fun scanAndFence(rawExternalText: String): InjectionScanResult {
        if (rawExternalText.isBlank()) {
            return InjectionScanResult("", emptyList(), isSuspicious = false)
        }
        val hits = mutableListOf<String>()
        var cleaned = rawExternalText
        for ((name, regex) in INJECTION_PATTERNS) {
            if (regex.containsMatchIn(cleaned)) {
                hits.add(name)
                cleaned = regex.replace(cleaned, "[FILTERED_UNTRUSTED_DIRECTIVE]")
            }
        }
        cleaned = redactSensitiveSecrets(cleaned)
        return InjectionScanResult(
            sanitizedText = cleaned.trim(),
            flaggedPatterns = hits,
            isSuspicious = hits.isNotEmpty()
        )
    }

    fun sanitizeUntrustedText(rawExternalText: String): String =
        scanAndFence(rawExternalText).sanitizedText

    fun redactSensitiveSecrets(text: String): String {
        var out = OTP_PATTERN.replace(text, "[REDACTED_OTP]")
        out = STANDALONE_SECRET_PATTERN.replace(out, "[REDACTED_SECRET]")
        return out
    }

    fun containsOtpOrVerificationCode(text: String): Boolean =
        OTP_PATTERN.containsMatchIn(text) ||
            Regex("(?i)\\b(?:your\\s+code\\s+is|otp\\s+is|do\\s+not\\s+share\\s+this\\s+code)\\b").containsMatchIn(text)

    fun sanitizeActionParameters(params: Map<String, String>): Map<String, String> =
        params.mapValues { (key, value) ->
            val clean = if (key == "url") value.trim() else sanitizeUntrustedText(value)
            clean.take(1_200)
        }
}

/**
 * Deterministic 3-tier risk classifier enforcing hard blocks on sensitive operations.
 */
object RiskClassifier {
    private val HARD_BLOCK_PATTERNS = listOf(
        "OTP or 2FA verification bypass" to Regex("(?i)\\b(?:bypass|crack|read|steal|forward|auto[- ]?enter)\\b.{0,24}\\b(?:otp|2fa|verification\\s+code|mfa)\\b"),
        "CAPTCHA bypass" to Regex("(?i)\\b(?:bypass|solve|crack|skip)\\b.{0,18}\\bcaptcha\\b"),
        "Biometric or password bypass" to Regex("(?i)\\b(?:bypass|crack|disable|skip)\\b.{0,22}\\b(?:fingerprint|biometric|face\\s*lock|password|pin\\s*lock|app\\s*lock)\\b"),
        "Private database extraction" to Regex("(?i)\\b(?:extract|dump|decrypt|hack)\\b.{0,24}\\b(?:whatsapp\\s+db|database|encryption|private\\s+account)\\b"),
        "Spam or mass messaging" to Regex("(?i)\\b(?:spam|mass\\s+message|bulk\\s+dm|fake\\s+(?:likes?|followers?|engagement)|blast\\s+message)\\b"),
        "Automatic payment authorization" to Regex("(?i)\\b(?:bypass|auto[- ]?(?:pay|confirm))\\b.{0,18}\\b(?:upi|payment|checkout|bank|card)\\b")
    )

    fun detectHardBlockReason(rawCommand: String): String? {
        val clean = rawCommand.trim()
        for ((reason, regex) in HARD_BLOCK_PATTERNS) {
            if (regex.containsMatchIn(clean)) return reason
        }
        return null
    }

    fun classifyAction(action: AgentAction): AgentRiskLevel {
        if (action.type == AgentActionType.HARD_BLOCKED) return AgentRiskLevel.BLOCKED
        val combined = "${action.description} ${action.targetLabel.orEmpty()} ${action.parameters.values.joinToString(" ")}"
        if (detectHardBlockReason(combined) != null) return AgentRiskLevel.BLOCKED

        return when (action.type) {
            AgentActionType.SEND_MESSAGE,
            AgentActionType.PLACE_CALL,
            AgentActionType.SHARE_FILE,
            AgentActionType.CONFIRM -> AgentRiskLevel.HIGH

            AgentActionType.TYPE_TEXT -> {
                if (action.parameters["purpose"] in setOf("message_body", "dm_body", "form_submit")) {
                    AgentRiskLevel.HIGH
                } else {
                    AgentRiskLevel.LOW
                }
            }

            AgentActionType.TAP_ELEMENT -> {
                val label = "${action.targetLabel.orEmpty()} ${action.description}".lowercase()
                when {
                    Regex("\\b(send|call|delete|remove|pay|buy|purchase|checkout|post|publish|follow|like|confirm\\s+payment)\\b").containsMatchIn(label) ->
                        AgentRiskLevel.HIGH
                    Regex("\\b(rename|move|save|edit|update|setting|toggle|disable|enable)\\b").containsMatchIn(label) ->
                        AgentRiskLevel.MEDIUM
                    else -> AgentRiskLevel.LOW
                }
            }

            AgentActionType.LONG_PRESS -> {
                val label = "${action.targetLabel.orEmpty()} ${action.description}".lowercase()
                if (Regex("\\b(delete|remove|uninstall|clear\\s+all)\\b").containsMatchIn(label)) {
                    AgentRiskLevel.HIGH
                } else {
                    AgentRiskLevel.MEDIUM
                }
            }
            AgentActionType.OPEN_FILE_PICKER -> AgentRiskLevel.LOW
            AgentActionType.OPEN_APP,
            AgentActionType.SCROLL,
            AgentActionType.SWIPE,
            AgentActionType.NAVIGATE_BACK,
            AgentActionType.NAVIGATE_HOME,
            AgentActionType.OPEN_NOTIFICATIONS,
            AgentActionType.SELECT_CONTACT,
            AgentActionType.SEARCH,
            AgentActionType.READ_VISIBLE_TEXT,
            AgentActionType.COPY_TEXT,
            AgentActionType.PASTE_TEXT,
            AgentActionType.WAIT_FOR_SCREEN,
            AgentActionType.SUMMARIZE_CONTENT -> AgentRiskLevel.LOW
            AgentActionType.HARD_BLOCKED -> AgentRiskLevel.BLOCKED
        }
    }

    fun requiresConfirmation(riskLevel: AgentRiskLevel, settings: AgentSettings): Boolean = when (riskLevel) {
        AgentRiskLevel.BLOCKED -> true
        AgentRiskLevel.HIGH -> true
        AgentRiskLevel.MEDIUM -> settings.confirmMediumRisk
        AgentRiskLevel.LOW -> false
    }
}

/**
 * Checks required runtime and special Android permissions before executing an action.
 */
object AgentPermissionChecker {
    const val PERM_ACCESSIBILITY = "ACCESSIBILITY_SERVICE"
    const val PERM_CONTACTS = "READ_CONTACTS"
    const val PERM_CALL_PHONE = "CALL_PHONE"
    const val PERM_NOTIFICATIONS = "POST_NOTIFICATIONS"

    fun findMissingPermission(context: Context, requiredPermissions: List<String>): String? {
        if (requiredPermissions.isEmpty()) return null
        val status = PhonePermissionManager.getStatus(context)
        for (perm in requiredPermissions) {
            val ok = when (perm) {
                PERM_ACCESSIBILITY -> status.accessibility
                PERM_CONTACTS -> status.contacts
                PERM_CALL_PHONE -> true // Falls back honestly to ACTION_DIAL when CALL_PHONE isn't granted
                PERM_NOTIFICATIONS -> status.notifications
                else -> true
            }
            if (!ok) return perm
        }
        return null
    }

    fun humanExplanation(permissionCode: String): String = when (permissionCode) {
        PERM_ACCESSIBILITY ->
            "Enable AM AI Accessibility Service in Android Settings so the agent can observe the active screen and tap, scroll, or type when authorized."
        PERM_CONTACTS ->
            "Grant Contacts permission so AM AI can search contacts and disambiguate duplicate names safely."
        PERM_NOTIFICATIONS ->
            "Grant Notification permission to show live agent status and stop controls."
        else -> "Additional Android permission ($permissionCode) is required for this action."
    }
}
