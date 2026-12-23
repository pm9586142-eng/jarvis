package com.example.agent.applications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.agent.core.AgentDisambiguationCandidate
import com.example.agent.core.AgentExecutionOutcome
import com.example.agent.core.AgentPermissionChecker
import com.example.agent.core.PromptInjectionFence
import com.example.agent.observation.ScreenContext
import com.example.phone.AMAccessibilityService
import java.net.URLEncoder

/**
 * Dedicated WhatsApp integration preferring official Android intents & ContactsContract
 * disambiguation, falling back to authorized Accessibility interactions with strict
 * OTP redaction and honest outcome reporting.
 */
class WhatsAppAgent(
    private val context: Context,
    private val appAgent: ApplicationAgent
) {
    private val pkgCandidates = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun resolveInstalledPackage(): String? = pkgCandidates.firstOrNull { appAgent.isInstalled(it) }

    fun searchContacts(query: String): AgentExecutionOutcome {
        val clean = query.trim()
        if (clean.isBlank()) {
            return AgentExecutionOutcome(false, "Please provide a contact name or phone number.", code = "EMPTY_CONTACT")
        }
        if (clean.matches(Regex("^[+0-9\\s()-]{6,}$"))) {
            val digits = clean.replace(Regex("[^0-9+]"), "")
            return AgentExecutionOutcome(
                ok = true,
                message = "Resolved phone number $digits.",
                candidates = listOf(
                    AgentDisambiguationCandidate(
                        id = "num_$digits",
                        title = clean,
                        subtitle = digits,
                        value = digits,
                        appPackage = resolveInstalledPackage(),
                        metadata = mapOf("phone" to digits)
                    )
                )
            )
        }

        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasContactsPerm) {
            return AgentExecutionOutcome(
                ok = false,
                message = "Contacts permission is required to search and verify recipients safely.",
                missingPermission = AgentPermissionChecker.PERM_CONTACTS,
                code = "CONTACTS_PERMISSION_REQUIRED"
            )
        }

        val matches = mutableListOf<AgentDisambiguationCandidate>()
        try {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%$clean%")
            context.contentResolver.query(uri, projection, selection, args, null)?.use { cursor ->
                val seen = mutableSetOf<String>()
                while (cursor.moveToNext() && matches.size < 8) {
                    val name = cursor.getString(0)?.trim().orEmpty()
                    val phone = cursor.getString(1)?.replace(Regex("[\\s()-]"), "").orEmpty()
                    val dedupeKey = "$name|$phone".lowercase()
                    if (name.isNotBlank() && phone.isNotBlank() && seen.add(dedupeKey)) {
                        matches.add(
                            AgentDisambiguationCandidate(
                                id = "wa_c_${matches.size}_$phone",
                                title = name,
                                subtitle = phone,
                                value = phone,
                                appPackage = resolveInstalledPackage(),
                                metadata = mapOf("name" to name, "phone" to phone)
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            return AgentExecutionOutcome(false, "Failed to query contacts: ${e.message}", code = "CONTACTS_QUERY_FAILED")
        }

        return when {
            matches.isEmpty() -> AgentExecutionOutcome(
                ok = false,
                message = "No matching contact named \"$clean\" was found in device contacts.",
                code = "CONTACT_NOT_FOUND"
            )
            matches.size == 1 -> AgentExecutionOutcome(
                ok = true,
                message = "Matched contact ${matches.first().title} (${matches.first().subtitle}).",
                candidates = matches
            )
            else -> AgentExecutionOutcome(
                ok = true,
                message = "Found ${matches.size} contacts matching \"$clean\". Please pick the exact recipient.",
                candidates = matches
            )
        }
    }

    fun sendConfirmedMessage(recipientName: String, phoneOrEmpty: String, messageBody: String): AgentExecutionOutcome {
        val pkg = resolveInstalledPackage()
            ?: return AgentExecutionOutcome(
                ok = false,
                message = "WhatsApp is not installed on this device.",
                code = "WHATSAPP_NOT_INSTALLED"
            )

        val cleanBody = messageBody.trim()
        if (cleanBody.isBlank()) {
            return AgentExecutionOutcome(false, "Message content cannot be empty.", code = "EMPTY_MESSAGE")
        }

        val normalizedPhone = phoneOrEmpty.replace(Regex("[^0-9]"), "")
        return try {
            val intent = if (normalizedPhone.length >= 8) {
                val encoded = URLEncoder.encode(cleanBody, "UTF-8")
                Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$normalizedPhone&text=$encoded")).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(pkg)
                    putExtra(Intent.EXTRA_TEXT, cleanBody)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)

            // Fix race bug: never click "Send" before WhatsApp is actually the active foreground window.
            val service = AMAccessibilityService.current()
            val activePkg = AMAccessibilityService.activePackage.value
            val isTargetForeground = activePkg.equals(pkg, ignoreCase = true)
            val tappedSend = if (service != null && normalizedPhone.length >= 8 && isTargetForeground) {
                val res = service.clickElementByTextOrLabel("Send")
                res.ok
            } else {
                false
            }

            if (tappedSend) {
                AgentExecutionOutcome(
                    ok = true,
                    message = "Sent confirmed WhatsApp message to $recipientName via Accessibility Send action.",
                    targetAppOpened = pkg,
                    verifiedByObservation = true
                )
            } else {
                AgentExecutionOutcome(
                    ok = true,
                    message = "Opened WhatsApp message composer for $recipientName. Please tap Send in WhatsApp to finish (final send cannot be verified before WhatsApp finishes rendering).",
                    code = "UNCERTAIN_RESULT",
                    errorKind = com.example.agent.core.AgentErrorKind.UNCERTAIN_RESULT,
                    targetAppOpened = pkg,
                    verifiedByObservation = false
                )
            }
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Could not open WhatsApp message composer: ${e.message}",
                code = "WHATSAPP_SEND_FAILED",
                errorKind = com.example.agent.core.AgentErrorKind.TOOL_FAILURE
            )
        }
    }

    fun openCallInterface(recipientName: String, phone: String): AgentExecutionOutcome {
        val pkg = resolveInstalledPackage()
            ?: return AgentExecutionOutcome(
                ok = false,
                message = "WhatsApp is not installed on this device.",
                code = "WHATSAPP_NOT_INSTALLED"
            )
        val digits = phone.replace(Regex("[^0-9]"), "")
        if (digits.length < 8) {
            return AgentExecutionOutcome(
                ok = false,
                message = "A verified phone number is required to open WhatsApp chat for calling $recipientName.",
                code = "PHONE_MISSING"
            )
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$digits")).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AgentExecutionOutcome(
                ok = true,
                message = "Opened WhatsApp chat for $recipientName. Tap the Voice or Video Call icon to place the call (WhatsApp restricts silent third-party call triggering).",
                targetAppOpened = pkg,
                verifiedByObservation = false
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(false, "Unable to open WhatsApp calling chat: ${e.message}", code = "WHATSAPP_CALL_FAILED")
        }
    }

    fun readVisibleMessagesRedacted(screenContext: ScreenContext?): AgentExecutionOutcome {
        if (screenContext == null) {
            return AgentExecutionOutcome(
                ok = false,
                message = "Cannot read WhatsApp screen content right now. Enable AM AI Accessibility Service and open WhatsApp to summarize visible messages.",
                missingPermission = AgentPermissionChecker.PERM_ACCESSIBILITY,
                code = "SCREEN_UNAVAILABLE"
            )
        }
        val lines = screenContext.visibleText
            .filter { it.length >= 3 && !PromptInjectionFence.containsOtpOrVerificationCode(it) }
            .map { PromptInjectionFence.sanitizeUntrustedText(it) }
            .filter { it.isNotBlank() }

        return if (lines.isEmpty()) {
            AgentExecutionOutcome(
                ok = true,
                message = "No readable non-OTP message lines are visible on the current screen.",
                extractedText = ""
            )
        } else {
            AgentExecutionOutcome(
                ok = true,
                message = "Extracted ${lines.size} visible text lines (OTPs and passwords redacted).",
                extractedText = lines.joinToString("\n")
            )
        }
    }
}
