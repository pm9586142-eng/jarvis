/**
 * AM AI Unified JARVIS Voice Command Registry
 * Supports English, Hindi (Devanagari), and Hinglish natural voice commands
 * with entity/app-name extraction, wake-word detection, and permission/capability metadata.
 */

export const AM_WAKE_WORDS = [
  'hey am ai',
  'hey am',
  'ok am ai',
  'hello am ai',
  'sunno am ai',
  'suno am ai',
  'am ai',
  'hey jarvis',
  'jarvis',
];

const DEVANAGARI_HINT_REGEX = /[\u0900-\u097F]/;

const HINGLISH_PHRASE_REPLACEMENTS = [
  [/को\s+खोलो/gu, ' open'],
  [/खोलो/gu, ' open'],
  [/खोल\s+दो/gu, ' open'],
  [/चलाओ/gu, ' play'],
  [/दिखाओ/gu, ' show'],
  [/बंद\s+करो/gu, ' stop'],
  [/वापस\s+जाओ/gu, ' go back'],
  [/पीछे\s+जाओ/gu, ' go back'],
  [/होम\s+स्क्रीन/gu, ' home screen'],
  [/डैशबोर्ड/gu, ' dashboard'],
  [/कैमरा/gu, ' camera'],
  [/फ़ोन/gu, ' phone'],
  [/फोन/gu, ' phone'],
  [/स्क्रीन/gu, ' screen'],
  [/सेटिंग्स/gu, ' settings'],
  [/हाँजी|हांजी|हाँ|हां/gu, ' yes'],
  [/नहीं|नही|अभी\s+नहीं|मत\s+खोलो/gu, ' no'],
];

const APP_CATALOG = [
  {
    appKey: 'youtube',
    displayName: 'YouTube',
    aliases: ['youtube', 'you tube', 'yt', 'यूट्यूब'],
    androidPackages: ['com.google.android.youtube', 'app.revanced.android.youtube'],
    webFallbackUrl: 'https://www.youtube.com',
  },
  {
    appKey: 'whatsapp',
    displayName: 'WhatsApp',
    aliases: ['whatsapp', 'whats app', 'watsapp', 'व्हाट्सएप', 'व्हाट्सऐप'],
    androidPackages: ['com.whatsapp', 'com.whatsapp.w4b'],
    webFallbackUrl: 'https://web.whatsapp.com',
  },
  {
    appKey: 'instagram',
    displayName: 'Instagram',
    aliases: ['instagram', 'insta', 'ig', 'इंस्टाग्राम'],
    androidPackages: ['com.instagram.android'],
    webFallbackUrl: 'https://www.instagram.com',
  },
  {
    appKey: 'jio_settings',
    displayName: 'Jio Settings',
    aliases: [
      'jio settings',
      'jio setting',
      'myjio settings',
      'my jio settings',
      'jio network',
      'jio sim settings',
      'myjio',
      'my jio',
      'jio',
      'जियो सेटिंग्स',
      'जियो',
    ],
    androidPackages: ['com.jio.myjio', 'com.android.settings'],
    intentAction: 'android.settings.NETWORK_OPERATOR_SETTINGS',
    webFallbackUrl: 'https://www.jio.com',
  },
  {
    appKey: 'camera',
    displayName: 'Camera',
    aliases: ['camera', 'the camera', 'cam', 'selfie camera', 'कैमरा'],
    androidPackages: [],
    intentAction: 'android.media.action.STILL_IMAGE_CAMERA',
    webFallbackUrl: null,
  },
  {
    appKey: 'settings',
    displayName: 'Android Settings',
    aliases: ['phone settings', 'device settings', 'android settings', 'system settings', 'settings', 'setting'],
    androidPackages: ['com.android.settings'],
    intentAction: 'android.settings.SETTINGS',
    webFallbackUrl: null,
  },
  {
    appKey: 'wifi_settings',
    displayName: 'Wi-Fi Settings',
    aliases: ['wifi settings', 'wi-fi settings', 'wifi', 'wi-fi'],
    androidPackages: ['com.android.settings'],
    intentAction: 'android.settings.WIFI_SETTINGS',
    webFallbackUrl: null,
  },
  {
    appKey: 'bluetooth_settings',
    displayName: 'Bluetooth Settings',
    aliases: ['bluetooth settings', 'bluetooth'],
    androidPackages: ['com.android.settings'],
    intentAction: 'android.settings.BLUETOOTH_SETTINGS',
    webFallbackUrl: null,
  },
  {
    appKey: 'chrome',
    displayName: 'Chrome',
    aliases: ['chrome', 'google chrome', 'browser'],
    androidPackages: ['com.android.chrome'],
    webFallbackUrl: 'https://www.google.com',
  },
  {
    appKey: 'spotify',
    displayName: 'Spotify',
    aliases: ['spotify', 'स्पॉटिफाई'],
    androidPackages: ['com.spotify.music'],
    webFallbackUrl: 'https://open.spotify.com',
  },
  {
    appKey: 'maps',
    displayName: 'Google Maps',
    aliases: ['google maps', 'maps', 'navigation'],
    androidPackages: ['com.google.android.apps.maps'],
    webFallbackUrl: 'https://maps.google.com',
  },
  {
    appKey: 'gmail',
    displayName: 'Gmail',
    aliases: ['gmail', 'email', 'mail'],
    androidPackages: ['com.google.android.gm'],
    webFallbackUrl: 'https://mail.google.com',
  },
  {
    appKey: 'phone',
    displayName: 'Phone Dialer',
    aliases: ['phone', 'dialer', 'phone dialer', 'call app'],
    androidPackages: ['com.google.android.dialer', 'com.android.dialer'],
    intentAction: 'android.intent.action.DIAL',
    webFallbackUrl: null,
  },
  {
    appKey: 'messages',
    displayName: 'Messages',
    aliases: ['messages', 'sms', 'text messages'],
    androidPackages: ['com.google.android.apps.messaging', 'com.android.messaging'],
    webFallbackUrl: null,
  },
  {
    appKey: 'gallery',
    displayName: 'Photos & Gallery',
    aliases: ['gallery', 'photos', 'google photos'],
    androidPackages: ['com.google.android.apps.photos', 'com.sec.android.gallery3d'],
    webFallbackUrl: null,
  },
  {
    appKey: 'flipkart',
    displayName: 'Flipkart',
    aliases: ['flipkart', 'flip kart', 'फ्लिपकार्ट'],
    androidPackages: ['com.flipkart.android'],
    webFallbackUrl: 'https://www.flipkart.com',
  },
  {
    appKey: 'calculator',
    displayName: 'Calculator',
    aliases: ['calculator', 'calc', 'कैलकुलेटर'],
    androidPackages: ['com.google.android.calculator', 'com.android.calculator2'],
    webFallbackUrl: null,
  },
];

