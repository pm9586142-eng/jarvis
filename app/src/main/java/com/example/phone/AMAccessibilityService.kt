package com.example.phone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.agent.observation.RawScreenNode
import com.example.agent.observation.ScreenBounds
import com.example.agent.observation.ScreenContext
import com.example.agent.observation.ScreenUnderstandingEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

data class AccessibilityActionResult(
    val ok: Boolean,
    val message: String,
    val ambiguousMatches: List<String> = emptyList()
)

/**
 * User-authorized Accessibility Service powering voice commands, screen navigation,
 * element clicking, scrolling, text entry, and global actions.
 */
class AMAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    private var lastEventTickMs = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val now = System.currentTimeMillis()
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.className?.toString()?.takeIf { it.isNotBlank() }?.let { cls ->
                _activeActivity.value = cls
            }
        }
        if (now - lastEventTickMs >= 200L) {
            lastEventTickMs = now
            _latestScreenEvent.value = now
            event?.packageName?.toString()?.let { pkg ->
                _activePackage.value = pkg
            }
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instanceRef = null
        return super.onUnbind(intent)
    }

    fun performBackAction(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun performHomeAction(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun performRecentsAction(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openNotificationPanel(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun clickElementByTextOrLabel(targetText: String): AccessibilityActionResult {
        val root = rootInActiveWindow ?: return AccessibilityActionResult(
            false,
            "Cannot access current screen content. Ensure screen is unlocked."
        )

        val cleanTarget = targetText.trim().lowercase()
        val matchingNodes = mutableListOf<AccessibilityNodeInfo>()
        findMatchingNodes(root, cleanTarget, matchingNodes)

        if (matchingNodes.isEmpty()) {
            val nativeMatches = root.findAccessibilityNodeInfosByText(targetText)
            for (node in nativeMatches) {
                if (node !in matchingNodes) matchingNodes.add(node)
            }
        }

        if (matchingNodes.isEmpty()) {
            return AccessibilityActionResult(
                false,
                "Could not find any element matching \"$targetText\" on current screen."
            )
        }

        if (matchingNodes.size > 1) {
            val exactMatches = matchingNodes.filter { node ->
                val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
                val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
                text == cleanTarget || desc == cleanTarget
            }
            if (exactMatches.size == 1) {
                matchingNodes.clear()
                matchingNodes.add(exactMatches.first())
            } else {
                val labels = matchingNodes.mapNotNull { it.text?.toString() ?: it.contentDescription?.toString() }.distinct()
                if (labels.size > 1) {
                    return AccessibilityActionResult(
                        false,
                        "Found multiple matches for \"$targetText\": ${labels.joinToString(", ")}. Please specify which one to click.",
                        ambiguousMatches = labels
                    )
                }
            }
        }

        for (node in matchingNodes) {
            var curr: AccessibilityNodeInfo? = node
            while (curr != null) {
                if (curr.isClickable) {
                    val clicked = curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    if (clicked) {
                        val label = curr.text?.toString() ?: curr.contentDescription?.toString() ?: targetText
                        return AccessibilityActionResult(true, "Clicked \"$label\".")
                    }
                }
                curr = curr.parent
            }
        }

        val directClick = matchingNodes.first().performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return if (directClick) {
            AccessibilityActionResult(true, "Clicked \"$targetText\".")
        } else {
            AccessibilityActionResult(false, "Found \"$targetText\", but could not trigger click action.")
        }
    }

    fun inputText(text: String): AccessibilityActionResult {
        val root = rootInActiveWindow ?: return AccessibilityActionResult(false, "No active screen window.")
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(root)

        if (focused == null) {
            return AccessibilityActionResult(false, "No active text input field found on screen to type into.")
        }

        // Ensure dynamic/WebView/Compose inputs hold input focus before ACTION_SET_TEXT
        runCatching {
            if (!focused.isFocused) {
                focused.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                if (focused.isClickable) {
                    focused.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
            }
        }

        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val set = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
        return if (set) {
            AccessibilityActionResult(true, "Entered text into active field.")
        } else {
            AccessibilityActionResult(false, "Failed to enter text into current field.")
        }
    }

    fun scroll(direction: String): AccessibilityActionResult {
        val root = rootInActiveWindow ?: return AccessibilityActionResult(false, "No active screen window.")
        val scrollable = findFirstScrollable(root) ?: return AccessibilityActionResult(
            false,
            "No scrollable container found on current screen."
        )

        val action = if (direction.equals("up", ignoreCase = true) || direction.equals("backward", ignoreCase = true)) {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }

        val ok = scrollable.performAction(action)
        return if (ok) {
            AccessibilityActionResult(true, "Scrolled $direction.")
        } else {
            AccessibilityActionResult(false, "Unable to scroll $direction on this screen.")
        }
    }

    fun swipe(direction: String): AccessibilityActionResult {
        val dm = resources.displayMetrics
        val width = dm.widthPixels.toFloat()
        val height = dm.heightPixels.toFloat()

        val startX: Float
        val startY: Float
        val endX: Float
        val endY: Float

        when (direction.lowercase()) {
            "left" -> {
                startX = width * 0.8f; endX = width * 0.2f
                startY = height * 0.5f; endY = height * 0.5f
            }
            "right" -> {
                startX = width * 0.2f; endX = width * 0.8f
                startY = height * 0.5f; endY = height * 0.5f
            }
            "up" -> {
                startX = width * 0.5f; endX = width * 0.5f
                startY = height * 0.8f; endY = height * 0.2f
            }
            "down" -> {
                startX = width * 0.5f; endX = width * 0.5f
                startY = height * 0.2f; endY = height * 0.8f
            }
            else -> return AccessibilityActionResult(false, "Unsupported swipe direction: $direction")
        }

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 300)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)

        return if (dispatched) {
            AccessibilityActionResult(true, "Swiped $direction.")
        } else {
            AccessibilityActionResult(false, "Failed to dispatch swipe gesture.")
        }
    }

    fun realDisplayMetricsInfo(): com.example.agent.live.SkydiveCoordinateMapper.DisplayMetricsInfo {
        val wm = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val metrics = wm.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.statusBars() or
                    android.view.WindowInsets.Type.navigationBars() or
                    android.view.WindowInsets.Type.displayCutout()
            )
            com.example.agent.live.SkydiveCoordinateMapper.DisplayMetricsInfo(
                widthPx = bounds.width().coerceAtLeast(1),
                heightPx = bounds.height().coerceAtLeast(1),
                insetLeftPx = insets.left,
                insetTopPx = insets.top,
                insetRightPx = insets.right,
                insetBottomPx = insets.bottom
            )
        } else {
            val outMetrics = android.util.DisplayMetrics()
            val dm = getSystemService(android.hardware.display.DisplayManager::class.java)
            @Suppress("DEPRECATION")
            val realAvailable = runCatching {
                dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.getRealMetrics(outMetrics)
                outMetrics.widthPixels > 0 && outMetrics.heightPixels > 0
            }.getOrDefault(false)
            val fallback = resources.displayMetrics
            com.example.agent.live.SkydiveCoordinateMapper.DisplayMetricsInfo(
                widthPx = if (realAvailable) outMetrics.widthPixels else fallback.widthPixels.coerceAtLeast(1),
                heightPx = if (realAvailable) outMetrics.heightPixels else fallback.heightPixels.coerceAtLeast(1)
            )
        }
    }

    fun tapAtScreenPx(xPx: Float, yPx: Float): AccessibilityActionResult {
        val info = realDisplayMetricsInfo()
        val safeX = xPx.coerceIn(
            info.insetLeftPx.toFloat().coerceAtMost((info.widthPx - 1).coerceAtLeast(0).toFloat()),
            (info.widthPx - info.insetRightPx - 1).coerceAtLeast(info.insetLeftPx).toFloat()
        )
        val safeY = yPx.coerceIn(
            info.insetTopPx.toFloat().coerceAtMost((info.heightPx - 1).coerceAtLeast(0).toFloat()),
            (info.heightPx - info.insetBottomPx - 1).coerceAtLeast(info.insetTopPx).toFloat()
        )
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)
        return if (dispatched) {
            AccessibilityActionResult(true, "Tapped screen at ${safeX.toInt()}, ${safeY.toInt()}.")
        } else {
            AccessibilityActionResult(false, "Failed to dispatch tap gesture at screen coordinates.")
        }
    }

    fun tapAtNormalized(xRatio: Float, yRatio: Float): AccessibilityActionResult {
        val info = realDisplayMetricsInfo()
        val clampedX = xRatio.coerceIn(0.02f, 0.98f)
        val clampedY = yRatio.coerceIn(0.02f, 0.98f)
        val pt = com.example.agent.live.SkydiveCoordinateMapper.denormalizeToSafeScreen(
            xRatio = clampedX,
            yRatio = clampedY,
            display = info
        )

        val path = Path().apply { moveTo(pt.xPx, pt.yPx) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)

        return if (dispatched) {
            AccessibilityActionResult(
                true,
                "Tapped screen at ${(clampedX * 100).toInt()}%, ${(clampedY * 100).toInt()}%."
            )
        } else {
            AccessibilityActionResult(false, "Failed to dispatch tap gesture at screen coordinates.")
        }
    }

    fun swipeNormalized(
        x1Ratio: Float,
        y1Ratio: Float,
        x2Ratio: Float,
        y2Ratio: Float,
        durationMs: Long = 260L
    ): AccessibilityActionResult {
        val info = realDisplayMetricsInfo()
        val start = com.example.agent.live.SkydiveCoordinateMapper.denormalizeToSafeScreen(
            xRatio = x1Ratio,
            yRatio = y1Ratio,
            display = info
        )
        val end = com.example.agent.live.SkydiveCoordinateMapper.denormalizeToSafeScreen(
            xRatio = x2Ratio,
            yRatio = y2Ratio,
            display = info
        )

        val path = Path().apply {
            moveTo(start.xPx, start.yPx)
            lineTo(end.xPx, end.yPx)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(120L, 650L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)

        return if (dispatched) {
            AccessibilityActionResult(true, "Executed remote screen swipe gesture.")
        } else {
            AccessibilityActionResult(false, "Failed to dispatch swipe gesture.")
        }
    }

    fun captureScreenSnapshot(): ScreenContext? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString().orEmpty().ifBlank { _activePackage.value }
        val appLabel = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.').ifBlank { "Active App" }
        }
        val nodes = mutableListOf<RawScreenNode>()
        collectRawNodes(root, nodes, limit = 180, depth = 0, maxDepth = 18)
        val hasPassword = nodes.any { it.isPassword }
        runCatching {
            com.example.agent.observation.LiveFrameStreamer.updateActivePackageSensitivity(pkg, hasPassword)
        }
        val dm = resources.displayMetrics
        return ScreenUnderstandingEngine.buildContext(
            packageName = pkg,
            appLabel = appLabel,
            activityName = _activeActivity.value,
            rawNodes = nodes,
            screenWidthPx = dm.widthPixels,
            screenHeightPx = dm.heightPixels,
            source = "accessibility"
        )
    }

    /**
     * Captures a single display screenshot (API 30+) using AccessibilityService.takeScreenshot
     * for consent-gated on-device ML Kit OCR. Never stores screenshots to disk or network.
     */
    fun captureScreenshotBitmap(onResult: (Result<Bitmap>) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onResult(
                Result.failure(
                    UnsupportedOperationException(
                        "Screen OCR screenshot capture requires Android 11 (API 30) or higher. Using Accessibility tree text instead."
                    )
                )
            )
            return
        }
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        val colorSpace = screenshot.colorSpace
                        try {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                            if (hwBitmap == null) {
                                onResult(Result.failure(IllegalStateException("Failed to wrap screenshot buffer.")))
                                return
                            }
                            val softwareCopy = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()
                            if (softwareCopy == null) {
                                onResult(Result.failure(IllegalStateException("Failed to convert screenshot for OCR.")))
                            } else {
                                onResult(Result.success(softwareCopy))
                            }
                        } catch (e: Exception) {
                            onResult(Result.failure(e))
                        } finally {
                            buffer.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        onResult(
                            Result.failure(
                                IllegalStateException("Screenshot capture failed (code $errorCode). Ensure screen is unlocked and not FLAG_SECURE.")
                            )
                        )
                    }
                }
            )
        } catch (e: Exception) {
            onResult(Result.failure(e))
        }
    }

    fun longPressElementByText(targetText: String): AccessibilityActionResult {
        val root = rootInActiveWindow ?: return AccessibilityActionResult(false, "No active screen window.")
        val clean = targetText.trim().lowercase()
        val matches = mutableListOf<AccessibilityNodeInfo>()
        findMatchingNodes(root, clean, matches)
        if (matches.isEmpty()) {
            return AccessibilityActionResult(false, "Could not find \"$targetText\" to long-press.")
        }
        val node = matches.first()
        var curr: AccessibilityNodeInfo? = node
        while (curr != null) {
            if (curr.isLongClickable) {
                val ok = curr.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
                if (ok) return AccessibilityActionResult(true, "Long-pressed \"$targetText\".")
            }
            curr = curr.parent
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() <= 0 || rect.height() <= 0) {
            return AccessibilityActionResult(false, "Element \"$targetText\" has no valid screen bounds for long-press.")
        }
        val path = Path().apply { moveTo(rect.exactCenterX(), rect.exactCenterY()) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 650L)
        val dispatched = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        return if (dispatched) {
            AccessibilityActionResult(true, "Dispatched long-press on \"$targetText\".")
        } else {
            AccessibilityActionResult(false, "Failed to dispatch long-press gesture on \"$targetText\".")
        }
    }

    fun copyFocusedText(): AccessibilityActionResult {
        val root = rootInActiveWindow ?: return AccessibilityActionResult(false, "No active screen window.")
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.performAction(AccessibilityNodeInfo.ACTION_COPY)) {
            return AccessibilityActionResult(true, "Copied focused field text to clipboard.")
        }
        return AccessibilityActionResult(false, "No copyable focused text found on screen.")
    }

    fun pasteIntoFocused(): AccessibilityActionResult {
        val root = rootInActiveWindow ?: return AccessibilityActionResult(false, "No active screen window.")
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
            ?: return AccessibilityActionResult(false, "No editable input field found to paste into.")
        return if (focused.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
            AccessibilityActionResult(true, "Pasted clipboard text into input field.")
        } else {
            AccessibilityActionResult(false, "Target field did not accept paste action.")
        }
    }

    private fun collectRawNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<RawScreenNode>,
        limit: Int,
        depth: Int = 0,
        maxDepth: Int = 18
    ) {
        if (out.size >= limit || depth > maxDepth) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        out.add(
            RawScreenNode(
                text = node.text?.toString().orEmpty(),
                contentDescription = node.contentDescription?.toString().orEmpty(),
                className = node.className?.toString().orEmpty(),
                viewId = node.viewIdResourceName.orEmpty(),
                bounds = ScreenBounds(rect.left, rect.top, rect.right, rect.bottom),
                isClickable = node.isClickable,
                isEditable = node.isEditable,
                isScrollable = node.isScrollable,
                isPassword = node.isPassword
            )
        )
        for (i in 0 until node.childCount) {
            if (out.size >= limit) break
            val child = node.getChild(i) ?: continue
            collectRawNodes(child, out, limit, depth + 1, maxDepth)
        }
    }

    private fun findMatchingNodes(
        node: AccessibilityNodeInfo,
        cleanTarget: String,
        results: MutableList<AccessibilityNodeInfo>,
        depth: Int = 0,
        visited: IntArray = intArrayOf(0),
        maxVisited: Int = 400,
        maxDepth: Int = 18
    ) {
        if (depth > maxDepth || visited[0] >= maxVisited) return
        visited[0]++
        val text = node.text?.toString()?.lowercase()
        val desc = node.contentDescription?.toString()?.lowercase()
        if ((text != null && text.contains(cleanTarget)) || (desc != null && desc.contains(cleanTarget))) {
            results.add(node)
        }
        for (i in 0 until node.childCount) {
            if (visited[0] >= maxVisited) break
            val child = node.getChild(i) ?: continue
            findMatchingNodes(child, cleanTarget, results, depth + 1, visited, maxVisited, maxDepth)
        }
    }

    private fun findFirstScrollable(
        node: AccessibilityNodeInfo,
        depth: Int = 0,
        visited: IntArray = intArrayOf(0),
        maxVisited: Int = 350,
        maxDepth: Int = 18
    ): AccessibilityNodeInfo? {
        if (depth > maxDepth || visited[0] >= maxVisited) return null
        visited[0]++
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            if (visited[0] >= maxVisited) break
            val child = node.getChild(i) ?: continue
            val found = findFirstScrollable(child, depth + 1, visited, maxVisited, maxDepth)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditable(
        node: AccessibilityNodeInfo,
        depth: Int = 0,
        visited: IntArray = intArrayOf(0),
        maxVisited: Int = 350,
        maxDepth: Int = 18
    ): AccessibilityNodeInfo? {
        if (depth > maxDepth || visited[0] >= maxVisited) return null
        visited[0]++
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            if (visited[0] >= maxVisited) break
            val child = node.getChild(i) ?: continue
            val found = findFirstEditable(child, depth + 1, visited, maxVisited, maxDepth)
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<AMAccessibilityService>? = null

        private val _latestScreenEvent = MutableStateFlow(0L)
        val latestScreenEvent: StateFlow<Long> = _latestScreenEvent.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()

        private val _activeActivity = MutableStateFlow("")
        val activeActivity: StateFlow<String> = _activeActivity.asStateFlow()

        fun current(): AMAccessibilityService? = instanceRef?.get()

        fun isEnabled(context: Context): Boolean {
            if (current() != null) return true
            return try {
                val expected = ComponentName(context, AMAccessibilityService::class.java).flattenToString()
                val enabledServices = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                val splitter = TextUtils.SimpleStringSplitter(':')
                splitter.setString(enabledServices)
                while (splitter.hasNext()) {
                    if (splitter.next().equals(expected, ignoreCase = true)) {
                        return true
                    }
                }
                false
            } catch (_: Exception) {
                false
            }
        }
    }
}
