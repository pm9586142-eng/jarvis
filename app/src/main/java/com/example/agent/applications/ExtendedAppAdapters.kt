package com.example.agent.applications

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.example.agent.core.AgentErrorKind
import com.example.agent.core.AgentExecutionOutcome
import com.example.agent.core.PromptInjectionFence
import java.net.URLEncoder

/**
 * Intent-first Chrome adapter validating http/https schemes safely.
 */
class ChromeAgent(private val context: Context) {
    private val pkg = "com.android.chrome"

    fun openUrl(rawUrl: String): AgentExecutionOutcome {
        val candidate = rawUrl.trim()
        val normalized = when {
            candidate.startsWith("https://", true) || candidate.startsWith("http://", true) -> candidate
            candidate.contains('.') && !candidate.contains(' ') -> "https://$candidate"
            else -> return searchWeb(candidate)
        }
        return try {
            val uri = Uri.parse(normalized)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https" && scheme != "http") {
                return AgentExecutionOutcome(
                    ok = false,
                    message = "Blocked unsupported URL scheme for safety.",
                    code = "UNSAFE_URL",
                    errorKind = AgentErrorKind.TOOL_FAILURE
                )
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching {
                    context.packageManager.getPackageInfo(pkg, 0)
                    setPackage(pkg)
                }
            }
            context.startActivity(intent)
            AgentExecutionOutcome(
                ok = true,
                message = "Opened ${uri.host ?: normalized} in browser.",
                targetAppOpened = pkg
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Unable to open URL: ${e.message}",
                code = "CHROME_OPEN_FAILED",
                errorKind = AgentErrorKind.TOOL_FAILURE
            )
        }
    }

    fun searchWeb(query: String): AgentExecutionOutcome {
        val clean = query.trim()
        if (clean.isBlank()) {
            return AgentExecutionOutcome(false, "Search query cannot be empty.", code = "EMPTY_QUERY")
        }
        val encoded = URLEncoder.encode(clean, "UTF-8")
        return openUrl("https://www.google.com/search?q=$encoded")
    }
}

/**
 * Intent-first Gmail adapter: opens inbox or prepares draft composer for explicit user send.
 */
class GmailAgent(private val context: Context, private val appAgent: ApplicationAgent) {
    private val pkg = "com.google.android.gm"

    fun openInbox(): AgentExecutionOutcome = appAgent.launchApp("Gmail")

    fun composeDraft(to: String, subject: String, body: String): AgentExecutionOutcome {
        val cleanTo = to.trim()
        val cleanSubject = PromptInjectionFence.redactSensitiveSecrets(subject.trim())
        val cleanBody = PromptInjectionFence.redactSensitiveSecrets(body.trim())
        return try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:${Uri.encode(cleanTo)}")
                if (cleanSubject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, cleanSubject)
                if (cleanBody.isNotBlank()) putExtra(Intent.EXTRA_TEXT, cleanBody)
                if (appAgent.isInstalled(pkg)) setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AgentExecutionOutcome(
                ok = true,
                message = "Opened email composer draft${if (cleanTo.isNotBlank()) " to $cleanTo" else ""}. Please review and tap Send inside your email app.",
                code = "UNCERTAIN_RESULT",
                errorKind = AgentErrorKind.UNCERTAIN_RESULT,
                targetAppOpened = pkg,
                verifiedByObservation = false
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Could not open email composer: ${e.message}",
                code = "GMAIL_COMPOSE_FAILED",
                errorKind = AgentErrorKind.TOOL_FAILURE
            )
        }
    }
}

/**
 * Intent-first YouTube adapter delegating to official search intent or HTTPS fallback.
 */
class YouTubeAgent(private val appAgent: ApplicationAgent) {
    fun search(query: String): AgentExecutionOutcome = appAgent.searchInApp("YouTube", query)
    fun open(): AgentExecutionOutcome = appAgent.launchApp("YouTube")
}

/**
 * Intent-first Device utility adapter for SMS drafts, Dialer handoff, and Android System Settings panels.
 */
class DeviceUtilityAgent(private val context: Context) {

    fun openSmsDraft(recipientOrPhone: String, body: String): AgentExecutionOutcome {
        val cleanBody = PromptInjectionFence.redactSensitiveSecrets(body.trim())
        return try {
            val uri = Uri.parse("smsto:${Uri.encode(recipientOrPhone.trim())}")
            val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                if (cleanBody.isNotBlank()) putExtra("sms_body", cleanBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AgentExecutionOutcome(
                ok = true,
                message = "Opened SMS draft for $recipientOrPhone. Tap Send in Messages to finish.",
                code = "UNCERTAIN_RESULT",
                errorKind = AgentErrorKind.UNCERTAIN_RESULT,
                verifiedByObservation = false
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Unable to open SMS app: ${e.message}",
                code = "SMS_DRAFT_FAILED",
                errorKind = AgentErrorKind.TOOL_FAILURE
            )
        }
    }

    fun openSettingsPanel(topic: String): AgentExecutionOutcome {
        val lower = topic.trim().lowercase()
        val action = when {
            lower.contains("wifi") || lower.contains("wi-fi") -> Settings.ACTION_WIFI_SETTINGS
            lower.contains("bluetooth") -> Settings.ACTION_BLUETOOTH_SETTINGS
            lower.contains("display") || lower.contains("bright") -> Settings.ACTION_DISPLAY_SETTINGS
            lower.contains("battery") -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            lower.contains("accessibility") -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            lower.contains("app") -> Settings.ACTION_APPLICATION_SETTINGS
            lower.contains("sound") || lower.contains("volume") -> Settings.ACTION_SOUND_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            AgentExecutionOutcome(
                ok = true,
                message = "Opened Android ${topic.ifBlank { "System" }} settings.",
                targetAppOpened = "com.android.settings"
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Unable to open Settings screen: ${e.message}",
                code = "SETTINGS_FAILED",
                errorKind = AgentErrorKind.TOOL_FAILURE
            )
        }
    }
}