export function normalizeHinglishCommand(rawText) {
  let text = String(rawText || '').trim();
  if (!text) return '';

  for (const [pattern, replacement] of HINGLISH_PHRASE_REPLACEMENTS) {
    text = text.replace(pattern, replacement);
  }

  return text
    .toLowerCase()
    .replace(/[^\p{L}\p{M}\p{N}\s'.-]/gu, ' ')
    .replace(/(?:^|\s)[.-]+|[.-]+(?=\s|$)/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function detectWakeWord(rawText) {
  const normalized = normalizeHinglishCommand(rawText);
  if (!normalized) {
    return { detected: false, wakeWord: null, strippedCommand: '' };
  }

  for (const wake of AM_WAKE_WORDS) {
    if (normalized === wake) {
      return { detected: true, wakeWord: wake, strippedCommand: '' };
    }
    if (normalized.startsWith(`${wake} `)) {
      return {
        detected: true,
        wakeWord: wake,
        strippedCommand: normalized.slice(wake.length).trim(),
      };
    }
  }

  return { detected: false, wakeWord: null, strippedCommand: normalized };
}

/**
 * Parses spoken or typed replies to:
 * "Hello Sir, welcome back. Shall I open your AM AI Dashboard?"
 */
export function parseDashboardPermissionReply(rawText) {
  const { strippedCommand } = detectWakeWord(rawText);
  const norm = strippedCommand || normalizeHinglishCommand(rawText);
  if (!norm) return null;

  // Negative responses first (so "abhi nahi" / "no don't open dashboard" never triggers YES)
  if (
    /^(no|nah|nope|nahi|nahin|na|mat|rehne do|stay|stay here|not now|abhi nahi|don't open|do not open|mat kholo)$/i.test(
      norm
    ) ||
    /\b(no|nahi|nahin|abhi nahi|mat kholo|stay here|don't open|do not open|rehne do)\b/i.test(norm)
  ) {
    return 'NO';
  }

  if (
    /^(yes|yeah|yep|yup|haan|haanji|han|hanji|ok|okay|sure|chalo|kholo|open|open it|open dashboard|open my dashboard|dashboard kholo|yes open dashboard|open am ai dashboard)$/i.test(
      norm
    ) ||
    /\b(yes|haan|haanji|hanji|dashboard kholo|open.*dashboard|open it|khol do)\b/i.test(norm)
  ) {
    return 'YES';
  }

  return null;
}

export function resolveAppEntity(rawTarget) {
  const clean = normalizeHinglishCommand(rawTarget)
    .replace(/\b(on my phone|on phone|in my phone|phone pe|phone par|mobile pe|app|application|the|my|please)\b/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim();

  if (!clean) return null;

  for (const entry of APP_CATALOG) {
    for (const alias of entry.aliases) {
      if (clean === alias || clean.includes(alias)) {
        return {
          appKey: entry.appKey,
          displayName: entry.displayName,
          androidPackages: [...entry.androidPackages],
          intentAction: entry.intentAction || null,
          webFallbackUrl: entry.webFallbackUrl || null,
        };
      }
    }
  }

  // Generic dynamic app entity fallback (e.g., "Telegram", "Paytm", "Swiggy")
  const titleCased = clean
    .split(' ')
    .filter(Boolean)
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(' ');

  if (titleCased.length >= 2) {
    return {
      appKey: clean.replace(/\s+/g, '_'),
      displayName: titleCased,
      androidPackages: [],
      intentAction: null,
      webFallbackUrl: null,
    };
  }

  return null;
}

function buildBilingualConfirmation(rawText, englishMsg, hindiMsg, uiLanguage) {
  const isHindi = DEVANAGARI_HINT_REGEX.test(String(rawText || '')) || uiLanguage === 'HINDI';
  return isHindi ? hindiMsg : englishMsg;
}

/**
 * Parses real JARVIS voice commands across English, Hindi, and Hinglish.
 * Returns null when the input is general conversational AI or a different subsystem command.
 */
export function parseJarvisDeviceCommand(rawText, uiLanguage = 'EN') {
  const raw = String(rawText || '').trim();
  if (!raw) return null;

  const wake = detectWakeWord(raw);
  const norm = wake.strippedCommand || normalizeHinglishCommand(raw);
  if (!norm) {
    if (wake.detected) {
      return {
        intent: 'WAKE_ACTIVATED',
        rawText: raw,
        normalizedText: norm,
        entity: null,
        displayName: 'AM AI',
        confidence: 0.99,
        requiresPhoneBridge: false,
        spokenReply: buildBilingualConfirmation(
          raw,
          'Yes Sir, I am listening.',
          'जी सर, मैं सुन रही हूँ।',
          uiLanguage
        ),
      };
    }
    return null;
  }

  const explicitPhone =
    /\b(on my phone|on phone|in my phone|my phone|phone pe|phone par|mobile|android)\b/i.test(raw) ||
    /\b(phone pe|phone par|on my phone)\b/i.test(norm);

  // 1. Stop listening
  if (
    /^(stop listening|stop voice|band karo|sunna band karo|chup|mute|cancel listening|exit listening)$/i.test(
      norm
    ) ||
    /\b(stop listening|sunna band karo|listening band karo)\b/i.test(norm)
  ) {
    return {
      intent: 'STOP_LISTENING',
      rawText: raw,
      normalizedText: norm,
      entity: null,
      displayName: 'Voice Matrix',
      confidence: 0.98,
      requiresPhoneBridge: false,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Standing by on calm mode, Sir.',
        'जी सर, मैं शांत मोड पर हूँ।',
        uiLanguage
      ),
    };
  }

  // 2. Open AM AI Dashboard
  if (
    /\b(open|show|launch|go to)\s+(?:my\s+)?(?:am\s*ai\s+)?dashboard\b/i.test(norm) ||
    /\bdashboard\s+(?:open|kholo|chalao|dikhao)\b/i.test(norm) ||
    norm === 'dashboard'
  ) {
    return {
      intent: 'OPEN_DASHBOARD',
      rawText: raw,
      normalizedText: norm,
      entity: 'dashboard',
      displayName: 'AM AI Dashboard',
      confidence: 0.98,
      requiresPhoneBridge: false,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Opening your AM AI Dashboard, Sir.',
        'आपका एएम एआई डैशबोर्ड खोल रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 3a. Connect Phone via Bluetooth (EN / Hinglish)
  if (
    /\b(connect|pair|link)\s+(?:my\s+)?(?:android\s+)?phone\s+(?:via|over|with|using|on)\s+bluetooth\b/i.test(norm) ||
    /\bbluetooth\s+(?:se\s+)?(?:phone\s+)?(?:connect|pair|link)\b/i.test(norm) ||
    /\bconnect\s+(?:via\s+)?bluetooth\b/i.test(norm)
  ) {
    return {
      intent: 'CONNECT_PHONE_BLUETOOTH',
      rawText: raw,
      normalizedText: norm,
      entity: 'bluetooth_bridge',
      displayName: 'Bluetooth Phone Bridge',
      confidence: 0.97,
      requiresPhoneBridge: false,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Starting Web Bluetooth phone connection, Sir.',
        'ब्लूटूथ से फ़ोन कनेक्ट शुरू कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 3b. Scan Wi-Fi / LAN AM AI servers
  if (
    /\b(scan|find|search|discover)\s+(?:for\s+)?(?:local\s+)?(?:wifi|wi-fi|lan)\s*(?:servers?|hosts?|devices?)?\b/i.test(norm) ||
    /\b(wifi|wi-fi)\s+(?:se\s+)?(?:phone\s+)?(?:connect|pair|scan|discover)\b/i.test(norm)
  ) {
    return {
      intent: 'SCAN_WIFI_SERVERS',
      rawText: raw,
      normalizedText: norm,
      entity: 'wifi_lan_discovery',
      displayName: 'Wi-Fi LAN Discovery',
      confidence: 0.96,
      requiresPhoneBridge: false,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Scanning same-Wi-Fi LAN for AM AI servers, Sir.',
        'वाइ-फ़ाई नेटवर्क पर एएम एआई सर्वर स्कैन कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 3c. Scan nearby Bluetooth devices on Phone
  if (
    /\b(scan|search|find|discover)\s+(?:nearby\s+)?bluetooth(?:\s+devices?)?\b/i.test(norm) ||
    /\bbluetooth\s+(?:devices?\s+)?(?:scan|search|dhundo)\b/i.test(norm)
  ) {
    return {
      intent: 'PHONE_BLUETOOTH_SCAN',
      rawText: raw,
      normalizedText: norm,
      entity: 'bluetooth_scan',
      displayName: 'Bluetooth Scanner',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Scanning nearby Bluetooth devices on your phone, Sir.',
        'आसपास के ब्लूटूथ डिवाइस स्कैन कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 3d. Open / Control Wi-Fi & Bluetooth panels on Phone
  if (
    /\b(open|show|enable|turn\s+on|toggle)\s+(?:phone\s+)?(?:wi-fi|wifi)(?:\s+(?:settings|panel))?\b/i.test(norm) ||
    /\b(?:wifi|wi-fi)\s+(?:settings|panel|kholo|chalao|on\s+karo)\b/i.test(norm)
  ) {
    return {
      intent: 'PHONE_WIFI_CONTROL',
      rawText: raw,
      normalizedText: norm,
      entity: 'wifi_panel',
      displayName: 'Wi-Fi Settings',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Opening Wi-Fi controls on your phone, Sir.',
        'फ़ोन पर वाइ-फ़ाई कंट्रोल खोल रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  if (
    /\b(open|show|enable|turn\s+on|toggle)\s+(?:phone\s+)?bluetooth(?:\s+(?:settings|panel))?\b/i.test(norm) ||
    /\bbluetooth\s+(?:settings|panel|kholo|chalao|on\s+karo)\b/i.test(norm)
  ) {
    return {
      intent: 'PHONE_BLUETOOTH_CONTROL',
      rawText: raw,
      normalizedText: norm,
      entity: 'bluetooth_panel',
      displayName: 'Bluetooth Controls',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Opening Bluetooth controls on your phone, Sir.',
        'फ़ोन पर ब्लूटूथ कंट्रोल खोल रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 3. Connect / Pair / Disconnect Phone
  if (
    /\b(connect|pair|link)\s+(?:my\s+)?(?:android\s+)?phone\b/i.test(norm) ||
    /\bphone\s+(?:connect|pair|link)\b/i.test(norm)
  ) {
    return {
      intent: 'CONNECT_PHONE',
      rawText: raw,
      normalizedText: norm,
      entity: 'phone_bridge',
      displayName: 'Android Phone Bridge',
      confidence: 0.96,
      requiresPhoneBridge: false,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Opening Android phone pairing panel, Sir.',
        'फोन पेयरिंग पैनल खोल रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  if (
    /\b(disconnect|unpair|unlink)\s+(?:my\s+)?(?:android\s+)?phone\b/i.test(norm) ||
    /\bphone\s+disconnect\b/i.test(norm)
  ) {
    return {
      intent: 'DISCONNECT_PHONE',
      rawText: raw,
      normalizedText: norm,
      entity: 'phone_bridge',
      displayName: 'Android Phone Bridge',
      confidence: 0.96,
      requiresPhoneBridge: false,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Disconnecting your paired Android phone, Sir.',
        'पेयर्ड एंड्रॉइड फोन डिस्कनेक्ट कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 4. Phone Screen Mirroring
  if (
    /\b(show|mirror|share|cast|display|open|start)\s+(?:my\s+)?(?:android\s+)?(?:phone\s+screen|mobile\s+screen|screen\s+mirror(?:ing)?|screen\s+share)\b/i.test(
      norm
    ) ||
    /\b(?:mera\s+)?phone\s+screen\s+(?:dikhao|share|mirror|chalao|show)\b/i.test(norm)
  ) {
    return {
      intent: 'SHOW_PHONE_SCREEN',
      rawText: raw,
      normalizedText: norm,
      entity: 'screen_mirror',
      displayName: 'Phone Screen Mirror',
      confidence: 0.97,
      requiresPhoneBridge: true,
      requiresMediaProjection: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Requesting live Android screen mirror stream, Sir.',
        'फोन स्क्रीन मिररिंग शुरू कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  if (
    /\b(hide|stop|close|end)\s+(?:my\s+)?(?:phone\s+screen|screen\s+mirror(?:ing)?|screen\s+share)\b/i.test(
      norm
    ) ||
    /\bscreen\s+(?:share|mirror(?:ing)?)\s+(?:stop|band|close)\b/i.test(norm)
  ) {
    return {
      intent: 'STOP_PHONE_SCREEN',
      rawText: raw,
      normalizedText: norm,
      entity: 'screen_mirror',
      displayName: 'Phone Screen Mirror',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Stopping screen mirroring, Sir.',
        'स्क्रीन मिररिंग बंद कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 5. Global Android Navigation: Go Back / Go Home / Recent Apps
  if (
    /^(go back|back|press back|navigate back|peeche jao|piche jao|wapas jao|back karo)$/i.test(norm) ||
    /\b(go back|peeche jao|wapas jao|back on my phone|back karo)\b/i.test(norm)
  ) {
    return {
      intent: 'GO_BACK',
      rawText: raw,
      normalizedText: norm,
      entity: 'system_back',
      displayName: 'Back',
      confidence: 0.96,
      requiresPhoneBridge: true,
      requiresAccessibility: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Executing Back action, Sir.',
        'बैक कमांड चला रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  if (
    /^(go home|go to home screen|home screen|open home screen|home pe jao|home screen pe jao)$/i.test(
      norm
    ) ||
    /\b(go to home screen|home screen pe jao|go home on phone)\b/i.test(norm)
  ) {
    return {
      intent: 'GO_HOME',
      rawText: raw,
      normalizedText: norm,
      entity: 'system_home',
      displayName: 'Home Screen',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Returning to the Android home screen, Sir.',
        'एंड्रॉइड होम स्क्रीन पर जा रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  if (/\b(recent apps|show recents|open recents|app switcher)\b/i.test(norm)) {
    return {
      intent: 'OPEN_RECENTS',
      rawText: raw,
      normalizedText: norm,
      entity: 'system_recents',
      displayName: 'Recent Apps',
      confidence: 0.94,
      requiresPhoneBridge: true,
      requiresAccessibility: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Opening recent apps switcher, Sir.',
        'रीसेंट ऐप्स खोल रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 6. Camera shortcut
  if (
    /\b(open|launch|start)\s+(?:the\s+|my\s+)?camera\b/i.test(norm) ||
    /\bcamera\s+(?:open|kholo|chalao)\b/i.test(norm)
  ) {
    const camEntity = resolveAppEntity('camera');
    return {
      intent: 'OPEN_CAMERA',
      rawText: raw,
      normalizedText: norm,
      entity: camEntity,
      displayName: 'Camera',
      confidence: 0.97,
      explicitPhoneTarget: explicitPhone,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Opening the camera, Sir.',
        'कैमरा खोल रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 7. Volume Control
  const volPercentMatch = norm.match(/\b(?:set\s+volume\s+to|volume)\s+(\d{1,3})(?:\s*%|\s+percent)?\b/i);
  if (volPercentMatch) {
    const level = parseInt(volPercentMatch[1], 10) || 50;
    return {
      intent: 'PHONE_VOLUME_CONTROL',
      rawText: raw,
      normalizedText: norm,
      actionTarget: `${level}%`,
      displayName: `Volume ${level}%`,
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        `Setting volume to ${level} percent, Sir.`,
        `वॉल्यूम ${level} प्रतिशत कर रही हूँ, सर।`,
        uiLanguage
      ),
    };
  }
  if (/\b(volume\s+up|increase\s+volume|louder|awaz\s+badhao|aawaz\s+badhao|volume\s+badhao|sound\s+badhao)\b/i.test(norm)) {
    return {
      intent: 'PHONE_VOLUME_CONTROL',
      rawText: raw,
      normalizedText: norm,
      actionTarget: 'up',
      displayName: 'Volume Up',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Increasing volume, Sir.',
        'वॉल्यूम बढ़ा रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  if (/\b(volume\s+down|decrease\s+volume|quieter|awaz\s+kam\s+karo|aawaz\s+kam\s+karo|volume\s+kam\s+karo|sound\s+kam\s+karo)\b/i.test(norm)) {
    return {
      intent: 'PHONE_VOLUME_CONTROL',
      rawText: raw,
      normalizedText: norm,
      actionTarget: 'down',
      displayName: 'Volume Down',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Lowering volume, Sir.',
        'वॉल्यूम कम कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  if (/\b(mute\s+phone|silent\s+mode|silent\s+karo|mute\s+karo|mute)\b/i.test(norm)) {
    return {
      intent: 'PHONE_VOLUME_CONTROL',
      rawText: raw,
      normalizedText: norm,
      actionTarget: 'mute',
      displayName: 'Mute / Silent',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Switching to silent mode, Sir.',
        'साइलेंट मोड चालू कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  if (/\b(unmute\s+phone|unmute|normal\s+mode|normal\s+sound)\b/i.test(norm)) {
    return {
      intent: 'PHONE_VOLUME_CONTROL',
      rawText: raw,
      normalizedText: norm,
      actionTarget: 'unmute',
      displayName: 'Unmute',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Unmuting phone audio, Sir.',
        'वॉल्यूम सामान्य कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 8. Flashlight / Torch
  if (/\b(turn\s+on\s+flashlight|flashlight\s+on|turn\s+on\s+torch|torch\s+on|torch\s+chalao|torch\s+jalao|flashlight\s+jalao)\b/i.test(norm)) {
    return {
      intent: 'PHONE_FLASHLIGHT',
      rawText: raw,
      normalizedText: norm,
      actionTarget: 'on',
      displayName: 'Flashlight On',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Turning on the flashlight, Sir.',
        'टॉर्च चालू कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  if (/\b(turn\s+off\s+flashlight|flashlight\s+off|turn\s+off\s+torch|torch\s+off|torch\s+band\s+karo|flashlight\s+band\s+karo)\b/i.test(norm)) {
    return {
      intent: 'PHONE_FLASHLIGHT',
      rawText: raw,
      normalizedText: norm,
      actionTarget: 'off',
      displayName: 'Flashlight Off',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Turning off the flashlight, Sir.',
        'टॉर्च बंद कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  if (/\b(toggle\s+flashlight|toggle\s+torch)\b/i.test(norm)) {
    return {
      intent: 'PHONE_FLASHLIGHT',
      rawText: raw,
      normalizedText: norm,
      actionTarget: 'toggle',
      displayName: 'Toggle Flashlight',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Toggling flashlight, Sir.',
        'टॉर्च टॉगल कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 9. Battery Status
  if (/\b(battery\s+status|check\s+battery|battery\s+kitni\s+hai|battery\s+level|battery\s+percent|phone\s+battery)\b/i.test(norm)) {
    return {
      intent: 'PHONE_BATTERY_STATUS',
      rawText: raw,
      normalizedText: norm,
      displayName: 'Battery Status',
      confidence: 0.97,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Checking battery telemetry, Sir.',
        'बैटरी स्थिति देख रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 10. Notifications and Quick Settings
  if (/\b(open\s+notifications|show\s+notifications|notification\s+panel|notifications\s+dikhao|notifications\s+kholo|notifications)\b/i.test(norm)) {
    return {
      intent: 'PHONE_OPEN_NOTIFICATIONS',
      rawText: raw,
      normalizedText: norm,
      displayName: 'Notifications',
      confidence: 0.96,
      requiresPhoneBridge: true,
      requiresAccessibility: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Opening notification panel, Sir.',
        'नोटिफिकेशन पैनल खोल रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  if (/\b(open\s+quick\s+settings|quick\s+settings\s+kholo|quick\s+settings)\b/i.test(norm)) {
    return {
      intent: 'PHONE_OPEN_QUICK_SETTINGS',
      rawText: raw,
      normalizedText: norm,
      displayName: 'Quick Settings',
      confidence: 0.96,
      requiresPhoneBridge: true,
      requiresAccessibility: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Opening quick settings, Sir.',
        'क्विक सेटिंग्स खोल रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 10b. Find My Phone Ring & Cross-Device Clipboard Sync
  if (/\b(stop\s+ringing|stop\s+find\s+phone|stop\s+phone\s+ring|ring\s+band\s+karo)\b/i.test(norm)) {
    return {
      intent: 'PHONE_STOP_RING',
      rawText: raw,
      normalizedText: norm,
      displayName: 'Stop Phone Ring',
      confidence: 0.97,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Stopping phone ringtone, Sir.',
        'फ़ोन रिंग बंद कर रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  if (/\b(ring\s+my\s+phone|find\s+my\s+phone|locate\s+my\s+phone|phone\s+bajao|mera\s+phone\s+dhundo)\b/i.test(norm)) {
    return {
      intent: 'PHONE_FIND_RING',
      rawText: raw,
      normalizedText: norm,
      displayName: 'Find My Phone',
      confidence: 0.97,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Ringing your Android phone now, Sir.',
        'आपका एंड्रॉइड फ़ोन अभी बजा रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  const copyClipMatch = norm.match(/^(?:please\s+)?(?:copy|send|set)\s+(?:to\s+)?(?:phone\s+)?clipboard\s*:?\s*(.+)$/i);
  if (copyClipMatch && copyClipMatch[1]?.trim()) {
    const clipVal = copyClipMatch[1].trim();
    return {
      intent: 'PHONE_SET_CLIPBOARD',
      rawText: raw,
      normalizedText: norm,
      actionTarget: clipVal,
      displayName: 'Set Phone Clipboard',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Copying text to phone clipboard, Sir.',
        'टेक्स्ट फ़ोन क्लिपबोर्ड पर भेज रही हूँ, सर।',
        uiLanguage
      ),
    };
  }
  if (/\b(get\s+phone\s+clipboard|read\s+phone\s+clipboard|fetch\s+phone\s+clipboard|paste\s+from\s+phone)\b/i.test(norm)) {
    return {
      intent: 'PHONE_GET_CLIPBOARD',
      rawText: raw,
      normalizedText: norm,
      displayName: 'Get Phone Clipboard',
      confidence: 0.96,
      requiresPhoneBridge: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Fetching your phone clipboard, Sir.',
        'फ़ोन क्लिपबोर्ड ला रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 11. Accessibility Gestures: Scroll, Swipe, Tap, Type
  const scrollMatch = norm.match(/\b(scroll\s+down|scroll\s+up|neeche\s+scroll\s+karo|upar\s+scroll\s+karo|scroll\s+karo)\b/i);
  if (scrollMatch) {
    const isUp = /up|upar/i.test(norm);
    const direction = isUp ? 'up' : 'down';
    return {
      intent: 'PHONE_SCROLL',
      rawText: raw,
      normalizedText: norm,
      actionTarget: direction,
      displayName: `Scroll ${direction}`,
      confidence: 0.96,
      requiresPhoneBridge: true,
      requiresAccessibility: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        `Scrolling ${direction}, Sir.`,
        `${direction} स्क्रॉल कर रही हूँ, सर।`,
        uiLanguage
      ),
    };
  }

  const swipeMatch = norm.match(/\bswipe\s+(left|right|up|down)\b/i);
  if (swipeMatch) {
    const direction = swipeMatch[1].toLowerCase();
    return {
      intent: 'PHONE_SWIPE',
      rawText: raw,
      normalizedText: norm,
      actionTarget: direction,
      displayName: `Swipe ${direction}`,
      confidence: 0.96,
      requiresPhoneBridge: true,
      requiresAccessibility: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        `Swiping ${direction}, Sir.`,
        `${direction} स्वाइप कर रही हूँ, सर।`,
        uiLanguage
      ),
    };
  }

  const tapLeading = norm.match(/^(?:please\s+)?(?:click|tap\s+on|tap|press)\s+(.+)$/i);
  const tapTrailing = norm.match(/^(.+?)\s+(?:pe\s+click\s+karo|par\s+tap\s+karo|daba\s+do|click\s+karo|tap\s+karo)$/i);
  const tapCandidate = (tapLeading?.[1] || tapTrailing?.[1])?.trim();
  if (tapCandidate && !/\b(photo|picture|selfie)\b/i.test(tapCandidate)) {
    const cleanTarget = tapCandidate.replace(/\b(the|button|element|icon|link|on screen)\b/gi, ' ').trim();
    if (cleanTarget) {
      return {
        intent: 'PHONE_TAP_ELEMENT',
        rawText: raw,
        normalizedText: norm,
        actionTarget: cleanTarget,
        displayName: `Tap '${cleanTarget}'`,
        confidence: 0.95,
        requiresPhoneBridge: true,
        requiresAccessibility: true,
        spokenReply: buildBilingualConfirmation(
          raw,
          `Tapping '${cleanTarget}', Sir.`,
          `'${cleanTarget}' पर टैप कर रही हूँ, सर।`,
          uiLanguage
        ),
      };
    }
  }

  const typeLeading = norm.match(/^(?:please\s+)?(?:type|write|enter)\s+(.+)$/i);
  const typeTrailing = norm.match(/^(.+?)\s+(?:type\s+karo|likho)$/i);
  const typeCandidate = (typeLeading?.[1] || typeTrailing?.[1])?.trim();
  if (typeCandidate) {
    return {
      intent: 'PHONE_TYPE_TEXT',
      rawText: raw,
      normalizedText: norm,
      actionTarget: typeCandidate,
      displayName: 'Type text',
      confidence: 0.95,
      requiresPhoneBridge: true,
      requiresAccessibility: true,
      spokenReply: buildBilingualConfirmation(
        raw,
        'Typing text, Sir.',
        'टेक्स्ट लिख रही हूँ, सर।',
        uiLanguage
      ),
    };
  }

  // 12. Calls and SMS with mandatory explicit voice confirmation
  const callLeading = norm.match(/^(?:please\s+)?(?:call|phone\s+karo|make\s+a\s+call\s+to)\s+(.+)$/i);
  const callTrailing = norm.match(/^(.+?)\s+ko\s+call\s+karo$/i);
  const callCandidate = (callLeading?.[1] || callTrailing?.[1])?.trim();
  if (callCandidate) {
    const target = callCandidate.replace(/\b(on phone|my phone|please)\b/gi, '').trim();
    const promptMsg = `Do you want me to call ${target}? Please reply YES or NO.`;
    return {
      intent: 'PHONE_CALL',
      rawText: raw,
      normalizedText: norm,
      actionTarget: target,
      displayName: `Call ${target}`,
      confidence: 0.97,
      explicitPhoneTarget: true,
      requiresPhoneBridge: true,
      requiresConfirmation: true,
      confirmationPrompt: promptMsg,
      spokenReply: promptMsg,
    };
  }

  const smsLeading = norm.match(/^(?:please\s+)?(?:send\s+message\s+to|send\s+sms\s+to|sms\s+to)\s+(.+?)(?:\s+(?:saying|message)\s+(.+))?$/i);
  const smsTrailing = norm.match(/^(.+?)\s+ko\s+message\s+bhejo(?:\s+(.+))?$/i);
  const smsTarget = (smsLeading?.[1] || smsTrailing?.[1])?.trim();
  if (smsTarget) {
    const body = (smsLeading?.[2] || smsTrailing?.[2])?.trim() || null;
    const promptMsg = body
      ? `Do you want me to send SMS to ${smsTarget} with message '${body}'? Please reply YES or NO.`
      : `Do you want me to send SMS to ${smsTarget}? Please reply YES or NO.`;
    return {
      intent: 'PHONE_SMS',
      rawText: raw,
      normalizedText: norm,
      actionTarget: smsTarget,
      messageBody: body,
      displayName: `SMS to ${smsTarget}`,
      confidence: 0.97,
      explicitPhoneTarget: true,
      requiresPhoneBridge: true,
      requiresConfirmation: true,
      confirmationPrompt: promptMsg,
      spokenReply: promptMsg,
    };
  }

  // 13. Open / Launch Phone App (English + Hindi/Hinglish)
  // Patterns:
  // - "open whatsapp on my phone"
  // - "instagram kholo" -> normalized to "instagram open"
  // - "open jio settings"
  // - "launch spotify"
  let candidateApp = null;
  const openLeading = norm.match(/^(?:please\s+)?(?:open|launch|start|run)\s+(.+)$/i);
  const openTrailing = norm.match(/^(.+?)\s+(?:open|kholo|chalao)$/i);

  if (openLeading && openLeading[1]) {
    candidateApp = openLeading[1].trim();
  } else if (openTrailing && openTrailing[1]) {
    candidateApp = openTrailing[1].trim();
  }

  if (candidateApp) {
    // Do not intercept pure AI workspace navigation commands handled elsewhere unless explicit phone target
    const internalScreenGuard =
      /^(?:security|brain center|multi ai|control center|media control|media player|media hud|openjarvis|open jarvis|new chat|memory vault|tasks|notes|planner|insights|research|telemetry|plugins)$/i;
    if (!explicitPhone && internalScreenGuard.test(candidateApp.trim())) {
      return null;
    }
    // Do not hijack "open YouTube and play ..." / "search youtube ..." queries
    if (/\b(?:and\s+play|play|search|for)\b/i.test(candidateApp)) {
      return null;
    }

    const entity = resolveAppEntity(candidateApp);
    if (entity) {
      return {
        intent: 'OPEN_PHONE_APP',
        rawText: raw,
        normalizedText: norm,
        entity,
        displayName: entity.displayName,
        confidence: explicitPhone ? 0.97 : 0.92,
        explicitPhoneTarget: explicitPhone,
        requiresPhoneBridge: true,
        spokenReply: buildBilingualConfirmation(
          raw,
          `Opening ${entity.displayName}, Sir.`,
          `${entity.displayName} खोल रही हूँ, सर।`,
          uiLanguage
        ),
      };
    }
  }

  return null;
}
