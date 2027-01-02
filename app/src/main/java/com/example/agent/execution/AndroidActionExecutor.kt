package com.example.agent.execution

import android.content.Context
import com.example.agent.applications.ApplicationAgent
import com.example.agent.applications.ChromeAgent
import com.example.agent.applications.DeviceUtilityAgent
import com.example.agent.applications.FileAgent
import com.example.agent.applications.GmailAgent
import com.example.agent.applications.InstagramAgent
import com.example.agent.applications.WhatsAppAgent
import com.example.agent.applications.YouTubeAgent
import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentErrorClassifier
import com.example.agent.core.AgentErrorKind
import com.example.agent.core.AgentExecutionOutcome
import com.example.agent.core.AgentLanguage
import com.example.agent.core.AgentMemoryManager
import com.example.agent.core.AgentPermissionChecker
import com.example.agent.core.AgentToolRegistry
import com.example.agent.core.PromptInjectionFence
import com.example.agent.core.ReasoningProvider
import com.example.agent.core.ToolExecutionProvider
import com.example.agent.observation.ScreenContext
import com.example.phone.AMAccessibilityService
import com.example.phone.PhoneActionExecutor

/**
 * Executes typed AgentActions by preferring official Android Intents and semantic
 * Accessibility actions, delegating OS primitives to PhoneActionExecutor.
 */
