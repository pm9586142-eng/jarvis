package com.example.security

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException

/**
 * Runtime network transport policy guard applied across all OkHttpClient instances.
 * - Enforces HTTPS for all public/internet endpoints.
 * - Permits HTTP strictly for local loopback, mDNS `.local`, and RFC1918 private Wi-Fi LAN ranges.
 * - Blocks link-local / cloud metadata endpoints (169.254.0.0/16, metadata.google.internal, 0.0.0.0).
 */
object NetworkPolicyGuard {

    fun isBlockedMetadataHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (h.isEmpty()) return true
        return h == "0.0.0.0" ||
            h == "::" ||
            h == "metadata.google.internal" ||
            h == "metadata" ||
            h.startsWith("169.254.") ||
            h.startsWith("fe80:")
    }

    fun isPrivateLanOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (h.isEmpty() || isBlockedMetadataHost(h)) return false
        if (h == "localhost" || h == "127.0.0.1" || h == "::1" || h.endsWith(".local")) {
            return true
        }
        val parts = h.split('.')
        if (parts.size == 4) {
            val octets = parts.map { it.toIntOrNull() }
            if (octets.all { it != null && it in 0..255 }) {
                val a = octets[0]!!
                val b = octets[1]!!
                if (a == 10) return true
                if (a == 192 && b == 168) return true
                if (a == 172 && b in 16..31) return true
            }
        }
        return false
    }

    fun validateUrl(url: HttpUrl): Pair<Boolean, String> {
        val scheme = url.scheme.lowercase()
        val host = url.host.lowercase()
        if (isBlockedMetadataHost(host)) {
            return false to "Blocked unsafe link-local or metadata host ($host)."
        }
        return when (scheme) {
            "https" -> true to ""
            "http" -> {
                if (isPrivateLanOrLocalHost(host)) {
                    true to ""
                } else {
                    false to "Cleartext HTTP is blocked for external host ($host). Use HTTPS."
                }
            }
            else -> false to "Unsupported URL scheme ($scheme)."
        }
    }

    fun validateRawUrl(rawUrl: String): Pair<Boolean, String> {
        val trimmed = rawUrl.trim()
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return false to "Invalid URL format."
        return validateUrl(parsed)
    }

    val interceptor: Interceptor = Interceptor { chain ->
        val request = chain.request()
        val (allowed, reason) = validateUrl(request.url)
        if (!allowed) {
            throw IOException("NetworkPolicyGuard blocked request: $reason")
        }
        chain.proceed(request)
    }

    fun OkHttpClient.Builder.withNetworkPolicyGuard(): OkHttpClient.Builder =
        addInterceptor(interceptor)

    fun isAllowedWebViewUrl(rawUrl: String?, allowedPrimaryHost: String?): Boolean {
        val cleaned = rawUrl?.trim().orEmpty()
        val parsed = cleaned.toHttpUrlOrNull() ?: return false
        val (transportOk, _) = validateUrl(parsed)
        if (!transportOk) return false
        val reqHost = parsed.host.lowercase()
        val primary = allowedPrimaryHost?.trim()?.lowercase().orEmpty()
        return primary.isNotBlank() && reqHost == primary
    }
}
