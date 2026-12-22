package com.example.agent.observation

enum class OcrEntityType {
    URL,
    EMAIL,
    PHONE,
    DATE_TIME
}

data class OcrEntity(
    val type: OcrEntityType,
    val value: String,
    val displayLabel: String
)

/**
 * Pure Kotlin extractor for actionable entities (URLs, emails, phone numbers, dates/times)
 * inside on-device OCR text captured by the AM AI Autonomous Agent.
 */
object OcrActionParser {

    private val urlRegex = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"'\]\)]+""")
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")
    private val phoneRegex = Regex("""(?<!\w)(?:\+?\d[\d\s\-()]{6,}\d)(?!\w)""")
    private val dateNumericRegex = Regex("""\b\d{1,2}[/\-]\d{1,2}(?:[/\-]\d{2,4})?\b""")
    private val dateMonthRegex = Regex(
        """(?i)\b(?:\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*(?:\s+\d{2,4})?|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(?:,?\s+\d{2,4})?)\b"""
    )
    private val timeRegex = Regex("""(?i)\b(?:[01]?\d|2[0-3]):[0-5]\d(?:\s?[AP]M)?\b|\b(?:1[0-2]|0?[1-9])\s?[AP]M\b""")

    fun extractEntities(text: String, maxPerType: Int = 4): List<OcrEntity> {
        if (text.isBlank()) return emptyList()
        val results = mutableListOf<OcrEntity>()
        val seenKeys = mutableSetOf<String>()

        fun addIfNew(type: OcrEntityType, raw: String, display: String = raw) {
            val key = "${type.name}:${raw.lowercase()}"
            if (seenKeys.add(key)) {
                results.add(OcrEntity(type = type, value = raw, displayLabel = display))
            }
        }

        // URLs
        var urlCount = 0
        for (match in urlRegex.findAll(text)) {
            if (urlCount >= maxPerType) break
            val cleaned = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']')
            if (cleaned.length < 7) continue
            val normalized = if (cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)) {
                cleaned
            } else {
                "https://$cleaned"
            }
            val display = cleaned
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .take(28)
            addIfNew(OcrEntityType.URL, normalized, display)
            urlCount++
        }

        // Emails
        var emailCount = 0
        for (match in emailRegex.findAll(text)) {
            if (emailCount >= maxPerType) break
            val email = match.value.trim()
            addIfNew(OcrEntityType.EMAIL, email, email.take(28))
            emailCount++
        }

        // Phone numbers (8..15 digits, exclude obvious date strings)
        var phoneCount = 0
        for (match in phoneRegex.findAll(text)) {
            if (phoneCount >= maxPerType) break
            val raw = match.value.trim()
            val digits = raw.filter { it.isDigit() }
            if (digits.length !in 8..15) continue
            if (raw.count { it == '-' } == 2 && digits.length == 8 && raw.matches(Regex("""\d{2,4}-\d{2}-\d{2,4}"""))) {
                continue
            }
            val telValue = if (raw.startsWith("+")) "+$digits" else digits
            addIfNew(OcrEntityType.PHONE, telValue, raw.take(22))
            phoneCount++
        }

        // Dates & times
        var dtCount = 0
        val dateTimeCandidates = buildList {
            dateMonthRegex.findAll(text).forEach { add(it.value.trim()) }
            dateNumericRegex.findAll(text).forEach { add(it.value.trim()) }
            timeRegex.findAll(text).forEach { add(it.value.trim()) }
        }
        for (candidate in dateTimeCandidates) {
            if (dtCount >= maxPerType) break
            addIfNew(OcrEntityType.DATE_TIME, candidate, candidate.take(22))
            dtCount++
        }

        return results
    }
}