class AndroidActionExecutor(
    private val context: Context,
    private val phoneActionExecutor: PhoneActionExecutor,
    private val appAgent: ApplicationAgent,
    private val whatsAppAgent: WhatsAppAgent,
    private val instagramAgent: InstagramAgent,
    private val fileAgent: FileAgent,
    private val memoryManager: AgentMemoryManager,
    private val reasoningProvider: ReasoningProvider,
    private val onRequestFilePicker: () -> Unit = {}
) : ToolExecutionProvider {

    private var lastExtractedText: String = ""
    @Volatile
    private var cancelled: Boolean = false
    private val chromeAgent = ChromeAgent(context)
    private val gmailAgent = GmailAgent(context, appAgent)
    private val youTubeAgent = YouTubeAgent(appAgent)
    private val deviceUtilityAgent = DeviceUtilityAgent(context)

    fun cancelInFlight() {
        cancelled = true
    }

    override suspend fun execute(
        action: AgentAction,
        screenContext: ScreenContext?,
        confirmed: Boolean
    ): AgentExecutionOutcome {
        cancelled = false
        val safeAction = action.copy(
            parameters = PromptInjectionFence.sanitizeActionParameters(action.parameters)
        )
        // Hard block guard
        if (safeAction.type == AgentActionType.HARD_BLOCKED) {
            return AgentExecutionOutcome(
                ok = false,
                message = safeAction.description,
                code = "HARD_BLOCKED",
                errorKind = AgentErrorKind.TOOL_FAILURE
            )
        }

        val validation = AgentToolRegistry.validate(safeAction)
        if (!validation.valid) {
            return AgentExecutionOutcome(
                ok = false,
                message = validation.errors.joinToString(" "),
                code = "INVALID_TOOL_INPUT",
                errorKind = AgentErrorKind.TOOL_FAILURE
            )
        }

        // Permission check
        val missing = AgentPermissionChecker.findMissingPermission(context, safeAction.requiredPermissions)
        if (missing != null && safeAction.type != AgentActionType.READ_VISIBLE_TEXT) {
            return AgentExecutionOutcome(
                ok = false,
                message = AgentPermissionChecker.humanExplanation(missing),
                missingPermission = missing,
                code = "PERMISSION_REQUIRED",
                errorKind = AgentErrorClassifier.classify("PERMISSION_REQUIRED", missing)
            )
        }

        if (cancelled) {
            return AgentExecutionOutcome(
                ok = false,
                message = "Cancelled before executing ${safeAction.description}.",
                code = "CANCELLED",
                errorKind = AgentErrorKind.USER_INTERRUPTION
            )
        }

        return when (safeAction.type) {
            AgentActionType.OPEN_APP -> {
                val app = safeAction.parameters["appName"] ?: safeAction.targetApp.orEmpty()
                val lowerApp = app.lowercase()
                val res = when {
                    lowerApp.startsWith("settings:") -> deviceUtilityAgent.openSettingsPanel(app.substringAfter(':'))
                    lowerApp == "settings" || lowerApp == "android settings" -> deviceUtilityAgent.openSettingsPanel("")
                    lowerApp == "gmail" -> gmailAgent.openInbox()
                    lowerApp == "youtube" -> youTubeAgent.open()
                    !safeAction.parameters["url"].isNullOrBlank() -> chromeAgent.openUrl(safeAction.parameters["url"].orEmpty())
                    else -> appAgent.launchApp(app)
                }
                if (res.ok) {
                    memoryManager.updateContext { it.copy(lastAppLabel = app, lastAppPackage = res.targetAppOpened) }
                }
                res
            }

            AgentActionType.SELECT_CONTACT -> {
                val query = action.parameters["query"] ?: action.targetLabel.orEmpty()
                val res = whatsAppAgent.searchContacts(query)
                if (res.ok && res.candidates.size == 1) {
                    val only = res.candidates.first()
                    memoryManager.updateContext {
                        it.copy(lastContactName = only.title, lastContactPhone = only.value)
                    }
                }
                res
            }

            AgentActionType.SEND_MESSAGE -> {
                val channel = action.parameters["channel"].orEmpty().lowercase()
                val recipient = action.parameters["recipient"] ?: action.targetLabel.orEmpty()
                val body = action.parameters["body"].orEmpty()
                if (!confirmed) {
                    return AgentExecutionOutcome(
                        ok = true,
                        message = "Awaiting explicit confirmation before sending message.",
                        requiresConfirmation = true,
                        code = "CONFIRMATION_REQUIRED"
                    )
                }
                val ctx = memoryManager.taskContext.value
                when (channel) {
                    "instagram" -> instagramAgent.prepareConfirmedDm(recipient.ifBlank { ctx.lastInstagramHandle.orEmpty() }, body)
                    "gmail", "email" -> gmailAgent.composeDraft(recipient, action.parameters["subject"].orEmpty(), body)
                    "sms", "messages" -> {
                        val phone = if (recipient.isBlank() || ctx.lastContactName.equals(recipient, ignoreCase = true)) {
                            ctx.lastContactPhone.orEmpty().ifBlank { recipient }
                        } else {
                            recipient
                        }
                        deviceUtilityAgent.openSmsDraft(phone, body)
                    }
                    else -> {
                        val phone = if (recipient.isBlank() || ctx.lastContactName.equals(recipient, ignoreCase = true)) {
                            ctx.lastContactPhone.orEmpty()
                        } else {
                            ""
                        }
                        whatsAppAgent.sendConfirmedMessage(recipient, phone, body)
                    }
                }
            }

            AgentActionType.PLACE_CALL -> {
                val recipient = action.parameters["recipient"] ?: action.targetLabel.orEmpty()
                if (!confirmed) {
                    return AgentExecutionOutcome(
                        ok = true,
                        message = "Awaiting explicit confirmation before opening call interface.",
                        requiresConfirmation = true,
                        code = "CONFIRMATION_REQUIRED"
                    )
                }
                val ctx = memoryManager.taskContext.value
                val phone = if (recipient.isBlank() || ctx.lastContactName.equals(recipient, ignoreCase = true)) {
                    ctx.lastContactPhone.orEmpty()
                } else {
                    ""
                }
                whatsAppAgent.openCallInterface(recipient, phone)
            }

            AgentActionType.SEARCH -> {
                val mode = action.parameters["mode"].orEmpty()
                val query = action.parameters["query"] ?: action.targetLabel.orEmpty()
                memoryManager.updateContext { it.copy(lastSearchQuery = query) }
                if (mode == "instagram_profile") {
                    memoryManager.updateContext {
                        it.copy(lastInstagramHandle = query.removePrefix("@"), lastAppPackage = "com.instagram.android", lastAppLabel = "Instagram")
                    }
                    instagramAgent.openProfileOrSearch(query)
                } else {
                    val target = action.targetApp ?: "Chrome"
                    when (target.lowercase()) {
                        "chrome", "google", "web" -> chromeAgent.searchWeb(query)
                        "youtube" -> youTubeAgent.search(query)
                        else -> appAgent.searchInApp(target, query)
                    }
                }
            }

            AgentActionType.READ_VISIBLE_TEXT -> {
                val mode = action.parameters["mode"].orEmpty()
                val res = when (mode) {
                    "unread_summary" -> whatsAppAgent.readVisibleMessagesRedacted(screenContext)
                    "instagram_profile_read" -> instagramAgent.readPublicVisibleProfile(screenContext)
                    else -> {
                        if (screenContext == null) {
                            if (lastExtractedText.isNotBlank()) {
                                val lineCount = lastExtractedText.lineSequence().count { it.isNotBlank() }
                                AgentExecutionOutcome(
                                    ok = true,
                                    message = "Using $lineCount line(s) from captured on-device OCR text.",
                                    extractedText = lastExtractedText
                                )
                            } else {
                                AgentExecutionOutcome(
                                    ok = false,
                                    message = "Enable AM AI Accessibility Service or scan screen OCR to observe visible text.",
                                    missingPermission = AgentPermissionChecker.PERM_ACCESSIBILITY,
                                    code = "ACCESSIBILITY_REQUIRED"
                                )
                            }
                        } else {
                            AgentExecutionOutcome(
                                ok = true,
                                message = "Observed ${screenContext.visibleText.size} visible text lines on ${screenContext.appLabel}.",
                                extractedText = screenContext.visibleText.joinToString("\n")
                            )
                        }
                    }
                }
                if (!res.extractedText.isNullOrBlank()) {
                    lastExtractedText = res.extractedText
                }
                res
            }

            AgentActionType.SUMMARIZE_CONTENT -> {
                val textToSummarize = lastExtractedText.ifBlank {
                    screenContext?.visibleText?.joinToString("\n").orEmpty()
                }.ifBlank {
                    action.parameters["content"].orEmpty()
                }
                val langCode = action.parameters["language"].orEmpty()
                val lang = AgentLanguage.entries.firstOrNull { it.code == langCode } ?: AgentLanguage.ENGLISH
                val summary = reasoningProvider.summarize(
                    prompt = action.parameters["topic"].orEmpty(),
                    untrustedContent = textToSummarize,
                    language = lang
                ).getOrElse { "Unable to summarize right now: ${it.message}" }
                AgentExecutionOutcome(
                    ok = true,
                    message = summary,
                    extractedText = summary
                )
            }

            AgentActionType.TAP_ELEMENT -> {
                val res = phoneActionExecutor.tapElement(action.targetLabel.orEmpty())
                AgentExecutionOutcome(res.ok, res.message, code = res.code, missingPermission = res.missingPermission)
            }

            AgentActionType.LONG_PRESS -> {
                val service = AMAccessibilityService.current()
                    ?: return AgentExecutionOutcome(
                        ok = false,
                        message = AgentPermissionChecker.humanExplanation(AgentPermissionChecker.PERM_ACCESSIBILITY),
                        missingPermission = AgentPermissionChecker.PERM_ACCESSIBILITY,
                        code = "ACCESSIBILITY_REQUIRED"
                    )
                val res = service.longPressElementByText(action.targetLabel.orEmpty())
                AgentExecutionOutcome(res.ok, res.message, code = if (res.ok) null else "LONG_PRESS_FAILED")
            }

            AgentActionType.TYPE_TEXT -> {
                val rawText = action.parameters["text"].orEmpty()
                val res = phoneActionExecutor.inputText(rawText)
                val safeMsg = if (res.ok) {
                    "Entered ${com.example.agent.core.AgentDecisionEngine.formatTypedTextLog(rawText, action.targetLabel.orEmpty())}"
                } else {
                    res.message
                }
                AgentExecutionOutcome(res.ok, safeMsg, code = res.code, missingPermission = res.missingPermission)
            }

            AgentActionType.SCROLL -> {
                val res = phoneActionExecutor.scroll(action.parameters["direction"] ?: "down")
                AgentExecutionOutcome(res.ok, res.message, code = res.code, missingPermission = res.missingPermission)
            }

            AgentActionType.SWIPE -> {
                val res = phoneActionExecutor.swipe(action.parameters["direction"] ?: "up")
                AgentExecutionOutcome(res.ok, res.message, code = res.code, missingPermission = res.missingPermission)
            }

            AgentActionType.NAVIGATE_BACK -> {
                val res = phoneActionExecutor.goBack()
                AgentExecutionOutcome(res.ok, res.message, code = res.code, missingPermission = res.missingPermission)
            }

            AgentActionType.NAVIGATE_HOME -> {
                val res = phoneActionExecutor.goHome()
                AgentExecutionOutcome(res.ok, res.message, code = res.code, missingPermission = res.missingPermission)
            }

            AgentActionType.OPEN_NOTIFICATIONS -> {
                val res = phoneActionExecutor.openNotificationPanel()
                AgentExecutionOutcome(res.ok, res.message, code = res.code, missingPermission = res.missingPermission)
            }

            AgentActionType.COPY_TEXT -> {
                val service = AMAccessibilityService.current()
                    ?: return AgentExecutionOutcome(
                        ok = false,
                        message = AgentPermissionChecker.humanExplanation(AgentPermissionChecker.PERM_ACCESSIBILITY),
                        missingPermission = AgentPermissionChecker.PERM_ACCESSIBILITY,
                        code = "ACCESSIBILITY_REQUIRED"
                    )
                val res = service.copyFocusedText()
                AgentExecutionOutcome(res.ok, res.message)
            }

            AgentActionType.PASTE_TEXT -> {
                val service = AMAccessibilityService.current()
                    ?: return AgentExecutionOutcome(
                        ok = false,
                        message = AgentPermissionChecker.humanExplanation(AgentPermissionChecker.PERM_ACCESSIBILITY),
                        missingPermission = AgentPermissionChecker.PERM_ACCESSIBILITY,
                        code = "ACCESSIBILITY_REQUIRED"
                    )
                val res = service.pasteIntoFocused()
                AgentExecutionOutcome(res.ok, res.message)
            }

            AgentActionType.OPEN_FILE_PICKER -> {
                onRequestFilePicker()
                val existing = memoryManager.taskContext.value.lastFileName
                AgentExecutionOutcome(
                    ok = true,
                    message = if (existing != null) {
                        "Using SAF document picker (last selected: $existing)."
                    } else {
                        "Opened Android document picker (zero broad storage permissions)."
                    }
                )
            }

            AgentActionType.SHARE_FILE -> {
                val uri = memoryManager.taskContext.value.lastFileUri
                    ?: return AgentExecutionOutcome(
                        ok = false,
                        message = "Please pick a document first using the Document Picker button before sharing.",
                        code = "FILE_NOT_SELECTED"
                    )
                if (!confirmed) {
                    return AgentExecutionOutcome(
                        ok = true,
                        message = "Awaiting explicit confirmation before sharing document.",
                        requiresConfirmation = true,
                        code = "CONFIRMATION_REQUIRED"
                    )
                }
                val resolvedMime = action.parameters["mimeType"]
                    ?.takeIf { it.isNotBlank() }
                    ?: memoryManager.taskContext.value.lastFileMimeType
                    ?: context.contentResolver.getType(android.net.Uri.parse(uri))
                    ?: "application/octet-stream"
                fileAgent.shareDocument(uri, resolvedMime, action.targetPackage)
            }

            AgentActionType.WAIT_FOR_SCREEN -> {
                AgentExecutionOutcome(true, "Observed screen state.")
            }

            AgentActionType.CONFIRM -> {
                AgentExecutionOutcome(true, "Confirmed.")
            }

            AgentActionType.HARD_BLOCKED -> AgentExecutionOutcome(false, action.description, code = "HARD_BLOCKED")
        }
    }

    fun setExtractedDocumentText(text: String) {
        lastExtractedText = text
    }
}
