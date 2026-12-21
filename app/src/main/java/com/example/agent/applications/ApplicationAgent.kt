package com.example.agent.applications

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.example.agent.core.AgentExecutionOutcome
import java.net.URLEncoder

data class KnownAppEntry(
    val label: String,
    val packageName: String,
    val searchUrlTemplate: String? = null
)

object ApplicationCatalog {
    val KNOWN_APPS: List<KnownAppEntry> = listOf(
        KnownAppEntry("WhatsApp", "com.whatsapp"),
        KnownAppEntry("WhatsApp Business", "com.whatsapp.w4b"),
        KnownAppEntry("Instagram", "com.instagram.android", "https://www.instagram.com/%s/"),
        KnownAppEntry("Chrome", "com.android.chrome", "https://www.google.com/search?q=%s"),
        KnownAppEntry("YouTube", "com.google.android.youtube", "https://www.youtube.com/results?search_query=%s"),
        KnownAppEntry("Gmail", "com.google.android.gm"),
        KnownAppEntry("Google", "com.google.android.googlequicksearchbox", "https://www.google.com/search?q=%s"),
        KnownAppEntry("Facebook", "com.facebook.katana"),
        KnownAppEntry("X", "com.twitter.android", "https://x.com/search?q=%s"),
        KnownAppEntry("LinkedIn", "com.linkedin.android", "https://www.linkedin.com/search/results/all/?keywords=%s"),
        KnownAppEntry("Amazon", "in.amazon.mShop.android.shopping", "https://www.amazon.in/s?k=%s"),
        KnownAppEntry("Flipkart", "com.flipkart.android", "https://www.flipkart.com/search?q=%s"),
        KnownAppEntry("Spotify", "com.spotify.music", "https://open.spotify.com/search/%s"),
        KnownAppEntry("Netflix", "com.netflix.mediaclient"),
        KnownAppEntry("Wikipedia", "org.wikipedia", "https://en.wikipedia.org/wiki/Special:Search?search=%s"),
        KnownAppEntry("Telegram", "org.telegram.messenger")
    )

    fun findEntry(nameOrPkg: String): KnownAppEntry? {
        val clean = nameOrPkg.trim().lowercase()
        return KNOWN_APPS.find {
            it.label.lowercase() == clean ||
                it.packageName.lowercase() == clean ||
                it.label.lowercase().contains(clean)
        }
    }

    fun packageForName(name: String): String? = findEntry(name)?.packageName
}

/**
 * Reusable ApplicationAgent framework discovering installed apps and launching
 * via official Android intents before falling back to controlled accessibility steps.
 */
class ApplicationAgent(private val context: Context) {

    fun isInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun discoverInstalledKnownApps(): List<KnownAppEntry> =
        ApplicationCatalog.KNOWN_APPS.filter { isInstalled(it.packageName) }

    fun launchApp(appNameOrPackage: String): AgentExecutionOutcome {
        val entry = ApplicationCatalog.findEntry(appNameOrPackage)
        val pkg = entry?.packageName ?: resolveInstalledPackageByLabel(appNameOrPackage)
        val displayLabel = entry?.label ?: appNameOrPackage

        if (pkg == null || !isInstalled(pkg)) {
            return AgentExecutionOutcome(
                ok = false,
                message = "$displayLabel is not installed (or not visible to AM AI via manifest queries) on this device.",
                code = "APP_NOT_INSTALLED"
            )
        }

        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } ?: return AgentExecutionOutcome(
                ok = false,
                message = "$displayLabel has no launchable main activity.",
                code = "NO_LAUNCH_INTENT"
            )
            context.startActivity(launchIntent)
            AgentExecutionOutcome(
                ok = true,
                message = "Opened $displayLabel.",
                targetAppOpened = pkg
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Could not open $displayLabel: ${e.message}",
                code = "LAUNCH_FAILED"
            )
        }
    }

    fun searchInApp(appName: String, query: String): AgentExecutionOutcome {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return launchApp(appName)
        }
        val entry = ApplicationCatalog.findEntry(appName)
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")

        // Prefer YouTube app search intent when installed
        if (entry?.packageName == "com.google.android.youtube" && isInstalled(entry.packageName)) {
            return try {
                val intent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage(entry.packageName)
                    putExtra("query", cleanQuery)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                AgentExecutionOutcome(
                    ok = true,
                    message = "Opened YouTube search for \"$cleanQuery\".",
                    targetAppOpened = entry.packageName
                )
            } catch (_: Exception) {
                openSearchUrl(entry.label, entry.searchUrlTemplate, encoded)
            }
        }

        if (entry?.searchUrlTemplate != null) {
            return openSearchUrl(entry.label, entry.searchUrlTemplate, encoded)
        }

        return launchApp(appName)
    }

    private fun openSearchUrl(label: String, template: String?, encodedQuery: String): AgentExecutionOutcome {
        if (template.isNullOrBlank()) {
            return AgentExecutionOutcome(
                ok = false,
                message = "$label does not expose a direct search intent.",
                code = "SEARCH_UNSUPPORTED"
            )
        }
        val url = String.format(template, encodedQuery)
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AgentExecutionOutcome(
                ok = true,
                message = "Opened $label search for query.",
                targetAppOpened = label
            )
        } catch (e: Exception) {
            AgentExecutionOutcome(
                ok = false,
                message = "Unable to launch $label search: ${e.message}",
                code = "SEARCH_FAILED"
            )
        }
    }

    private fun resolveInstalledPackageByLabel(label: String): String? {
        val clean = label.trim().lowercase()
        if (clean.isBlank()) return null
        return try {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            resolved.firstOrNull {
                it.loadLabel(pm).toString().lowercase().contains(clean) ||
                    it.activityInfo.packageName.lowercase() == clean
            }?.activityInfo?.packageName
        } catch (_: Exception) {
            null
        }
    }
}
