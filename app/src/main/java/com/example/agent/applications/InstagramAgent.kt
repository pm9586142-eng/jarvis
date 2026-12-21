package com.example.agent.applications

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.agent.core.AgentExecutionOutcome
import com.example.agent.core.AgentPermissionChecker
import com.example.agent.core.PromptInjectionFence
import com.example.agent.observation.ScreenContext

/**
 * Instagram integration respecting private account restrictions, anti-spam rules,
 * and honest platform automation boundaries.
 */
class InstagramAgent(
    private val context: Context,
    private val appAgent: ApplicationAgent
) {
    private val instagramPackage = "com.instagram.android"

    fun isInstalled(): Boolean = appAgent.isInstalled(instagramPackage)

    fun openProfileOrSearch(handleOrQuery: String): AgentExecutionOutcome {
        val clean = handleOrQuery.trim().removePrefix("@")
        if (clean.isBlank()) {
            return appAgent.launchApp("Instagram")
        }
        if (!isInstalled()) {
            return AgentExecutionOutcome(
                ok = false,
                message = "Instagram is not installed on this device.",
                code = "INSTAGRAM_NOT_INSTALLED"
            )
        }

        // Direct handle URL when query has no spaces; otherwise open Instagram search screen honestly
        return try {
            if (!clean.contains(' ') && Regex("^[a-zA-Z0-9._]{2,30}$").matches(clean)) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/$clean/")).apply {
                    setPackage(instagramPackage)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                AgentExecutionOutcome(
                    ok = true,
                    message = "Opened Instagram profile view for @$clean. If multiple accounts share this name, please verify before messaging.",
                    targetAppOpened = instagramPackage
                )
            } else {
                val launch = appAgent.launchApp("Instagram")
                if (!launch.ok) return launch
                AgentExecutionOutcome(
                    ok = true,
                    message = "Opened Instagram. Searching by full name \"$clean\" requires verifying the matching account in Instagram Search.",
                    targetAppOpened = instagramPackage
                )
            }
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Unable to open Instagram profile: ${e.message}",
                code = "INSTAGRAM_OPEN_FAILED"
            )
        }
    }

    fun readPublicVisibleProfile(screenContext: ScreenContext?): AgentExecutionOutcome {
        if (screenContext == null) {
            return AgentExecutionOutcome(
                ok = false,
                message = "Open the target Instagram profile and enable AM AI Accessibility Service to read publicly visible info.",
                missingPermission = AgentPermissionChecker.PERM_ACCESSIBILITY,
                code = "SCREEN_UNAVAILABLE"
            )
        }
        val lines = screenContext.visibleText
            .map { PromptInjectionFence.sanitizeUntrustedText(it) }
            .filter { it.isNotBlank() }

        val isPrivate = lines.any { it.contains("This account is private", ignoreCase = true) }
        val header = if (isPrivate) {
            "Note: This account is marked Private — only public header info is readable.\n"
        } else {
            ""
        }
        return AgentExecutionOutcome(
            ok = true,
            message = "Read ${lines.size} visible Instagram lines.",
            extractedText = header + lines.joinToString("\n")
        )
    }

    fun prepareConfirmedDm(recipientHandle: String, messageBody: String): AgentExecutionOutcome {
        if (!isInstalled()) {
            return AgentExecutionOutcome(
                ok = false,
                message = "Instagram is not installed on this device.",
                code = "INSTAGRAM_NOT_INSTALLED"
            )
        }
        val cleanHandle = recipientHandle.trim().removePrefix("@")
        val cleanBody = messageBody.trim()
        if (cleanHandle.isBlank() || cleanBody.isBlank()) {
            return AgentExecutionOutcome(
                ok = false,
                message = "Both recipient handle and message body are required to prepare an Instagram DM.",
                code = "DM_FIELDS_MISSING"
            )
        }
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(instagramPackage)
                putExtra(Intent.EXTRA_TEXT, cleanBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AgentExecutionOutcome(
                ok = true,
                message = "Prepared DM text in Instagram for @$cleanHandle. Select the verified recipient and tap Send inside Instagram to complete.",
                targetAppOpened = instagramPackage,
                verifiedByObservation = false
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Instagram blocked direct DM share handoff: ${e.message}",
                code = "INSTAGRAM_DM_FAILED"
            )
        }
    }
}
