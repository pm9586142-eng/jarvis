package com.example

import com.example.messaging.MessagingPublicProfile
import com.example.messaging.MessagingRepository
import com.example.messaging.MessagingThemePreference
import com.example.messaging.MessagingVoiceIntent
import com.example.messaging.PhoneNumberUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagingModuleTest {

    @Test
    fun normalizePhoneToE164_handlesLocalAndInternationalFormats() {
        assertEquals("+919876543210", PhoneNumberUtils.normalizePhoneToE164("9876543210", "+91"))
        assertEquals("+919876543210", PhoneNumberUtils.normalizePhoneToE164("09876543210", "+91"))
        assertEquals("+14155552671", PhoneNumberUtils.normalizePhoneToE164("+1 (415) 555-2671", "+91"))
        assertEquals("+447911123456", PhoneNumberUtils.normalizePhoneToE164("00447911123456", "+91"))
        assertEquals("", PhoneNumberUtils.normalizePhoneToE164("   ", "+91"))
    }

    @Test
    fun isValidE164PhoneNumber_validatesStrictRange() {
        assertTrue(PhoneNumberUtils.isValidE164PhoneNumber("+919876543210"))
        assertTrue(PhoneNumberUtils.isValidE164PhoneNumber("+14155552671"))
        assertFalse(PhoneNumberUtils.isValidE164PhoneNumber("9876543210"))
        assertFalse(PhoneNumberUtils.isValidE164PhoneNumber("+0123456789"))
        assertFalse(PhoneNumberUtils.isValidE164PhoneNumber("+123"))
        assertFalse(PhoneNumberUtils.isValidE164PhoneNumber("+1234567890123456"))
    }

    @Test
    fun maskEmailAddress_masksLocalPartWhilePreservingDomain() {
        assertEquals("ra•••@gmail.com", PhoneNumberUtils.maskEmailAddress("rahul@gmail.com"))
        assertEquals("a•••@am.ai", PhoneNumberUtils.maskEmailAddress("A@AM.AI"))
        assertEquals("", PhoneNumberUtils.maskEmailAddress(""))
    }

    @Test
    fun formatFileSize_andCallDuration_formatCleanly() {
        assertEquals("420 B", PhoneNumberUtils.formatFileSize(420L))
        assertEquals("512 KB", PhoneNumberUtils.formatFileSize(512L * 1024L))
        assertEquals("1.8 MB", PhoneNumberUtils.formatFileSize((1.8 * 1024 * 1024).toLong()))
        assertEquals("00:12", PhoneNumberUtils.formatCallDuration(12L))
        assertEquals("03:05", PhoneNumberUtils.formatCallDuration(185L))
        assertEquals("3 min", PhoneNumberUtils.formatCompactCallDuration(185L))
    }

    @Test
    fun messagingThemePreference_andMimeAllowlist_enforceValidValues() {
        assertEquals(MessagingThemePreference.DARK, MessagingThemePreference.fromString("dark"))
        assertEquals(MessagingThemePreference.LIGHT, MessagingThemePreference.fromString("LIGHT"))
        assertEquals(MessagingThemePreference.SYSTEM, MessagingThemePreference.fromString(null))

        assertTrue(MessagingRepository.isAllowedAttachmentMime("image/png"))
        assertTrue(MessagingRepository.isAllowedAttachmentMime("application/pdf"))
        assertTrue(MessagingRepository.isAllowedAttachmentMime("audio/mp4"))
        assertTrue(MessagingRepository.isAllowedAttachmentMime("video/mp4"))
        assertFalse(MessagingRepository.isAllowedAttachmentMime("application/x-msdownload"))
        assertFalse(MessagingRepository.isAllowedAttachmentMime(""))
    }

    @Test
    fun buildDirectConversationId_isOrderIndependentAndSanitized() {
        val id1 = PhoneNumberUtils.buildDirectConversationId("uidAlpha", "uidBeta")
        val id2 = PhoneNumberUtils.buildDirectConversationId("uidBeta", "uidAlpha")
        assertEquals("dm_uidAlpha_uidBeta", id1)
        assertEquals(id1, id2)
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildDirectConversationId_rejectsSameUid() {
        PhoneNumberUtils.buildDirectConversationId("sameUid", "sameUid")
    }

    @Test
    fun sha256Hex_producesDeterministicDigest() {
        val a = PhoneNumberUtils.sha256Hex("+919876543210")
        val b = PhoneNumberUtils.sha256Hex(" +919876543210 ")
        val c = PhoneNumberUtils.sha256Hex("+14155552671")
        assertEquals(64, a.length)
        assertEquals(a, b)
        assertNotEquals(a, c)
    }

    @Test
    fun isProfileEffectivelyOnline_respectsHeartbeatWindowAndPrivacy() {
        val now = 1_700_000_000_000L
        val freshOnline = MessagingPublicProfile(
            uid = "u1",
            online = true,
            lastHeartbeatAtMillis = now - 30_000L,
            showOnlineStatus = true
        )
        assertTrue(PhoneNumberUtils.isProfileEffectivelyOnline(freshOnline, now))

        val staleOnline = freshOnline.copy(
            lastHeartbeatAtMillis = now - (PhoneNumberUtils.PRESENCE_STALE_THRESHOLD_MS + 1_000L)
        )
        assertFalse(PhoneNumberUtils.isProfileEffectivelyOnline(staleOnline, now))

        val hiddenOnline = freshOnline.copy(showOnlineStatus = false)
        assertFalse(PhoneNumberUtils.isProfileEffectivelyOnline(hiddenOnline, now))
        assertEquals("Last seen private", PhoneNumberUtils.formatLastSeenLabel(hiddenOnline, now))
        assertEquals("Online", PhoneNumberUtils.formatLastSeenLabel(freshOnline, now))

        val recentOffline = freshOnline.copy(
            online = false,
            lastSeenAtMillis = now - (5 * 60_000L)
        )
        assertEquals("Last seen 5m ago", PhoneNumberUtils.formatLastSeenLabel(recentOffline, now))
    }

    @Test
    fun parseMessagingVoiceIntent_parsesAllCoreVoiceCommands() {
        assertEquals(
            MessagingVoiceIntent.OpenMessages,
            PhoneNumberUtils.parseMessagingVoiceIntent("Open my messages.")
        )
        assertEquals(
            MessagingVoiceIntent.ReadUnreadMessages,
            PhoneNumberUtils.parseMessagingVoiceIntent("Read my unread messages.")
        )
        assertEquals(
            MessagingVoiceIntent.StartChatWithPhone("+91 98765 43210"),
            PhoneNumberUtils.parseMessagingVoiceIntent("Start a chat with +91 98765 43210")
        )
        assertEquals(
            MessagingVoiceIntent.SendMessageToUser("Priya Sharma", "Dinner is ready"),
            PhoneNumberUtils.parseMessagingVoiceIntent("Send a message to Priya Sharma saying Dinner is ready")
        )
        assertEquals(
            MessagingVoiceIntent.OpenMessagesTarget("Rahul"),
            PhoneNumberUtils.parseMessagingVoiceIntent("Send message to Rahul")
        )
        assertEquals(
            MessagingVoiceIntent.OpenMessages,
            PhoneNumberUtils.parseMessagingVoiceIntent("Send a message to this AM AI user")
        )
        assertNull(PhoneNumberUtils.parseMessagingVoiceIntent("Turn on the flashlight"))
    }
}
