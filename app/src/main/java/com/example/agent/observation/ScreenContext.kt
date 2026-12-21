package com.example.agent.observation

import com.example.agent.core.PromptInjectionFence
import java.security.MessageDigest

enum class ScreenElementRole {
    BUTTON,
    TEXT_FIELD,
    SEARCH_BAR,
    NAV_TAB,
    MENU,
    DIALOG,
    LIST,
    CONTACT_ROW,
    APP_TITLE,
    MESSAGE_TEXT,
    LOADING,
    ERROR,
    PERMISSION_DIALOG,
    TEXT
}

data class ScreenBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = left + width / 2
    val centerY: Int get() = top + height / 2
    val isValid: Boolean get() = width > 0 && height > 0
}

data class ScreenElement(
    val id: String,
    val role: ScreenElementRole,
    val text: String,
    val contentDescription: String,
    val className: String,
    val viewId: String,
    val bounds: ScreenBounds,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isPassword: Boolean = false
) {
    val displayLabel: String
        get() = text.ifBlank { contentDescription }.trim()
}

data class RawScreenNode(
    val text: String = "",
    val contentDescription: String = "",
    val className: String = "",
    val viewId: String = "",
    val bounds: ScreenBounds = ScreenBounds(0, 0, 0, 0),
    val isClickable: Boolean = false,
    val isEditable: Boolean = false,
    val isScrollable: Boolean = false,
    val isPassword: Boolean = false
)

data class ScreenContext(
    val packageName: String,
    val appLabel: String,
    val activityName: String = "",
    val visibleText: List<String> = emptyList(),
    val elements: List<ScreenElement> = emptyList(),
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400,
    val navigationState: String = "unknown",
    val isLoading: Boolean = false,
    val hasVisibleError: Boolean = false,
    val isPermissionDialog: Boolean = false,
    val hasOtpOrPasswordPrompt: Boolean = false,
    val hasUntrustedInjectionFlag: Boolean = false,
    val structureHash: String = "",
    val source: String = "accessibility",
    val timestamp: Long = System.currentTimeMillis()
) {
    val interactiveElements: List<ScreenElement>
        get() = elements.filter { it.isClickable || it.isEditable || it.isScrollable }

    fun toSummaryLine(): String {
        val parts = mutableListOf<String>()
        if (appLabel.isNotBlank()) parts.add(appLabel)
        parts.add("${elements.size} nodes (${interactiveElements.size} interactive)")
        if (isLoading) parts.add("loading")
        if (isPermissionDialog) parts.add("permission dialog")
        if (hasOtpOrPasswordPrompt) parts.add("protected input")
        if (hasVisibleError) parts.add("error visible")
        if (hasUntrustedInjectionFlag) parts.add("untrusted text filtered")
        return parts.joinToString(" • ")
    }
}

/**
 * Pure Kotlin ScreenUnderstandingEngine (JVM unit-testable) that converts raw
 * accessibility nodes into a structured, sanitized ScreenContext snapshot.
 */
object ScreenUnderstandingEngine {

    private val LOADING_WORDS = Regex("(?i)\\b(loading|please\\s+wait|syncing|connecting|buffering)\\b")
    private val ERROR_WORDS = Regex("(?i)\\b(something\\s+went\\s+wrong|couldn'?t\\s+(?:load|send|connect)|no\\s+internet|network\\s+error|failed\\s+to|try\\s+again|unable\\s+to)\\b")
    private val PERMISSION_PACKAGES = setOf(
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.android.packageinstaller"
    )

