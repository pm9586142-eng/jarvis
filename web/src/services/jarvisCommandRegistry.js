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

  // 7. Open / Launch Phone App (English + Hindi/Hinglish)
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
      /^(?:security|brain center|multi ai|control center|media control|media player|media hud|openjarvis|open jarvis|new chat|memory vault|tasks|notes|planner|insights|research|telemetry|plugins|ultron)$/i;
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
