package com.example.agent.applications

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.example.agent.core.AgentExecutionOutcome
import com.example.agent.core.PromptInjectionFence

data class SelectedDocumentInfo(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val previewText: String = ""
)

/**
 * Google Play-compliant FileAgent using Storage Access Framework (SAF) and
 * explicit share intents — never requests broad storage permissions.
 */
class FileAgent(private val context: Context) {

    fun inspectDocumentUri(uri: Uri): SelectedDocumentInfo {
        var name = "document"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty().ifBlank { "document" }
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { "application/octet-stream" }
        val preview = if (mime.startsWith("text/") || name.endsWith(".txt", true) || name.endsWith(".md", true) || name.endsWith(".csv", true)) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val raw = reader.readText().take(4000)
                    PromptInjectionFence.sanitizeUntrustedText(raw)
                }.orEmpty()
            }.getOrDefault("")
        } else {
            ""
        }
        return SelectedDocumentInfo(
            uri = uri.toString(),
            displayName = name,
            mimeType = mime,
            sizeBytes = size,
            previewText = preview
        )
    }

    fun shareDocument(uriString: String, mimeType: String, targetPackage: String? = null): AgentExecutionOutcome {
        return try {
            val uri = Uri.parse(uriString)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "application/pdf" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (!targetPackage.isNullOrBlank()) {
                    setPackage(targetPackage)
                }
            }
            val chooser = if (targetPackage.isNullOrBlank()) {
                Intent.createChooser(intent, "Share Document via AM AI")
            } else {
                intent
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            AgentExecutionOutcome(
                ok = true,
                message = "Opened secure Android share sheet for the selected document.",
                targetAppOpened = targetPackage
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Unable to share document: ${e.message}",
                code = "SHARE_FAILED"
            )
        }
    }
}
