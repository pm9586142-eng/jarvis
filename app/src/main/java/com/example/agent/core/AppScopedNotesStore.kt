package com.example.agent.core

import android.content.Context
import org.json.JSONObject

/**
 * Per-app scoped instruction notes (inspired by Freefall v0.5.0 app-notes.json).
 * Notes are sent only when their packageName is active, redacted for secrets,
 * and can never disable safety checks or confirmation gates.
 */
class AppScopedNotesStore(context: Context? = null) {
    private val prefs = context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val memoryNotes = linkedMapOf<String, String>()

    init {
        loadFromPrefs()
    }

    private fun loadFromPrefs() {
        val raw = prefs?.getString(KEY_NOTES_JSON, null) ?: return
        runCatching {
            val json = JSONObject(raw)
            val keys = json.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val note = json.optString(pkg).trim()
                if (pkg.isNotBlank() && note.isNotBlank()) {
                    memoryNotes[pkg] = note.take(MAX_NOTE_LENGTH)
                }
            }
        }
    }

    private fun persist() {
        val p = prefs ?: return
        val json = JSONObject()
        memoryNotes.forEach { (k, v) -> json.put(k, v) }
        p.edit().putString(KEY_NOTES_JSON, json.toString()).apply()
    }

    @Synchronized
    fun setNote(packageName: String, note: String) {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return
        val sanitized = PromptInjectionFence.sanitizeUntrustedText(note).take(MAX_NOTE_LENGTH)
        if (sanitized.isBlank()) {
            memoryNotes.remove(pkg)
        } else {
            memoryNotes[pkg] = sanitized
        }
        persist()
    }

    @Synchronized
    fun getNote(packageName: String): String? {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return null
        return memoryNotes[pkg]
    }

    @Synchronized
    fun listAll(): Map<String, String> = memoryNotes.toMap()

    @Synchronized
    fun clearNote(packageName: String) {
        val pkg = packageName.trim().lowercase()
        memoryNotes.remove(pkg)
        persist()
    }

    companion object {
        private const val PREFS_NAME = "am_ai_app_scoped_notes"
        private const val KEY_NOTES_JSON = "notes_json"
        private const val MAX_NOTE_LENGTH = 400
    }
}
