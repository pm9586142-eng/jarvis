package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.security.SecurityAuditModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityPinPersistenceTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("am_ai_security_vault", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `pin hash and protection survive module recreation`() {
        val first = SecurityAuditModule(context)
        assertFalse(first.isPinProtected.value)
        assertTrue(first.verifyPin("")) // disabled by default

        first.setPin("4829")
        assertTrue(first.isPinProtected.value)
        assertTrue(first.verifyPin("4829"))
        assertFalse(first.verifyPin("1234"))

        // Simulate app process restart with a brand new instance
        val restarted = SecurityAuditModule(context)
        assertTrue(restarted.isPinProtected.value)
        assertTrue(restarted.verifyPin("4829"))
        assertFalse(restarted.verifyPin("9999"))
    }

    @Test
    fun `weak repeating pins are rejected and clearPin resets protection`() {
        val module = SecurityAuditModule(context)
        module.setPin("1111")
        assertFalse(module.isPinProtected.value)

        module.setPin("7392")
        assertTrue(module.isPinProtected.value)

        module.clearPin()
        val restarted = SecurityAuditModule(context)
        assertFalse(restarted.isPinProtected.value)
        assertTrue(restarted.verifyPin("anything"))
    }

    @Test
    fun `emergency lockdown state persists across restart`() {
        val first = SecurityAuditModule(context)
        assertEquals(5, first.securityReport.value.defconLevel)

        first.toggleEmergencyLockdown()
        assertTrue(first.isLockdownActive.value)

        val restarted = SecurityAuditModule(context)
        assertTrue(restarted.isLockdownActive.value)
        assertEquals(1, restarted.securityReport.value.defconLevel)
    }
}
