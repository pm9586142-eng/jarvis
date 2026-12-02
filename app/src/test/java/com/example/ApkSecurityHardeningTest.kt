package com.example

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.openjarvis.OpenJarvisRepository
import com.example.phone.PhonePermissionManager
import com.example.security.NetworkPolicyGuard
import com.example.security.SecurityAuditModule
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApkSecurityHardeningTest {

    @Test
    fun networkPolicyGuard_enforcesTlsOnPublicHostsAndAllowsPrivateLan() {
        assertTrue(NetworkPolicyGuard.validateRawUrl("https://jarvis-gray-three-59.vercel.app").first)
        assertTrue(NetworkPolicyGuard.validateRawUrl("http://192.168.1.25:8787/api/health").first)
        assertTrue(NetworkPolicyGuard.validateRawUrl("http://10.0.0.12:8100/health").first)
        assertTrue(NetworkPolicyGuard.validateRawUrl("http://172.16.4.8:8787/api/health").first)
        assertTrue(NetworkPolicyGuard.validateRawUrl("http://am-ai.local:8787").first)
        assertTrue(NetworkPolicyGuard.validateRawUrl("http://127.0.0.1:8080").first)

        assertFalse(NetworkPolicyGuard.validateRawUrl("http://example.com/api").first)
        assertFalse(NetworkPolicyGuard.validateRawUrl("http://jarvis-gray-three-59.vercel.app/api").first)
        assertFalse(NetworkPolicyGuard.validateRawUrl("http://169.254.169.254/latest/meta-data").first)
        assertFalse(NetworkPolicyGuard.validateRawUrl("https://metadata.google.internal").first)
        assertFalse(NetworkPolicyGuard.validateRawUrl("file:///etc/passwd").first)

        assertTrue(OpenJarvisRepository.validateRemoteUrl("http://192.168.1.10:8100").first)
        assertFalse(OpenJarvisRepository.validateRemoteUrl("http://public-attacker.example.com:8100").first)
    }

    @Test
    fun okHttpInterceptor_blocksCleartextPublicHttpBeforeConnecting() {
        val guardedClient = OkHttpClient.Builder()
            .addInterceptor(NetworkPolicyGuard.interceptor)
            .build()

        val blockedReq = Request.Builder()
            .url("http://unencrypted.example.com/test")
            .build()

        var thrown: IOException? = null
        try {
            guardedClient.newCall(blockedReq).execute().close()
        } catch (e: IOException) {
            thrown = e
        }
        assertTrue("Expected NetworkPolicyGuard to throw IOException on public HTTP", thrown != null)
    }

    @Test
    fun manifest_removesSendSmsDisablesBackupAndPreservesLegitimatePermissions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        @Suppress("DEPRECATION")
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()

        assertFalse("Unused SEND_SMS permission must be removed", perms.contains(Manifest.permission.SEND_SMS))
        assertTrue(perms.contains(Manifest.permission.INTERNET))
        assertTrue(perms.contains(Manifest.permission.RECORD_AUDIO))
        assertTrue(perms.contains(Manifest.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION))
        assertTrue(perms.contains(Manifest.permission.BLUETOOTH_CONNECT))

        val allowBackupEnabled = (context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("android:allowBackup must be disabled", allowBackupEnabled)

        val status = PhonePermissionManager.getStatus(context)
        assertTrue("SMS chooser uses permissionless ACTION_SENDTO", status.sms)
    }

    @Test
    fun securityAuditModule_hasNoDefaultHardcodedPinAndHashesConfiguredPin() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audit = SecurityAuditModule(context)
        audit.setPinProtection(true)
        assertFalse("Default PIN '1000' must never authenticate", audit.verifyPin("1000"))

        audit.setPin("4829")
        assertTrue(audit.verifyPin("4829"))
        assertFalse(audit.verifyPin("1000"))
        assertFalse(audit.verifyPin("0000"))
    }
}
