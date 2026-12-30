package com.example.agent.live

import android.content.Context

/**
 * Enforces strict privacy rules before Skydive reads or captures screen images.
 * Blocks screenshots completely across banking/payment/UPI apps, messaging/chat/email apps,
 * password screens, and screens showing OTP, PIN, CVV, card, or identity details.
 */
object SkydivePrivacyGuard {
    private const val PREFS_NAME = "am_skydive_privacy"
    private const val KEY_CONSENT_ACCEPTED = "consent_accepted_v1"

    const val CONSENT_DISCLOSURE_MESSAGE =
        "Skydive reads visible screen text (redacted) to perform steps. Screenshots are automatically skipped on banking, payment, messaging, email, OTP, and password screens. Allow this session?"

    data class ScreenshotPolicyResult(
        val allowed: Boolean,
        val reason: String? = null
    )

    private val BANKING_EXACT_PACKAGES = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp", // BHIM
        "com.dreamplug.androidapp", // CRED
        "com.mobikwik_new",
        "com.freecharge.android",
        "com.paypal.android.p2pmobile",
        "com.venmo",
        "com.squareup.cash",
        "com.stripe.android.dashboard",
        "com.chase.sig.android",
        "com.infonow.bofa",
        "com.wf.wellsfargomobile",
        "com.citi.citimobile",
        "com.sbi.lotusintouch",
        "com.sbi.sbifreedomplus",
        "com.snapwork.hdfc",
        "com.csam.icici.bank.imobile",
        "com.axis.mobile",
        "com.msf.kbank.mobile",
        "com.kotak.mobile",
        "com.naviapp",
        "com.bajajfinserv.bfdl",
        "com.razorpay.payments.app",
        "in.amazon.mshop.android.shopping" // Contains Amazon Pay / UPI checkout flows
    )

    private val MESSAGING_EXACT_PACKAGES = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.plus",
        "org.thoughtcrime.securesms", // Signal
        "com.instagram.android",
        "com.facebook.orca", // Messenger
        "com.snapchat.android",
        "com.discord",
        "com.slack",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.google.android.gm", // Gmail
        "com.microsoft.office.outlook",
        "com.yahoo.mobile.client.android.mail",
        "ch.protonmail.android",
        "com.viber.voip",
        "jp.naver.line.android",
        "com.microsoft.teams"
    )

    private val BANKING_PACKAGE_REGEX = Regex(
        "(?i)(?:^|\\.)(bank|banking|netbank|upi|bhim|pay|paytm|phonepe|gpay|wallet|finance|finserv|icici|hdfc|sbi|kotak|axis|citibank|chase|wellsfargo|paypal|venmo|cashapp|cred|razorpay|stripe)(?:\\.|$)|banking|netbank|wallet|paytm|phonepe|gpay|razorpay|paypal|venmo|cashapp"
    )

    private val MESSAGING_PACKAGE_REGEX = Regex(
        "(?i)(?:^|\\.)(whatsapp|telegram|signal|messenger|messaging|messages|sms|mms|chat|gmail|outlook|protonmail|mail|discord|slack|viber|snapchat)(?:\\.|$)"
    )

    private val AUTH_OR_VAULT_REGEX = Regex(
        "(?i)(?:^|\\.)(auth|authenticator|password|vault|keypass|keepass|bitwarden|1password|lastpass|dashlane)(?:\\.|$)|authenticator|bitwarden|1password|keypass|keepass|lastpass|dashlane"
    )

    private val SENSITIVE_CONTENT_REGEX = Regex(
        "(?i)\\b(otp|one[\\s-]?time\\s+password|verification\\s+code|2fa|two[\\s-]?factor|passcode|password|enter\\s+pin|upi\\s+pin|atm\\s+pin|mpin|cvv|cvc|card\\s+number|debit\\s+card|credit\\s+card|expiry\\s+date|net\\s*banking|account\\s+number|routing\\s+number|ifsc|aadhaar|pan\\s+card|bank\\s+transfer|make\\s+payment|pay\\s+now|checkout|total\\s+payable|upi\\s+id)\\b|ओटीपी|पासवर्ड|पिन|भुगतान|बैंक\\s+खाता|क्रेडिट\\s+कार्ड|डेबिट\\s+कार्ड"
    )

    /** Single shared check used by both Skydive and LiveFrameStreamer. */
    fun isSensitivePackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return false
        return pkg in BANKING_EXACT_PACKAGES ||
            BANKING_PACKAGE_REGEX.containsMatchIn(pkg) ||
            pkg in MESSAGING_EXACT_PACKAGES ||
            MESSAGING_PACKAGE_REGEX.containsMatchIn(pkg) ||
            AUTH_OR_VAULT_REGEX.containsMatchIn(pkg)
    }

    fun isSensitiveText(screenText: String): Boolean =
        screenText.isNotBlank() && SENSITIVE_CONTENT_REGEX.containsMatchIn(screenText)

    fun evaluateScreenshotPolicy(
        packageName: String,
        screenText: String,
        hasPasswordNode: Boolean
    ): ScreenshotPolicyResult {
        if (hasPasswordNode) {
            return ScreenshotPolicyResult(false, "password field visible")
        }
        val pkg = packageName.trim().lowercase()
        if (pkg.isNotEmpty()) {
            if (pkg in BANKING_EXACT_PACKAGES || BANKING_PACKAGE_REGEX.containsMatchIn(pkg)) {
                return ScreenshotPolicyResult(false, "banking or payment app")
            }
            if (pkg in MESSAGING_EXACT_PACKAGES || MESSAGING_PACKAGE_REGEX.containsMatchIn(pkg)) {
                return ScreenshotPolicyResult(false, "messaging or email app")
            }
            if (AUTH_OR_VAULT_REGEX.containsMatchIn(pkg)) {
                return ScreenshotPolicyResult(false, "authenticator or password manager app")
            }
        }
        if (SENSITIVE_CONTENT_REGEX.containsMatchIn(screenText)) {
            return ScreenshotPolicyResult(false, "sensitive OTP, PIN, or payment content")
        }
        return ScreenshotPolicyResult(true, null)
    }

    fun isConsentAccepted(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CONSENT_ACCEPTED, false)
    }

    fun setConsentAccepted(context: Context, accepted: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONSENT_ACCEPTED, accepted)
            .apply()
    }
}