    fun buildContext(
        packageName: String,
        appLabel: String,
        activityName: String = "",
        rawNodes: List<RawScreenNode>,
        screenWidthPx: Int = 1080,
        screenHeightPx: Int = 2400,
        source: String = "accessibility"
    ): ScreenContext {
        val elements = mutableListOf<ScreenElement>()
        val visibleLines = mutableListOf<String>()
        var isLoading = false
        var hasError = false
        var hasSensitiveInput = false
        var hasInjection = false
        val isPermPkg = packageName in PERMISSION_PACKAGES
        var isPermDialog = isPermPkg

        rawNodes.take(220).forEachIndexed { idx, node ->
            val scanText = PromptInjectionFence.scanAndFence(node.text)
            val scanDesc = PromptInjectionFence.scanAndFence(node.contentDescription)
            if (scanText.isSuspicious || scanDesc.isSuspicious) hasInjection = true

            val safeText = if (node.isPassword) "[PASSWORD_FIELD]" else scanText.sanitizedText
            val safeDesc = scanDesc.sanitizedText
            if (node.isPassword) hasSensitiveInput = true

            val combined = "$safeText $safeDesc ${node.viewId}".trim()
            if (combined.isBlank() && !node.isClickable && !node.isEditable && !node.isScrollable) {
                return@forEachIndexed
            }

            if (node.className.contains("ProgressBar", ignoreCase = true) || LOADING_WORDS.containsMatchIn(safeText)) {
                isLoading = true
            }
            if (ERROR_WORDS.containsMatchIn(safeText)) {
                hasError = true
            }
            if (PromptInjectionFence.containsOtpOrVerificationCode(node.text) ||
                Regex("(?i)\\b(enter\\s+(?:otp|pin|passcode|password)|verify\\s+it'?s\\s+you|captcha)\\b").containsMatchIn(safeText)
            ) {
                hasSensitiveInput = true
            }
            if (Regex("(?i)\\ballow\\b.*\\b(access|permission|contacts|camera|microphone|location|notifications?)\\b").containsMatchIn(safeText)) {
                isPermDialog = true
            }

            val role = classifyRole(node, safeText, safeDesc, isPermDialog)
            val element = ScreenElement(
                id = "el_$idx",
                role = role,
                text = safeText.take(200),
                contentDescription = safeDesc.take(200),
                className = node.className.substringAfterLast('.'),
                viewId = node.viewId.substringAfterLast('/'),
                bounds = node.bounds,
                isClickable = node.isClickable,
                isEditable = node.isEditable,
                isScrollable = node.isScrollable,
                isPassword = node.isPassword
            )
            elements.add(element)
            if (safeText.isNotBlank() && !node.isPassword && visibleLines.size < 80) {
                if (safeText !in visibleLines) visibleLines.add(safeText.take(180))
            }
        }

        val navState = when {
            isPermDialog -> "permission_dialog"
            elements.any { it.role == ScreenElementRole.SEARCH_BAR } -> "search_active"
            elements.any { it.role == ScreenElementRole.DIALOG } -> "dialog"
            isLoading -> "loading"
            elements.any { it.isScrollable } -> "scrollable_content"
            else -> "ready"
        }

        val hashInput = buildString {
            append(packageName).append('|')
            append(navState).append('|')
            elements.take(40).forEach {
                append(it.role.name).append(':').append(it.displayLabel.take(24)).append(';')
            }
        }

        return ScreenContext(
            packageName = packageName,
            appLabel = appLabel.ifBlank { packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() } },
            activityName = activityName,
            visibleText = visibleLines,
            elements = elements,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            navigationState = navState,
            isLoading = isLoading,
            hasVisibleError = hasError,
            isPermissionDialog = isPermDialog,
            hasOtpOrPasswordPrompt = hasSensitiveInput,
            hasUntrustedInjectionFlag = hasInjection,
            structureHash = sha256Short(hashInput),
            source = source
        )
    }

    private fun classifyRole(
        node: RawScreenNode,
        safeText: String,
        safeDesc: String,
        isPermDialog: Boolean
    ): ScreenElementRole {
        val cls = node.className.lowercase()
        val vid = node.viewId.lowercase()
        val label = "$safeText $safeDesc".lowercase()
        return when {
            isPermDialog -> ScreenElementRole.PERMISSION_DIALOG
            cls.contains("progressbar") -> ScreenElementRole.LOADING
            node.isEditable && (vid.contains("search") || label.contains("search")) -> ScreenElementRole.SEARCH_BAR
            node.isEditable -> ScreenElementRole.TEXT_FIELD
            vid.contains("search") && node.isClickable -> ScreenElementRole.SEARCH_BAR
            cls.contains("button") || (node.isClickable && label.length <= 28 && !node.isScrollable) -> ScreenElementRole.BUTTON
            cls.contains("recyclerview") || cls.contains("listview") || node.isScrollable -> ScreenElementRole.LIST
            vid.contains("tab") || label.contains("tab") -> ScreenElementRole.NAV_TAB
            vid.contains("menu") || label.contains("more options") -> ScreenElementRole.MENU
            vid.contains("dialog") || vid.contains("alert") -> ScreenElementRole.DIALOG
            vid.contains("contact") || vid.contains("row_name") || vid.contains("conversations_row_contact_name") -> ScreenElementRole.CONTACT_ROW
            vid.contains("message") || vid.contains("msg_text") -> ScreenElementRole.MESSAGE_TEXT
            vid.contains("toolbar") || vid.contains("title") -> ScreenElementRole.APP_TITLE
            ERROR_WORDS.containsMatchIn(safeText) -> ScreenElementRole.ERROR
            else -> ScreenElementRole.TEXT
        }
    }

    fun findDuplicateTextCandidates(context: ScreenContext, query: String): List<ScreenElement> {
        val clean = query.trim().lowercase()
        if (clean.isBlank()) return emptyList()
        return context.elements.filter {
            (it.isClickable || it.role == ScreenElementRole.CONTACT_ROW || it.role == ScreenElementRole.TEXT) &&
                (it.text.lowercase().contains(clean) || it.contentDescription.lowercase().contains(clean))
        }.distinctBy { "${it.displayLabel.lowercase()}|${it.bounds.top / 40}" }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
