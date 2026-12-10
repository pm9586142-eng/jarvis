package com.example.voice

import com.example.agents.JarvisLanguage

enum class DashboardReplyDecision {
    YES,
    NO
}

enum class JarvisDeviceIntent {
    WAKE_ACTIVATED,
    STOP_LISTENING,
    OPEN_DASHBOARD,
    CONNECT_PHONE,
    DISCONNECT_PHONE,
    CONNECT_PHONE_BLUETOOTH,
    SCAN_WIFI_SERVERS,
    PHONE_WIFI_CONTROL,
    PHONE_BLUETOOTH_CONTROL,
    PHONE_BLUETOOTH_SCAN,
    SHOW_PHONE_SCREEN,
    STOP_PHONE_SCREEN,
    GO_BACK,
    GO_HOME,
    OPEN_RECENTS,
    OPEN_CAMERA,
    OPEN_PHONE_APP,
    CONTROL_MEDIA,
    PHONE_TAP_ELEMENT,
    PHONE_SCROLL,
    PHONE_TYPE_TEXT,
    PHONE_SWIPE,
    PHONE_VOLUME_CONTROL,
    PHONE_FLASHLIGHT,
    PHONE_BATTERY_STATUS,
    PHONE_SETTINGS_CONTROL,
    PHONE_CALL,
    PHONE_SMS,
    PHONE_OPEN_NOTIFICATIONS,
    PHONE_OPEN_QUICK_SETTINGS,
    PHONE_FIND_RING,
    PHONE_STOP_RING,
    PHONE_SET_CLIPBOARD,
    PHONE_GET_CLIPBOARD,
    PHONE_TAP_AT,
    PHONE_SWIPE_GESTURE
}

data class WakeWordDetection(
    val detected: Boolean,
    val wakeWord: String?,
    val strippedCommand: String
)

data class AppLaunchEntity(
    val appKey: String,
    val displayName: String,
    val androidPackages: List<String> = emptyList(),
    val intentAction: String? = null
)

data class JarvisDeviceCommand(
    val intent: JarvisDeviceIntent,
    val rawText: String,
    val normalizedText: String,
    val entity: AppLaunchEntity? = null,
    val mediaAction: String? = null,
    val actionTarget: String? = null,
    val messageBody: String? = null,
    val displayName: String,
    val explicitPhoneTarget: Boolean = false,
    val requiresAccessibility: Boolean = false,
    val requiresMediaProjection: Boolean = false,
    val requiresConfirmation: Boolean = false,
    val confirmationPrompt: String? = null,
    val spokenReply: String
)

object JarvisDeviceCommandRegistry {

    val WAKE_WORDS = listOf(
        "hey am ai",
        "hey am",
        "ok am ai",
        "hello am ai",
        "sunno am ai",
        "suno am ai",
        "am ai",
        "hey jarvis",
        "jarvis"
    )

    private val DEVANAGARI_REGEX = Regex("[\\u0900-\\u097F]")

    private val HINGLISH_REPLACEMENTS = listOf(
        Regex("को\\s+खोलो") to " open",
        Regex("खोलो") to " open",
        Regex("खोल\\s+दो") to " open",
        Regex("चलाओ") to " play",
        Regex("दिखाओ") to " show",
        Regex("बंद\\s+करो") to " stop",
        Regex("वापस\\s+जाओ") to " go back",
        Regex("पीछे\\s+जाओ") to " go back",
        Regex("होम\\s+स्क्रीन") to " home screen",
        Regex("डैशबोर्ड") to " dashboard",
        Regex("कैमरा") to " camera",
        Regex("फ़ोन") to " phone",
        Regex("फोन") to " phone",
        Regex("स्क्रीन") to " screen",
        Regex("सेटिंग्स") to " settings",
        Regex("हाँजी|हांजी|हाँ|हां") to " yes",
        Regex("नहीं|नही|अभी\\s+नहीं|मत\\s+खोलो") to " no"
    )

    private data class CatalogEntry(
        val entity: AppLaunchEntity,
        val aliases: List<String>
    )

    private val APP_CATALOG = listOf(
        CatalogEntry(
            AppLaunchEntity("youtube", "YouTube", listOf("com.google.android.youtube", "app.revanced.android.youtube")),
            listOf("youtube", "you tube", "yt", "यूट्यूब")
        ),
        CatalogEntry(
            AppLaunchEntity("whatsapp", "WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b")),
            listOf("whatsapp", "whats app", "watsapp", "व्हाट्सएप", "व्हाट्सऐप")
        ),
        CatalogEntry(
            AppLaunchEntity("instagram", "Instagram", listOf("com.instagram.android")),
            listOf("instagram", "insta", "ig", "इंस्टाग्राम")
        ),
        CatalogEntry(
            AppLaunchEntity(
                "jio_settings",
                "Jio Settings",
                listOf("com.jio.myjio", "com.android.settings"),
                intentAction = "android.settings.NETWORK_OPERATOR_SETTINGS"
            ),
            listOf("jio settings", "jio setting", "myjio settings", "my jio settings", "jio network", "jio sim settings", "myjio", "my jio", "jio", "जियो सेटिंग्स", "जियो")
        ),
        CatalogEntry(
            AppLaunchEntity("camera", "Camera", emptyList(), intentAction = "android.media.action.STILL_IMAGE_CAMERA"),
            listOf("camera", "the camera", "cam", "selfie camera", "कैमरा")
        ),
        CatalogEntry(
            AppLaunchEntity("settings", "Android Settings", listOf("com.android.settings"), intentAction = "android.settings.SETTINGS"),
            listOf("phone settings", "device settings", "android settings", "system settings", "settings", "setting")
        ),
        CatalogEntry(
            AppLaunchEntity("wifi_settings", "Wi-Fi Settings", listOf("com.android.settings"), intentAction = "android.settings.WIFI_SETTINGS"),
            listOf("wifi settings", "wi-fi settings", "wifi", "wi-fi")
        ),
        CatalogEntry(
            AppLaunchEntity("bluetooth_settings", "Bluetooth Settings", listOf("com.android.settings"), intentAction = "android.settings.BLUETOOTH_SETTINGS"),
            listOf("bluetooth settings", "bluetooth")
        ),
        CatalogEntry(
            AppLaunchEntity("chrome", "Chrome", listOf("com.android.chrome")),
            listOf("chrome", "google chrome", "browser")
        ),
        CatalogEntry(
            AppLaunchEntity("spotify", "Spotify", listOf("com.spotify.music")),
            listOf("spotify", "स्पॉटिफाई")
        ),
        CatalogEntry(
            AppLaunchEntity("maps", "Google Maps", listOf("com.google.android.apps.maps")),
            listOf("google maps", "maps", "navigation")
        ),
        CatalogEntry(
            AppLaunchEntity("gmail", "Gmail", listOf("com.google.android.gm")),
            listOf("gmail", "email", "mail")
        ),
        CatalogEntry(
            AppLaunchEntity("phone", "Phone Dialer", listOf("com.google.android.dialer", "com.android.dialer"), intentAction = "android.intent.action.DIAL"),
            listOf("phone", "dialer", "phone dialer", "call app")
        ),
        CatalogEntry(
            AppLaunchEntity("messages", "Messages", listOf("com.google.android.apps.messaging", "com.android.messaging")),
            listOf("messages", "sms", "text messages")
        ),
        CatalogEntry(
            AppLaunchEntity("gallery", "Photos & Gallery", listOf("com.google.android.apps.photos", "com.sec.android.gallery3d")),
            listOf("gallery", "photos", "google photos")
        ),
        CatalogEntry(
            AppLaunchEntity("flipkart", "Flipkart", listOf("com.flipkart.android")),
            listOf("flipkart", "flip kart", "फ्लिपकार्ट")
        ),
        CatalogEntry(
            AppLaunchEntity("calculator", "Calculator", listOf("com.google.android.calculator", "com.android.calculator2")),
            listOf("calculator", "calc", "कैलकुलेटर")
        )
    )

    fun normalizeHinglishCommand(rawText: String): String {
        var text = rawText.trim()
        if (text.isBlank()) return ""
        for ((pattern, replacement) in HINGLISH_REPLACEMENTS) {
            text = text.replace(pattern, replacement)
        }
        return text
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s'.-]"), " ")
            .replace(Regex("(?:^|\\s)[.-]+|[.-]+(?=\\s|$)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun detectWakeWord(rawText: String): WakeWordDetection {
        val norm = normalizeHinglishCommand(rawText)
        if (norm.isBlank()) return WakeWordDetection(false, null, "")
        for (wake in WAKE_WORDS) {
            if (norm == wake) {
                return WakeWordDetection(true, wake, "")
            }
            if (norm.startsWith("$wake ")) {
                return WakeWordDetection(true, wake, norm.removePrefix(wake).trim())
            }
        }
        return WakeWordDetection(false, null, norm)
    }

    fun parseDashboardPermissionReply(rawText: String): DashboardReplyDecision? {
        val wake = detectWakeWord(rawText)
        val norm = wake.strippedCommand.ifBlank { normalizeHinglishCommand(rawText) }
        if (norm.isBlank()) return null

        val noExact = Regex("^(no|nah|nope|nahi|nahin|na|mat|rehne do|stay|stay here|not now|abhi nahi|don't open|do not open|mat kholo)$", RegexOption.IGNORE_CASE)
        val noBoundary = Regex("\\b(no|nahi|nahin|abhi nahi|mat kholo|stay here|don't open|do not open|rehne do)\\b", RegexOption.IGNORE_CASE)
        if (noExact.matches(norm) || noBoundary.containsMatchIn(norm)) {
            return DashboardReplyDecision.NO
        }

        val yesExact = Regex("^(yes|yeah|yep|yup|haan|haanji|han|hanji|ok|okay|sure|chalo|kholo|open|open it|open dashboard|open my dashboard|dashboard kholo|yes open dashboard|open am ai dashboard)$", RegexOption.IGNORE_CASE)
        val yesBoundary = Regex("\\b(yes|haan|haanji|hanji|dashboard kholo|open.*dashboard|open it|khol do)\\b", RegexOption.IGNORE_CASE)
        if (yesExact.matches(norm) || yesBoundary.containsMatchIn(norm)) {
            return DashboardReplyDecision.YES
        }

        return null
    }

    fun resolveAppEntity(rawTarget: String): AppLaunchEntity? {
        val clean = normalizeHinglishCommand(rawTarget)
            .replace(Regex("\\b(on my phone|on phone|in my phone|phone pe|phone par|mobile pe|app|application|the|my|please)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank()) return null

        for (entry in APP_CATALOG) {
            if (entry.aliases.any { clean == it || clean.contains(it) }) {
                return entry.entity
            }
        }

        val titleCased = clean.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        if (titleCased.length >= 2) {
            return AppLaunchEntity(
                appKey = clean.replace(" ", "_"),
                displayName = titleCased
            )
        }
        return null
    }

    private fun bilingualConfirmation(
        rawText: String,
        english: String,
        hindi: String,
        uiLanguage: JarvisLanguage
    ): String {
        val isHindi = DEVANAGARI_REGEX.containsMatchIn(rawText) || uiLanguage == JarvisLanguage.HINDI
        return if (isHindi) hindi else english
    }

    fun parseJarvisDeviceCommand(
        rawText: String,
        uiLanguage: JarvisLanguage = JarvisLanguage.ENGLISH
    ): JarvisDeviceCommand? {
        val raw = rawText.trim()
        if (raw.isBlank()) return null

        val wake = detectWakeWord(raw)
        val norm = wake.strippedCommand.ifBlank { normalizeHinglishCommand(raw) }
        if (norm.isBlank()) {
            return if (wake.detected) {
                JarvisDeviceCommand(
                    intent = JarvisDeviceIntent.WAKE_ACTIVATED,
                    rawText = raw,
                    normalizedText = norm,
                    displayName = "AM AI",
                    spokenReply = bilingualConfirmation(raw, "Yes Sir, I am listening.", "जी सर, मैं सुन रही हूँ।", uiLanguage)
                )
            } else {
                null
            }
        }

        val explicitPhone = Regex("\\b(on my phone|on phone|in my phone|my phone|phone pe|phone par|mobile|android)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(raw) || norm.contains("phone pe") || norm.contains("on my phone")

        // 1. Stop listening
        if (Regex("^(stop listening|stop voice|band karo|sunna band karo|chup|cancel listening|exit listening)$", RegexOption.IGNORE_CASE).matches(norm) ||
            Regex("\\b(stop listening|sunna band karo|listening band karo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.STOP_LISTENING,
                rawText = raw,
                normalizedText = norm,
                displayName = "Voice Matrix",
                spokenReply = bilingualConfirmation(raw, "Standing by on calm mode, Sir.", "जी सर, मैं शांत मोड पर हूँ।", uiLanguage)
            )
        }

        // 2. Open AM AI Dashboard
        if (Regex("\\b(open|show|launch|go to)\\s+(?:my\\s+)?(?:am\\s*ai\\s+)?dashboard\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\bdashboard\\s+(?:open|kholo|chalao|dikhao)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            norm == "dashboard"
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.OPEN_DASHBOARD,
                rawText = raw,
                normalizedText = norm,
                displayName = "AM AI Dashboard",
                spokenReply = bilingualConfirmation(raw, "Opening your AM AI Dashboard, Sir.", "आपका एएम एआई डैशबोर्ड खोल रही हूँ, सर।", uiLanguage)
            )
        }

        // 3a. Connect Phone via Bluetooth
        if (Regex("\\b(connect|pair|link)\\s+(?:my\\s+)?(?:android\\s+)?phone\\s+(?:via|over|with|using|on)\\s+bluetooth\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\bbluetooth\\s+(?:se\\s+)?(?:phone\\s+)?(?:connect|pair|link)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\bconnect\\s+(?:via\\s+)?bluetooth\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.CONNECT_PHONE_BLUETOOTH,
                rawText = raw,
                normalizedText = norm,
                displayName = "Bluetooth Phone Link",
                spokenReply = bilingualConfirmation(raw, "Opening Bluetooth phone link, Sir.", "ब्लूटूथ फ़ोन लिंक खोल रही हूँ, सर।", uiLanguage)
            )
        }

        // 3b. Scan same-Wi-Fi LAN AM AI servers
        if (Regex("\\b(scan|find|search|discover)\\s+(?:for\\s+)?(?:local\\s+)?(?:wifi|wi-fi|lan)\\s*(?:servers?|hosts?|devices?)?\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\b(wifi|wi-fi)\\s+(?:se\\s+)?(?:phone\\s+)?(?:connect|pair|scan|discover)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.SCAN_WIFI_SERVERS,
                rawText = raw,
                normalizedText = norm,
                displayName = "Wi-Fi LAN Discovery",
                spokenReply = bilingualConfirmation(raw, "Scanning Wi-Fi network for AM AI servers, Sir.", "वाइ-फ़ाई नेटवर्क पर एएम एआई सर्वर स्कैन कर रही हूँ, सर।", uiLanguage)
            )
        }

        // 3c. Scan nearby Bluetooth devices
        if (Regex("\\b(scan|search|find|discover)\\s+(?:nearby\\s+)?bluetooth(?:\\s+devices?)?\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\bbluetooth\\s+(?:devices?\\s+)?(?:scan|search|dhundo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_BLUETOOTH_SCAN,
                rawText = raw,
                normalizedText = norm,
                displayName = "Bluetooth Scanner",
                spokenReply = bilingualConfirmation(raw, "Scanning nearby Bluetooth devices, Sir.", "आसपास के ब्लूटूथ डिवाइस स्कैन कर रही हूँ, सर।", uiLanguage)
            )
        }

        // 3d. Open Wi-Fi / Bluetooth controls on phone
        if (Regex("\\b(open|show|enable|turn\\s+on|toggle)\\s+(?:phone\\s+)?(?:wi-fi|wifi)(?:\\s+(?:settings|panel))?\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\b(?:wifi|wi-fi)\\s+(?:settings|panel|kholo|chalao|on\\s+karo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_WIFI_CONTROL,
                rawText = raw,
                normalizedText = norm,
                displayName = "Wi-Fi Controls",
                spokenReply = bilingualConfirmation(raw, "Opening Wi-Fi controls, Sir.", "वाइ-फ़ाई कंट्रोल खोल रही हूँ, सर।", uiLanguage)
            )
        }

        if (Regex("\\b(open|show|enable|turn\\s+on|toggle)\\s+(?:phone\\s+)?bluetooth(?:\\s+(?:settings|panel))?\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\bbluetooth\\s+(?:settings|panel|kholo|chalao|on\\s+karo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_BLUETOOTH_CONTROL,
                rawText = raw,
                normalizedText = norm,
                displayName = "Bluetooth Controls",
                spokenReply = bilingualConfirmation(raw, "Opening Bluetooth controls, Sir.", "ब्लूटूथ कंट्रोल खोल रही हूँ, सर।", uiLanguage)
            )
        }

        // 3. Connect / Disconnect Phone
        if (Regex("\\b(connect|pair|link)\\s+(?:my\\s+)?(?:android\\s+)?phone\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\bphone\\s+(?:connect|pair|link)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.CONNECT_PHONE,
                rawText = raw,
                normalizedText = norm,
                displayName = "Phone Pairing",
                spokenReply = bilingualConfirmation(raw, "Opening phone pairing settings, Sir.", "फोन पेयरिंग पैनल खोल रही हूँ, सर।", uiLanguage)
            )
        }

        if (Regex("\\b(disconnect|unpair|unlink)\\s+(?:my\\s+)?(?:android\\s+)?phone\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.DISCONNECT_PHONE,
                rawText = raw,
                normalizedText = norm,
                displayName = "Phone Pairing",
                spokenReply = bilingualConfirmation(raw, "Disconnecting desktop phone bridge, Sir.", "डेस्कटॉप फोन ब्रिज डिस्कनेक्ट कर रही हूँ, सर।", uiLanguage)
            )
        }

        // 4. Phone Screen Mirroring
        if (Regex("\\b(show|mirror|share|cast|display|open|start)\\s+(?:my\\s+)?(?:android\\s+)?(?:phone\\s+screen|mobile\\s+screen|screen\\s+mirror(?:ing)?|screen\\s+share)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(norm) ||
            Regex("\\b(?:mera\\s+)?phone\\s+screen\\s+(?:dikhao|share|mirror|chalao|show)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.SHOW_PHONE_SCREEN,
                rawText = raw,
                normalizedText = norm,
                displayName = "Phone Screen Mirror",
                requiresMediaProjection = true,
                spokenReply = bilingualConfirmation(raw, "Preparing screen mirroring permission, Sir.", "स्क्रीन मिररिंग की अनुमति ले रही हूँ, सर।", uiLanguage)
            )
        }

        if (Regex("\\b(hide|stop|close|end)\\s+(?:my\\s+)?(?:phone\\s+screen|screen\\s+mirror(?:ing)?|screen\\s+share)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.STOP_PHONE_SCREEN,
                rawText = raw,
                normalizedText = norm,
                displayName = "Phone Screen Mirror",
                spokenReply = bilingualConfirmation(raw, "Stopping screen mirroring, Sir.", "स्क्रीन मिररिंग बंद कर रही हूँ, सर।", uiLanguage)
            )
        }

        // 5. System Back / Home / Recents
        if (Regex("^(go back|back|press back|navigate back|peeche jao|piche jao|wapas jao|back karo)$", RegexOption.IGNORE_CASE).matches(norm) ||
            Regex("\\b(go back|peeche jao|wapas jao|back on my phone|back karo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.GO_BACK,
                rawText = raw,
                normalizedText = norm,
                displayName = "Back",
                requiresAccessibility = true,
                spokenReply = bilingualConfirmation(raw, "Going back, Sir.", "पीछे जा रही हूँ, सर।", uiLanguage)
            )
        }

        if (Regex("^(go home|go to home screen|home screen|open home screen|home pe jao|home screen pe jao)$", RegexOption.IGNORE_CASE).matches(norm) ||
            Regex("\\b(go to home screen|home screen pe jao|go home on phone)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.GO_HOME,
                rawText = raw,
                normalizedText = norm,
                displayName = "Home Screen",
                spokenReply = bilingualConfirmation(raw, "Returning to the home screen, Sir.", "होम स्क्रीन पर जा रही हूँ, सर।", uiLanguage)
            )
        }

        if (Regex("\\b(recent apps|show recents|open recents|app switcher)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.OPEN_RECENTS,
                rawText = raw,
                normalizedText = norm,
                displayName = "Recent Apps",
                requiresAccessibility = true,
                spokenReply = bilingualConfirmation(raw, "Opening recent apps, Sir.", "रीसेंट ऐप्स खोल रही हूँ, सर।", uiLanguage)
            )
        }

        // 6. Camera
        if (Regex("\\b(open|launch|start)\\s+(?:the\\s+|my\\s+)?camera\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm) ||
            Regex("\\bcamera\\s+(?:open|kholo|chalao)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)
        ) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.OPEN_CAMERA,
                rawText = raw,
                normalizedText = norm,
                entity = resolveAppEntity("camera"),
                displayName = "Camera",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Opening the camera, Sir.", "कैमरा खोल रही हूँ, सर।", uiLanguage)
            )
        }

        // 7. System media playback control
        if (Regex("\\b(pause music|pause media|pause playback|gaana roko)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.CONTROL_MEDIA,
                rawText = raw,
                normalizedText = norm,
                mediaAction = "pause",
                displayName = "Media Playback",
                spokenReply = bilingualConfirmation(raw, "Pausing media playback, Sir.", "मीडिया रोक रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(resume music|resume media|play music|gaana chalao)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.CONTROL_MEDIA,
                rawText = raw,
                normalizedText = norm,
                mediaAction = "play",
                displayName = "Media Playback",
                spokenReply = bilingualConfirmation(raw, "Resuming media playback, Sir.", "मीडिया चला रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(next song|next track|skip track|agla gaana)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.CONTROL_MEDIA,
                rawText = raw,
                normalizedText = norm,
                mediaAction = "next",
                displayName = "Next Track",
                spokenReply = bilingualConfirmation(raw, "Skipping to the next track, Sir.", "अगला गाना चला रही हूँ, सर।", uiLanguage)
            )
        }

        // 8. Volume Control
        val volPercentMatch = Regex("\\b(?:set\\s+volume\\s+to|volume)\\s+(\\d{1,3})(?:\\s*%|\\s+percent)?\\b", RegexOption.IGNORE_CASE).find(norm)
        if (volPercentMatch != null) {
            val level = volPercentMatch.groupValues[1].toIntOrNull() ?: 50
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_VOLUME_CONTROL,
                rawText = raw,
                normalizedText = norm,
                actionTarget = "$level%",
                displayName = "Volume $level%",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Setting volume to $level percent, Sir.", "वॉल्यूम $level प्रतिशत कर रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(volume\\s+up|increase\\s+volume|louder|awaz\\s+badhao|aawaz\\s+badhao|volume\\s+badhao|sound\\s+badhao)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_VOLUME_CONTROL,
                rawText = raw,
                normalizedText = norm,
                actionTarget = "up",
                displayName = "Volume Up",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Increasing volume, Sir.", "वॉल्यूम बढ़ा रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(volume\\s+down|decrease\\s+volume|quieter|awaz\\s+kam\\s+karo|aawaz\\s+kam\\s+karo|volume\\s+kam\\s+karo|sound\\s+kam\\s+karo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_VOLUME_CONTROL,
                rawText = raw,
                normalizedText = norm,
                actionTarget = "down",
                displayName = "Volume Down",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Lowering volume, Sir.", "वॉल्यूम कम कर रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(mute\\s+phone|silent\\s+mode|silent\\s+karo|mute\\s+karo|mute)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_VOLUME_CONTROL,
                rawText = raw,
                normalizedText = norm,
                actionTarget = "mute",
                displayName = "Mute / Silent",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Switching to silent mode, Sir.", "साइलेंट मोड चालू कर रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(unmute\\s+phone|unmute|normal\\s+mode|normal\\s+sound)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_VOLUME_CONTROL,
                rawText = raw,
                normalizedText = norm,
                actionTarget = "unmute",
                displayName = "Unmute",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Unmuting phone audio, Sir.", "वॉल्यूम सामान्य कर रही हूँ, सर।", uiLanguage)
            )
        }

        // 9. Flashlight / Torch
        if (Regex("\\b(turn\\s+on\\s+flashlight|flashlight\\s+on|turn\\s+on\\s+torch|torch\\s+on|torch\\s+chalao|torch\\s+jalao|flashlight\\s+jalao)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_FLASHLIGHT,
                rawText = raw,
                normalizedText = norm,
                actionTarget = "on",
                displayName = "Flashlight On",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Turning on the flashlight, Sir.", "टॉर्च चालू कर रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(turn\\s+off\\s+flashlight|flashlight\\s+off|turn\\s+off\\s+torch|torch\\s+off|torch\\s+band\\s+karo|flashlight\\s+band\\s+karo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_FLASHLIGHT,
                rawText = raw,
                normalizedText = norm,
                actionTarget = "off",
                displayName = "Flashlight Off",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Turning off the flashlight, Sir.", "टॉर्च बंद कर रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(toggle\\s+flashlight|toggle\\s+torch)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_FLASHLIGHT,
                rawText = raw,
                normalizedText = norm,
                actionTarget = "toggle",
                displayName = "Toggle Flashlight",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Toggling flashlight, Sir.", "टॉर्च टॉगल कर रही हूँ, सर।", uiLanguage)
            )
        }

        // 10. Battery Status
        if (Regex("\\b(battery\\s+status|check\\s+battery|battery\\s+kitni\\s+hai|battery\\s+level|battery\\s+percent|phone\\s+battery)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_BATTERY_STATUS,
                rawText = raw,
                normalizedText = norm,
                displayName = "Battery Status",
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Checking battery telemetry, Sir.", "बैटरी स्थिति देख रही हूँ, सर।", uiLanguage)
            )
        }

        // 11. Notifications and Quick Settings
        if (Regex("\\b(open\\s+notifications|show\\s+notifications|notification\\s+panel|notifications\\s+dikhao|notifications\\s+kholo|notifications)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_OPEN_NOTIFICATIONS,
                rawText = raw,
                normalizedText = norm,
                displayName = "Notifications",
                requiresAccessibility = true,
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Opening notification panel, Sir.", "नोटिफिकेशन पैनल खोल रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(open\\s+quick\\s+settings|quick\\s+settings\\s+kholo|quick\\s+settings)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_OPEN_QUICK_SETTINGS,
                rawText = raw,
                normalizedText = norm,
                displayName = "Quick Settings",
                requiresAccessibility = true,
                explicitPhoneTarget = explicitPhone,
                spokenReply = bilingualConfirmation(raw, "Opening quick settings, Sir.", "क्विक सेटिंग्स खोल रही हूँ, सर।", uiLanguage)
            )
        }

        // 11b. Find My Phone Ring & Cross-Device Clipboard Sync
        if (Regex("\\b(stop\\s+ringing|stop\\s+find\\s+phone|stop\\s+phone\\s+ring|ring\\s+band\\s+karo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_STOP_RING,
                rawText = raw,
                normalizedText = norm,
                displayName = "Stop Phone Ring",
                explicitPhoneTarget = true,
                spokenReply = bilingualConfirmation(raw, "Stopping phone ringtone, Sir.", "फ़ोन रिंग बंद कर रही हूँ, सर।", uiLanguage)
            )
        }
        if (Regex("\\b(ring\\s+my\\s+phone|find\\s+my\\s+phone|locate\\s+my\\s+phone|phone\\s+bajao|mera\\s+phone\\s+dhundo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_FIND_RING,
                rawText = raw,
                normalizedText = norm,
                displayName = "Find My Phone",
                explicitPhoneTarget = true,
                spokenReply = bilingualConfirmation(raw, "Ringing your Android phone now, Sir.", "आपका एंड्रॉइड फ़ोन अभी बजा रही हूँ, सर।", uiLanguage)
            )
        }
        val copyClipMatch = Regex("^(?:please\\s+)?(?:copy|send|set)\\s+(?:to\\s+)?(?:phone\\s+)?clipboard\\s*:?\\s*(.+)$", RegexOption.IGNORE_CASE).find(norm)
        if (copyClipMatch != null) {
            val clipVal = copyClipMatch.groupValues[1].trim()
            if (clipVal.isNotBlank()) {
                return JarvisDeviceCommand(
                    intent = JarvisDeviceIntent.PHONE_SET_CLIPBOARD,
                    rawText = raw,
                    normalizedText = norm,
                    actionTarget = clipVal,
                    displayName = "Set Phone Clipboard",
                    explicitPhoneTarget = true,
                    spokenReply = bilingualConfirmation(raw, "Copying text to phone clipboard, Sir.", "टेक्स्ट फ़ोन क्लिपबोर्ड पर भेज रही हूँ, सर।", uiLanguage)
                )
            }
        }
        if (Regex("\\b(get\\s+phone\\s+clipboard|read\\s+phone\\s+clipboard|fetch\\s+phone\\s+clipboard|paste\\s+from\\s+phone)\\b", RegexOption.IGNORE_CASE).containsMatchIn(norm)) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_GET_CLIPBOARD,
                rawText = raw,
                normalizedText = norm,
                displayName = "Get Phone Clipboard",
                explicitPhoneTarget = true,
                spokenReply = bilingualConfirmation(raw, "Fetching your phone clipboard, Sir.", "फ़ोन क्लिपबोर्ड ला रही हूँ, सर।", uiLanguage)
            )
        }

        // 12. Accessibility Gestures: Scroll, Swipe, Tap, Type
        val scrollMatch = Regex("\\b(scroll\\s+down|scroll\\s+up|neeche\\s+scroll\\s+karo|upar\\s+scroll\\s+karo|scroll\\s+karo)\\b", RegexOption.IGNORE_CASE).find(norm)
        if (scrollMatch != null) {
            val isUp = norm.contains("up") || norm.contains("upar")
            val direction = if (isUp) "up" else "down"
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_SCROLL,
                rawText = raw,
                normalizedText = norm,
                actionTarget = direction,
                displayName = "Scroll $direction",
                requiresAccessibility = true,
                spokenReply = bilingualConfirmation(raw, "Scrolling $direction, Sir.", "$direction स्क्रॉल कर रही हूँ, सर।", uiLanguage)
            )
        }

        val swipeMatch = Regex("\\bswipe\\s+(left|right|up|down)\\b", RegexOption.IGNORE_CASE).find(norm)
        if (swipeMatch != null) {
            val direction = swipeMatch.groupValues[1].lowercase()
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_SWIPE,
                rawText = raw,
                normalizedText = norm,
                actionTarget = direction,
                displayName = "Swipe $direction",
                requiresAccessibility = true,
                spokenReply = bilingualConfirmation(raw, "Swiping $direction, Sir.", "$direction स्वाइप कर रही हूँ, सर।", uiLanguage)
            )
        }

        val tapLeading = Regex("^(?:please\\s+)?(?:click|tap\\s+on|tap|press)\\s+(.+)$", RegexOption.IGNORE_CASE).find(norm)
        val tapTrailing = Regex("^(.+?)\\s+(?:pe\\s+click\\s+karo|par\\s+tap\\s+karo|daba\\s+do|click\\s+karo|tap\\s+karo)$", RegexOption.IGNORE_CASE).find(norm)
        val tapCandidate = (tapLeading?.groupValues?.getOrNull(1) ?: tapTrailing?.groupValues?.getOrNull(1))?.trim()
        if (!tapCandidate.isNullOrBlank() && !Regex("\\b(photo|picture|selfie)\\b", RegexOption.IGNORE_CASE).containsMatchIn(tapCandidate)) {
            val cleanTarget = tapCandidate.replace(Regex("\\b(the|button|element|icon|link|on screen)\\b", RegexOption.IGNORE_CASE), " ").trim()
            if (cleanTarget.isNotBlank()) {
                return JarvisDeviceCommand(
                    intent = JarvisDeviceIntent.PHONE_TAP_ELEMENT,
                    rawText = raw,
                    normalizedText = norm,
                    actionTarget = cleanTarget,
                    displayName = "Tap '$cleanTarget'",
                    requiresAccessibility = true,
                    spokenReply = bilingualConfirmation(raw, "Tapping '$cleanTarget', Sir.", "'$cleanTarget' पर टैप कर रही हूँ, सर।", uiLanguage)
                )
            }
        }

        val typeLeading = Regex("^(?:please\\s+)?(?:type|write|enter)\\s+(.+)$", RegexOption.IGNORE_CASE).find(norm)
        val typeTrailing = Regex("^(.+?)\\s+(?:type\\s+karo|likho)$", RegexOption.IGNORE_CASE).find(norm)
        val typeCandidate = (typeLeading?.groupValues?.getOrNull(1) ?: typeTrailing?.groupValues?.getOrNull(1))?.trim()
        if (!typeCandidate.isNullOrBlank()) {
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_TYPE_TEXT,
                rawText = raw,
                normalizedText = norm,
                actionTarget = typeCandidate,
                displayName = "Type text",
                requiresAccessibility = true,
                spokenReply = bilingualConfirmation(raw, "Typing text, Sir.", "टेक्स्ट लिख रही हूँ, सर।", uiLanguage)
            )
        }

        // 13. Calls and SMS with mandatory explicit voice confirmation
        val callLeading = Regex("^(?:please\\s+)?(?:call|phone\\s+karo|make\\s+a\\s+call\\s+to)\\s+(.+)$", RegexOption.IGNORE_CASE).find(norm)
        val callTrailing = Regex("^(.+?)\\s+ko\\s+call\\s+karo$", RegexOption.IGNORE_CASE).find(norm)
        val callCandidate = (callLeading?.groupValues?.getOrNull(1) ?: callTrailing?.groupValues?.getOrNull(1))?.trim()
        if (!callCandidate.isNullOrBlank()) {
            val target = callCandidate.replace(Regex("\\b(on phone|my phone|please)\\b", RegexOption.IGNORE_CASE), "").trim()
            val promptMsg = "Do you want me to call $target? Please reply YES or NO."
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_CALL,
                rawText = raw,
                normalizedText = norm,
                actionTarget = target,
                displayName = "Call $target",
                explicitPhoneTarget = true,
                requiresConfirmation = true,
                confirmationPrompt = promptMsg,
                spokenReply = promptMsg
            )
        }

        val smsLeading = Regex("^(?:please\\s+)?(?:send\\s+message\\s+to|send\\s+sms\\s+to|sms\\s+to)\\s+(.+?)(?:\\s+(?:saying|message)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(norm)
        val smsTrailing = Regex("^(.+?)\\s+ko\\s+message\\s+bhejo(?:\\s+(.+))?$", RegexOption.IGNORE_CASE).find(norm)
        val smsTarget = (smsLeading?.groupValues?.getOrNull(1) ?: smsTrailing?.groupValues?.getOrNull(1))?.trim()
        if (!smsTarget.isNullOrBlank()) {
            val body = (smsLeading?.groupValues?.getOrNull(2) ?: smsTrailing?.groupValues?.getOrNull(2))?.trim()
            val promptMsg = if (!body.isNullOrBlank()) {
                "Do you want me to send SMS to $smsTarget with message '$body'? Please reply YES or NO."
            } else {
                "Do you want me to send SMS to $smsTarget? Please reply YES or NO."
            }
            return JarvisDeviceCommand(
                intent = JarvisDeviceIntent.PHONE_SMS,
                rawText = raw,
                normalizedText = norm,
                actionTarget = smsTarget,
                messageBody = body,
                displayName = "SMS to $smsTarget",
                explicitPhoneTarget = true,
                requiresConfirmation = true,
                confirmationPrompt = promptMsg,
                spokenReply = promptMsg
            )
        }

        // 14. Generic app launcher (English, Hindi, Hinglish)
        val openLeading = Regex("^(?:please\\s+)?(?:open|launch|start|run)\\s+(.+)$", RegexOption.IGNORE_CASE).find(norm)
        val openTrailing = Regex("^(.+?)\\s+(?:open|kholo|chalao)$", RegexOption.IGNORE_CASE).find(norm)
        val candidateApp = (openLeading?.groupValues?.getOrNull(1) ?: openTrailing?.groupValues?.getOrNull(1))?.trim()

        if (!candidateApp.isNullOrBlank()) {
            val internalGuard = Regex("^(?:security|brain center|multi ai|control center|media control|media player|media hud|openjarvis|open jarvis|new chat|memory vault|tasks|notes|planner|insights|research|telemetry|plugins)$", RegexOption.IGNORE_CASE)
            if (!explicitPhone && internalGuard.matches(candidateApp)) {
                return null
            }
            if (Regex("\\b(?:and\\s+play|play|search|for)\\b", RegexOption.IGNORE_CASE).containsMatchIn(candidateApp)) {
                return null
            }
            val entity = resolveAppEntity(candidateApp)
            if (entity != null) {
                return JarvisDeviceCommand(
                    intent = JarvisDeviceIntent.OPEN_PHONE_APP,
                    rawText = raw,
                    normalizedText = norm,
                    entity = entity,
                    displayName = entity.displayName,
                    explicitPhoneTarget = explicitPhone,
                    spokenReply = bilingualConfirmation(raw, "Opening ${entity.displayName}, Sir.", "${entity.displayName} खोल रही हूँ, सर।", uiLanguage)
                )
            }
        }

        return null
    }
}
