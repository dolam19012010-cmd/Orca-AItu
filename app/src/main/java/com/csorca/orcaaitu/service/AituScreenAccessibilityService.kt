package com.csorca.orcaaitu.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.csorca.orcaaitu.domain.screenagent.ActionOutcome
import com.csorca.orcaaitu.domain.screenagent.ResolvedAppTarget
import com.csorca.orcaaitu.domain.screenagent.ScreenBounds
import com.csorca.orcaaitu.domain.screenagent.ScreenCaptureHelper
import com.csorca.orcaaitu.domain.screenagent.ScreenCaptureResult
import com.csorca.orcaaitu.domain.screenagent.ScreenController
import com.csorca.orcaaitu.domain.screenagent.ScreenIntentHelper
import com.csorca.orcaaitu.domain.screenagent.ScreenSafetyGate
import com.csorca.orcaaitu.domain.screenagent.ScreenSnapshot
import com.csorca.orcaaitu.domain.screenagent.ScreenUiNode
import com.csorca.orcaaitu.domain.screenagent.WakeWordMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

class AituScreenAccessibilityService : AccessibilityService(), ScreenController {

    private val snapshotLock = Any()
    private val lastScreenshotAtMs = AtomicLong(0L)
    @Volatile
    private var lastSnapshot: ScreenSnapshot? = null
    private var lastNodeSpecs: Map<Int, NodeLocator> = emptyMap()

    private data class NodeLocator(
        val packageName: String,
        val className: String,
        val bounds: Rect,
        val viewId: String,
        val text: String,
        val contentDesc: String,
        val hintText: String,
        val isEditable: Boolean,
        val isClickable: Boolean,
        val isPassword: Boolean
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        Log.i(TAG, "AituScreenAccessibilityService đã kết nối.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    }

    override fun onInterrupt() {
        Log.w(TAG, "AituScreenAccessibilityService bị tạm ngắt.")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance === this) {
            activeInstance = null
        }
        synchronized(snapshotLock) {
            lastSnapshot = null
            lastNodeSpecs = emptyMap()
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        synchronized(snapshotLock) {
            lastSnapshot = null
            lastNodeSpecs = emptyMap()
        }
        super.onDestroy()
    }

    override fun isConnected(): Boolean = activeInstance === this

    override fun captureForegroundPackage(): String? {
        val roots = acquireTargetAppRoots()
        if (roots.isEmpty()) return null
        return try {
            findSensitivePackage(roots) ?: roots.firstOrNull()?.packageName?.toString()
        } finally {
            recycleAll(roots)
        }
    }

    override suspend fun captureScreenshot(allowSensitive: Boolean): ScreenCaptureResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return ScreenCaptureResult(
                ok = false,
                message = "Thiết bị chạy Android dưới 11 nên không hỗ trợ chụp màn hình không cần popup."
            )
        }

        val preRoots = acquireTargetAppRoots()
        if (preRoots.isEmpty()) {
            return ScreenCaptureResult(
                ok = false,
                message = "Không đọc được cửa sổ hiện tại, đã dừng chụp màn hình để an toàn."
            )
        }
        val passwordBounds: List<ScreenBounds>
        try {
            val sensitivePkg = findSensitivePackage(preRoots)
            if (sensitivePkg != null) {
                return ScreenCaptureResult(
                    ok = false,
                    message = "Đã chặn cứng chụp màn hình trong ứng dụng ngân hàng/ví ($sensitivePkg)."
                )
            }
            passwordBounds = collectLivePasswordBounds(preRoots)
        } finally {
            recycleAll(preRoots)
        }

        return withContext(Dispatchers.IO) {
            // Android 11+ rate-limits takeScreenshot to ~1 call/sec
            val elapsed = SystemClock.elapsedRealtime() - lastScreenshotAtMs.get()
            if (elapsed in 0 until MIN_SCREENSHOT_INTERVAL_MS) {
                delay(MIN_SCREENSHOT_INTERVAL_MS - elapsed)
            }

            var attemptResult = requestTakeScreenshotOnce()
            if (attemptResult is RawScreenshotOutcome.Error &&
                attemptResult.code == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT
            ) {
                delay(1150L)
                attemptResult = requestTakeScreenshotOnce()
            }

            when (attemptResult) {
                is RawScreenshotOutcome.Error -> ScreenCaptureResult(
                    ok = false,
                    message = formatScreenshotError(attemptResult.code, attemptResult.detail)
                )
                is RawScreenshotOutcome.Success -> {
                    lastScreenshotAtMs.set(SystemClock.elapsedRealtime())
                    val shot = attemptResult.result
                    val hb = shot.hardwareBuffer
                    var hwBitmap: Bitmap? = null
                    var swBitmap: Bitmap? = null
                    var scaledBitmap: Bitmap? = null
                    var mutableBitmap: Bitmap? = null
                    try {
                        // Post-capture TOCTOU guard: re-verify windows and union live password bounds across the capture delay
                        val postRoots = acquireTargetAppRoots()
                        if (postRoots.isEmpty()) {
                            return@withContext ScreenCaptureResult(
                                ok = false,
                                message = "Không xác minh được cửa sổ sau khi chụp, đã hủy ảnh để an toàn."
                            )
                        }
                        val postPasswordBounds: List<ScreenBounds>
                        try {
                            val postSensitivePkg = findSensitivePackage(postRoots)
                            if (postSensitivePkg != null) {
                                return@withContext ScreenCaptureResult(
                                    ok = false,
                                    message = "Đã hủy ảnh chụp vì màn hình chuyển sang ứng dụng ngân hàng/ví ($postSensitivePkg)."
                                )
                            }
                            postPasswordBounds = collectLivePasswordBounds(postRoots)
                        } finally {
                            recycleAll(postRoots)
                        }
                        val allPasswordBounds = passwordBounds + postPasswordBounds

                        hwBitmap = Bitmap.wrapHardwareBuffer(hb, shot.colorSpace)
                            ?: return@withContext ScreenCaptureResult(false, "Không giải mã được khung hình chụp màn hình.")
                        val origW = hwBitmap.width
                        val origH = hwBitmap.height
                        if (origW <= 0 || origH <= 0) {
                            return@withContext ScreenCaptureResult(false, "Ảnh chụp màn hình có kích thước không hợp lệ.")
                        }

                        swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, true)
                            ?: return@withContext ScreenCaptureResult(false, "Không sao chép được ảnh chụp màn hình.")

                        val (scaledW, scaledH) = ScreenCaptureHelper.computeScaledDimensions(
                            origW = origW,
                            origH = origH,
                            maxLongEdge = ScreenCaptureHelper.DEFAULT_MAX_LONG_EDGE
                        )
                        scaledBitmap = Bitmap.createScaledBitmap(swBitmap, scaledW, scaledH, true)

                        mutableBitmap = if (scaledBitmap.isMutable) {
                            scaledBitmap
                        } else {
                            scaledBitmap.copy(Bitmap.Config.ARGB_8888, true)
                                ?: return@withContext ScreenCaptureResult(false, "Không tạo được ảnh để che ô mật khẩu.")
                        }

                        var redactedCount = 0
                        if (allPasswordBounds.isNotEmpty()) {
                            val canvas = Canvas(mutableBitmap)
                            val paint = Paint().apply {
                                color = Color.BLACK
                                style = Paint.Style.FILL
                            }
                            for (bounds in allPasswordBounds) {
                                val mapped = ScreenCaptureHelper.mapRectToScaledBounds(
                                    rect = bounds,
                                    origW = origW,
                                    origH = origH,
                                    scaledW = scaledW,
                                    scaledH = scaledH
                                ) ?: continue
                                canvas.drawRect(
                                    mapped.left.toFloat(),
                                    mapped.top.toFloat(),
                                    mapped.right.toFloat(),
                                    mapped.bottom.toFloat(),
                                    paint
                                )
                                redactedCount++
                            }
                        }

                        val out = ByteArrayOutputStream()
                        val compressed = mutableBitmap.compress(
                            Bitmap.CompressFormat.JPEG,
                            ScreenCaptureHelper.DEFAULT_JPEG_QUALITY,
                            out
                        )
                        if (!compressed) {
                            return@withContext ScreenCaptureResult(false, "Không nén được ảnh chụp màn hình.")
                        }
                        val bytes = out.toByteArray()
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        ScreenCaptureResult(
                            ok = true,
                            message = "Đã chụp màn hình (${origW}x${origH} → ${scaledW}x${scaledH}, ${bytes.size / 1024}KB" +
                                (if (redactedCount > 0) ", đã che đen $redactedCount ô mật khẩu" else "") + ").",
                            base64Image = b64,
                            mimeType = "image/jpeg",
                            originalWidth = origW,
                            originalHeight = origH,
                            encodedWidth = scaledW,
                            encodedHeight = scaledH,
                            byteSize = bytes.size,
                            redactedPasswordBoxes = redactedCount
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        ScreenCaptureResult(false, "Lỗi xử lý ảnh chụp màn hình: ${e.message}")
                    } finally {
                        try {
                            if (mutableBitmap != null && mutableBitmap !== scaledBitmap && mutableBitmap !== swBitmap && mutableBitmap !== hwBitmap && !mutableBitmap.isRecycled) {
                                mutableBitmap.recycle()
                            }
                            if (scaledBitmap != null && scaledBitmap !== swBitmap && scaledBitmap !== hwBitmap && !scaledBitmap.isRecycled) {
                                scaledBitmap.recycle()
                            }
                            if (swBitmap != null && swBitmap !== hwBitmap && !swBitmap.isRecycled) {
                                swBitmap.recycle()
                            }
                            if (hwBitmap != null && !hwBitmap.isRecycled) {
                                hwBitmap.recycle()
                            }
                        } catch (_: Exception) {}
                        try { hb.close() } catch (_: Exception) {}
                    }
                }
            }
        }
    }

    private sealed interface RawScreenshotOutcome {
        data class Success(val result: ScreenshotResult) : RawScreenshotOutcome
        data class Error(val code: Int, val detail: String = "") : RawScreenshotOutcome
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private suspend fun requestTakeScreenshotOnce(): RawScreenshotOutcome {
        val pendingShot = AtomicReference<ScreenshotResult?>(null)
        val shotClosed = AtomicBoolean(false)
        fun closePending(shot: ScreenshotResult?) {
            if (shot != null && shotClosed.compareAndSet(false, true)) {
                try { shot.hardwareBuffer.close() } catch (_: Exception) {}
            }
        }
        return try {
            val outcome = withTimeout(SCREENSHOT_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    try {
                        takeScreenshot(
                            Display.DEFAULT_DISPLAY,
                            Dispatchers.IO.asExecutor(),
                            object : TakeScreenshotCallback {
                                override fun onSuccess(screenshot: ScreenshotResult) {
                                    // Track ownership before resume so timeout/cancellation cannot leak HardwareBuffer
                                    pendingShot.set(screenshot)
                                    try {
                                        cont.resume(RawScreenshotOutcome.Success(screenshot)) {
                                            if (pendingShot.compareAndSet(screenshot, null)) {
                                                closePending(screenshot)
                                            }
                                        }
                                    } catch (_: Throwable) {
                                        if (pendingShot.compareAndSet(screenshot, null)) {
                                            closePending(screenshot)
                                        }
                                    }
                                }

                                override fun onFailure(errorCode: Int) {
                                    if (cont.isActive) {
                                        cont.resume(RawScreenshotOutcome.Error(errorCode))
                                    }
                                }
                            }
                        )
                    } catch (e: Exception) {
                        if (cont.isActive) {
                            cont.resume(RawScreenshotOutcome.Error(-1, e.message.orEmpty()))
                        }
                    }
                }
            }
            if (outcome is RawScreenshotOutcome.Success) {
                pendingShot.compareAndSet(outcome.result, null)
            }
            outcome
        } catch (e: TimeoutCancellationException) {
            closePending(pendingShot.getAndSet(null))
            RawScreenshotOutcome.Error(-2, e.message.orEmpty())
        } catch (e: CancellationException) {
            closePending(pendingShot.getAndSet(null))
            throw e
        } catch (e: Exception) {
            closePending(pendingShot.getAndSet(null))
            RawScreenshotOutcome.Error(-2, e.message.orEmpty())
        }
    }

    private fun formatScreenshotError(code: Int, detail: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return when (code) {
                ERROR_TAKE_SCREENSHOT_SECURE_WINDOW ->
                    "Màn hình đang bật cờ bảo mật (FLAG_SECURE) nên Android không cho phép chụp."
                ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ->
                    "Trợ năng chưa có quyền chụp màn hình — hãy tắt rồi bật lại công tắc 'AItu - Trợ lý màn hình Orca' trong Cài đặt."
                ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ->
                    "Chụp màn hình quá sát nhau, vui lòng thử lại sau hơn 1 giây."
                ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY ->
                    "Không tìm thấy màn hình chính để chụp."
                ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR ->
                    "Hệ thống Android gặp lỗi nội bộ khi chụp màn hình."
                -2 -> "Chụp màn hình quá thời gian chờ (${detail.ifBlank { "timeout" }})."
                else -> "Không chụp được màn hình (mã lỗi $code${if (detail.isNotBlank()) ": $detail" else ""})."
            }
        }
        return "Thiết bị chưa hỗ trợ chụp màn hình."
    }

    private fun collectLivePasswordBounds(roots: List<AccessibilityNodeInfo>): List<ScreenBounds> {
        val result = ArrayList<ScreenBounds>()
        val tempRect = Rect()
        for (root in roots) {
            val stack = ArrayDeque<AccessibilityNodeInfo>()
            var visited = 0
            try {
                stack.addLast(root)
                while (stack.isNotEmpty() && visited < MAX_VISITED_NODES) {
                    val node = stack.removeLast()
                    visited++
                    try {
                        if (!node.isVisibleToUser) continue
                        val rawDesc = node.contentDescription?.toString().orEmpty()
                        if (rawDesc == SKYDIVE_OVERLAY_TAG || rawDesc == BUBBLE_OVERLAY_TAG) continue

                        if (isLivePasswordNode(node)) {
                            node.getBoundsInScreen(tempRect)
                            val b = ScreenBounds(tempRect.left, tempRect.top, tempRect.right, tempRect.bottom)
                            if (b.isValid()) {
                                result.add(b)
                            }
                        }
                        for (i in node.childCount - 1 downTo 0) {
                            node.getChild(i)?.let { stack.addLast(it) }
                        }
                    } finally {
                        if (node !== root) safeRecycle(node)
                    }
                }
            } finally {
                while (stack.isNotEmpty()) {
                    val leftover = stack.removeLast()
                    if (leftover !== root) safeRecycle(leftover)
                }
            }
        }
        return result
    }

    private data class FoldResult(
        val hasInteractiveOrPasswordChild: Boolean,
        val aggregatedLabel: String
    )

    private fun foldContainerDescendants(container: AccessibilityNodeInfo, maxDepth: Int = 4): FoldResult {
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        val labels = LinkedHashSet<String>()
        var hasInteractiveOrPwd = false
        var truncated = false
        var visited = 0

        try {
            val rootChildCount = container.childCount
            for (i in rootChildCount - 1 downTo 0) {
                val child = container.getChild(i) ?: continue
                stack.addLast(child to 1)
            }

            while (stack.isNotEmpty() && visited < MAX_FOLD_VISITED_NODES) {
                val (node, depth) = stack.removeLast()
                visited++
                try {
                    if (!node.isVisibleToUser) continue
                    val rawDesc = node.contentDescription?.toString().orEmpty()
                    if (rawDesc == SKYDIVE_OVERLAY_TAG || rawDesc == BUBBLE_OVERLAY_TAG) continue

                    if (isLivePasswordNode(node)) {
                        hasInteractiveOrPwd = true
                        break
                    }
                    if (node.isClickable || node.isEditable || node.isCheckable || node.isScrollable) {
                        hasInteractiveOrPwd = true
                        break
                    }

                    val txt = node.text?.toString()?.trim().orEmpty()
                    if (txt.isNotEmpty()) labels.add(txt)
                    val desc = rawDesc.trim()
                    if (desc.isNotEmpty()) labels.add(desc)
                    val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        node.hintText?.toString()?.trim().orEmpty()
                    } else {
                        ""
                    }
                    if (hint.isNotEmpty()) labels.add(hint)

                    val cc = node.childCount
                    if (depth < maxDepth) {
                        for (i in cc - 1 downTo 0) {
                            val child = node.getChild(i) ?: continue
                            stack.addLast(child to (depth + 1))
                        }
                    } else if (cc > 0) {
                        truncated = true
                    }
                } finally {
                    safeRecycle(node)
                }
            }

            if (stack.isNotEmpty()) {
                truncated = true
            }
        } finally {
            while (stack.isNotEmpty()) {
                safeRecycle(stack.removeLast().first)
            }
        }

        val mustNotSkip = hasInteractiveOrPwd || truncated
        val aggregated = if (mustNotSkip) {
            ""
        } else {
            labels.joinToString(" · ").take(120)
        }
        return FoldResult(mustNotSkip, aggregated)
    }

    override fun captureSnapshot(): ScreenSnapshot? {
        val roots = acquireTargetAppRoots()
        if (roots.isEmpty()) return null
        val sensitivePkg = findSensitivePackage(roots)
        val primaryPkg = roots.firstOrNull()?.packageName?.toString().orEmpty()
        val snapshotPkg = sensitivePkg ?: primaryPkg
        var activityLabel = ""
        val (screenWidth, screenHeight) = getRealScreenSize()
        val nodes = ArrayList<ScreenUiNode>(64)
        val locators = LinkedHashMap<Int, NodeLocator>(64)

        var nextId = 1

        try {
            for (root in roots) {
                if (nodes.size >= MAX_CAPTURED_NODES) break
                val winPkg = root.packageName?.toString().orEmpty()
                var rootVisited = 0

                val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
                try {
                    stack.addLast(root to 0)

                    while (stack.isNotEmpty() && rootVisited < MAX_VISITED_NODES_PER_WINDOW && nodes.size < MAX_CAPTURED_NODES) {
                        val (node, depth) = stack.removeLast()
                        rootVisited++
                        try {
                            if (!node.isVisibleToUser) continue

                            val rawDesc = node.contentDescription?.toString().orEmpty()
                            if (rawDesc == SKYDIVE_OVERLAY_TAG || rawDesc == BUBBLE_OVERLAY_TAG) {
                                continue
                            }

                            if (activityLabel.isBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                val pane = node.paneTitle?.toString()?.trim().orEmpty()
                                if (pane.isNotEmpty()) activityLabel = pane
                            }

                            val rect = Rect()
                            node.getBoundsInScreen(rect)
                            val bounds = ScreenBounds(rect.left, rect.top, rect.right, rect.bottom)
                            val isOffScreen = bounds.isValid() && (
                                rect.right <= 0 || rect.bottom <= 0 ||
                                    (screenWidth > 0 && rect.left >= screenWidth) ||
                                    (screenHeight > 0 && rect.top >= screenHeight)
                                )
                            if (isOffScreen) continue

                            val isPassword = node.isPassword
                            val isEditable = node.isEditable
                            val isTooTiny = bounds.isValid() && (bounds.width < 2 || bounds.height < 2)
                            if (isTooTiny && !isPassword && !isEditable) continue

                            val redactValue = isPassword || (isEditable && isLivePasswordNode(node))
                            val rawText = if (redactValue) "" else node.text?.toString().orEmpty()
                            val safeDesc = if (isPassword) "" else rawDesc
                            val hintText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                node.hintText?.toString().orEmpty().trim()
                            } else {
                                ""
                            }
                            val stateDesc = if (!redactValue && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                node.stateDescription?.toString().orEmpty().trim()
                            } else {
                                ""
                            }
                            val className = node.className?.toString().orEmpty()
                            val viewId = node.viewIdResourceName.orEmpty()
                            val isClickable = node.isClickable
                            val isScrollable = node.isScrollable
                            val isCheckable = node.isCheckable
                            val isChecked = node.isChecked
                            val isSelected = node.isSelected
                            val isEnabled = node.isEnabled

                            var nodeDisplayText = rawText.trim()
                            var skipChildren = false
                            if (bounds.isValid() && (isClickable || isCheckable) && !isEditable && !isPassword) {
                                val fold = foldContainerDescendants(node, maxDepth = 4)
                                if (!fold.hasInteractiveOrPasswordChild) {
                                    if (nodeDisplayText.isBlank() && safeDesc.isBlank() && fold.aggregatedLabel.isNotBlank()) {
                                        nodeDisplayText = fold.aggregatedLabel
                                    }
                                    skipChildren = true
                                }
                            }

                            val isMeaningful = bounds.isValid() && (
                                isClickable || isEditable || isScrollable || isCheckable ||
                                    isPassword || nodeDisplayText.isNotBlank() || safeDesc.isNotBlank() ||
                                    hintText.isNotBlank() || stateDesc.isNotBlank()
                                )

                            if (isMeaningful) {
                                val id = nextId++
                                nodes.add(
                                    ScreenUiNode(
                                        id = id,
                                        className = className,
                                        text = nodeDisplayText,
                                        contentDescription = safeDesc.trim(),
                                        hintText = hintText,
                                        viewIdResourceName = viewId,
                                        bounds = bounds,
                                        isClickable = isClickable,
                                        isEditable = isEditable,
                                        isScrollable = isScrollable,
                                        isCheckable = isCheckable,
                                        isChecked = isChecked,
                                        isEnabled = isEnabled,
                                        isPassword = isPassword,
                                        stateDescription = stateDesc,
                                        isSelected = isSelected
                                    )
                                )
                                // Keep original container text/contentDesc (not folded child label) so findMatchingNode never rejects due to hasDisagreeingText
                                locators[id] = NodeLocator(
                                    packageName = winPkg,
                                    className = className,
                                    bounds = Rect(rect),
                                    viewId = viewId,
                                    text = rawText.trim(),
                                    contentDesc = safeDesc.trim(),
                                    hintText = hintText,
                                    isEditable = isEditable,
                                    isClickable = isClickable,
                                    isPassword = isPassword
                                )
                            }

                            if (!skipChildren && depth < MAX_DFS_DEPTH) {
                                val childCount = node.childCount
                                for (i in childCount - 1 downTo 0) {
                                    val child = node.getChild(i) ?: continue
                                    stack.addLast(child to (depth + 1))
                                }
                            }
                        } finally {
                            if (node !== root) {
                                safeRecycle(node)
                            }
                        }
                    }
                } finally {
                    while (stack.isNotEmpty()) {
                        val leftover = stack.removeLast().first
                        if (leftover !== root) {
                            safeRecycle(leftover)
                        }
                    }
                }
            }
        } finally {
            recycleAll(roots)
        }

        val snapshot = ScreenSnapshot(
            packageName = snapshotPkg,
            activityLabel = activityLabel,
            nodes = nodes,
            screenWidth = screenWidth,
            screenHeight = screenHeight
        )
        synchronized(snapshotLock) {
            lastSnapshot = snapshot
            lastNodeSpecs = locators
        }
        return snapshot
    }

    override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome {
        val locator = synchronized(snapshotLock) { lastNodeSpecs[id] }
            ?: return ActionOutcome(false, "Không tìm thấy phần tử #$id trong cây UI mới nhất.")

        val roots = acquireTargetAppRoots()
        if (roots.isEmpty()) {
            return ActionOutcome(false, "Không đọc được cửa sổ hiện tại.")
        }

        var allowGestureFallback = false
        try {
            // Live TOCTOU guard: refuse blind tap if any live window switched to a banking/wallet app
            val sensitivePkg = findSensitivePackage(roots)
            if (!allowSensitive && sensitivePkg != null) {
                return ActionOutcome(false, "Đang ở ứng dụng ngân hàng/ví ($sensitivePkg), cần xác nhận lại trước khi bấm.")
            }

            val matchingRoots = if (locator.packageName.isBlank()) {
                roots
            } else {
                roots.filter { it.packageName?.toString().orEmpty() == locator.packageName }
            }
            if (matchingRoots.isEmpty()) {
                val livePkg = roots.firstOrNull()?.packageName?.toString().orEmpty()
                return ActionOutcome(false, "Màn hình đã đổi ứng dụng sang $livePkg, đã dừng bấm để an toàn.")
            }

            for (root in matchingRoots) {
                val target = findMatchingNode(root, locator) ?: continue
                try {
                    if (!target.isEnabled) {
                        return ActionOutcome(false, "Mục #$id đang bị vô hiệu hóa (enabled=false).")
                    }
                    if (!allowSensitive && isLivePasswordNode(target)) {
                        return ActionOutcome(false, "Mục #$id là ô mật khẩu/PIN/OTP, đã dừng để an toàn.")
                    }

                    var current: AccessibilityNodeInfo? = target
                    var depth = 0
                    while (current != null && depth < 4) {
                        var parent: AccessibilityNodeInfo? = null
                        try {
                            if (current.isClickable && current.isEnabled) {
                                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                                    return ActionOutcome(true, "Đã chạm mục #$id.")
                                }
                            }
                            parent = current.parent
                        } finally {
                            if (current !== target && current !== root) {
                                safeRecycle(current)
                            }
                        }
                        current = parent
                        depth++
                    }
                    if (current != null && current !== target && current !== root) {
                        safeRecycle(current)
                    }
                    allowGestureFallback = true
                    break
                } finally {
                    if (target !== root) safeRecycle(target)
                }
            }
        } finally {
            recycleAll(roots)
        }

        if (allowGestureFallback && locator.bounds.width() > 0 && locator.bounds.height() > 0) {
            val tapped = dispatchTapGesture(
                locator.bounds.exactCenterX(),
                locator.bounds.exactCenterY()
            )
            return if (tapped) {
                ActionOutcome(true, "Đã chạm tọa độ mục #$id.")
            } else {
                ActionOutcome(false, "Không thể chạm mục #$id.")
            }
        }
        return ActionOutcome(false, "Không tìm thấy lại mục #$id trên màn hình hiện tại.")
    }

    private fun hasLivePasswordNodeAt(root: AccessibilityNodeInfo, x: Int, y: Int): Boolean {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        val tempRect = Rect()
        var visited = 0
        try {
            stack.addLast(root)
            while (stack.isNotEmpty() && visited < MAX_VISITED_NODES) {
                val node = stack.removeLast()
                visited++
                try {
                    if (!node.isVisibleToUser) continue
                    val rawDesc = node.contentDescription?.toString().orEmpty()
                    if (rawDesc == SKYDIVE_OVERLAY_TAG || rawDesc == BUBBLE_OVERLAY_TAG) continue

                    node.getBoundsInScreen(tempRect)
                    if (tempRect.width() > 0 && tempRect.height() > 0 &&
                        x in tempRect.left..tempRect.right &&
                        y in tempRect.top..tempRect.bottom &&
                        isLivePasswordNode(node)
                    ) {
                        return true
                    }
                    for (i in node.childCount - 1 downTo 0) {
                        node.getChild(i)?.let { stack.addLast(it) }
                    }
                } finally {
                    if (node !== root) safeRecycle(node)
                }
            }
        } finally {
            while (stack.isNotEmpty()) {
                val leftover = stack.removeLast()
                if (leftover !== root) safeRecycle(leftover)
            }
        }
        return false
    }

    override suspend fun tapPoint(x: Int, y: Int, allowSensitive: Boolean): ActionOutcome {
        val (realW, realH) = getRealScreenSize()
        val px = ScreenCaptureHelper.normalizedToPixel(x, realW)
        val py = ScreenCaptureHelper.normalizedToPixel(y, realH)
        if (px < 0 || py < 0) {
            return ActionOutcome(false, "Tọa độ chuẩn hóa ($x,$y) phải nằm trong khoảng 0..1000.")
        }
        val roots = acquireTargetAppRoots()
        if (roots.isEmpty() && !allowSensitive) {
            return ActionOutcome(false, "Không đọc được cửa sổ hiện tại, đã dừng chạm để an toàn.")
        }
        if (roots.isNotEmpty()) {
            try {
                val sensitivePkg = findSensitivePackage(roots)
                if (!allowSensitive && sensitivePkg != null) {
                    return ActionOutcome(false, "Đang ở ứng dụng ngân hàng/ví ($sensitivePkg), cần xác nhận lại trước khi chạm tọa độ.")
                }
                if (!allowSensitive && roots.any { hasLivePasswordNodeAt(it, px, py) }) {
                    return ActionOutcome(false, "Tọa độ ($x,$y) nằm trên ô mật khẩu/PIN/OTP, đã dừng để an toàn.")
                }
            } finally {
                recycleAll(roots)
            }
        }
        val tapped = dispatchTapGesture(px.toFloat(), py.toFloat())
        return if (tapped) {
            ActionOutcome(true, "Đã chạm tọa độ ($x,$y) [px=$px,$py].")
        } else {
            ActionOutcome(false, "Không thể chạm tọa độ ($x,$y).")
        }
    }

    override suspend fun longPress(x: Int, y: Int, durationMs: Long, allowSensitive: Boolean): ActionOutcome {
        val (realW, realH) = getRealScreenSize()
        val px = ScreenCaptureHelper.normalizedToPixel(x, realW)
        val py = ScreenCaptureHelper.normalizedToPixel(y, realH)
        if (px < 0 || py < 0) {
            return ActionOutcome(false, "Tọa độ chuẩn hóa ($x,$y) phải nằm trong khoảng 0..1000.")
        }
        val roots = acquireTargetAppRoots()
        if (roots.isEmpty() && !allowSensitive) {
            return ActionOutcome(false, "Không đọc được cửa sổ hiện tại, đã dừng nhấn giữ để an toàn.")
        }
        if (roots.isNotEmpty()) {
            try {
                val sensitivePkg = findSensitivePackage(roots)
                if (!allowSensitive && sensitivePkg != null) {
                    return ActionOutcome(false, "Đang ở ứng dụng ngân hàng/ví ($sensitivePkg), cần xác nhận lại trước khi nhấn giữ.")
                }
                if (!allowSensitive && roots.any { hasLivePasswordNodeAt(it, px, py) }) {
                    return ActionOutcome(false, "Tọa độ ($x,$y) nằm trên ô mật khẩu/PIN/OTP, đã dừng để an toàn.")
                }
            } finally {
                recycleAll(roots)
            }
        }
        val clampedDuration = durationMs.coerceIn(450L, 2500L)
        val pressed = dispatchTapGesture(px.toFloat(), py.toFloat(), durationMs = clampedDuration)
        return if (pressed) {
            ActionOutcome(true, "Đã nhấn giữ tọa độ ($x,$y) trong ${clampedDuration}ms.")
        } else {
            ActionOutcome(false, "Không thể nhấn giữ tọa độ ($x,$y).")
        }
    }

    private fun hasLivePasswordNodeAlongSegment(
        root: AccessibilityNodeInfo,
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int
    ): Boolean {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        val tempRect = Rect()
        var visited = 0
        try {
            stack.addLast(root)
            while (stack.isNotEmpty() && visited < MAX_VISITED_NODES) {
                val node = stack.removeLast()
                visited++
                try {
                    if (!node.isVisibleToUser) continue
                    val rawDesc = node.contentDescription?.toString().orEmpty()
                    if (rawDesc == SKYDIVE_OVERLAY_TAG || rawDesc == BUBBLE_OVERLAY_TAG) continue

                    node.getBoundsInScreen(tempRect)
                    val b = ScreenBounds(tempRect.left, tempRect.top, tempRect.right, tempRect.bottom)
                    if (b.isValid() &&
                        ScreenCaptureHelper.segmentIntersectsBounds(x1, y1, x2, y2, b) &&
                        isLivePasswordNode(node)
                    ) {
                        return true
                    }
                    for (i in node.childCount - 1 downTo 0) {
                        node.getChild(i)?.let { stack.addLast(it) }
                    }
                } finally {
                    if (node !== root) safeRecycle(node)
                }
            }
        } finally {
            while (stack.isNotEmpty()) {
                val leftover = stack.removeLast()
                if (leftover !== root) safeRecycle(leftover)
            }
        }
        return false
    }

    override suspend fun drag(
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        durationMs: Long,
        holdBeforeDrag: Boolean,
        allowSensitive: Boolean
    ): ActionOutcome {
        val (realW, realH) = getRealScreenSize()
        val px1 = ScreenCaptureHelper.normalizedToPixel(x1, realW)
        val py1 = ScreenCaptureHelper.normalizedToPixel(y1, realH)
        val px2 = ScreenCaptureHelper.normalizedToPixel(x2, realW)
        val py2 = ScreenCaptureHelper.normalizedToPixel(y2, realH)
        if (px1 < 0 || py1 < 0 || px2 < 0 || py2 < 0) {
            return ActionOutcome(false, "Tọa độ kéo thả ($x1,$y1)->($x2,$y2) phải nằm trong khoảng 0..1000.")
        }
        if (px1 == px2 && py1 == py2) {
            return ActionOutcome(false, "Điểm đầu và điểm cuối kéo thả trùng nhau.")
        }
        val roots = acquireTargetAppRoots()
        if (roots.isEmpty() && !allowSensitive) {
            return ActionOutcome(false, "Không đọc được cửa sổ hiện tại, đã dừng kéo thả để an toàn.")
        }
        if (roots.isNotEmpty()) {
            try {
                val sensitivePkg = findSensitivePackage(roots)
                if (!allowSensitive && sensitivePkg != null) {
                    return ActionOutcome(false, "Đang ở ứng dụng ngân hàng/ví ($sensitivePkg), cần xác nhận lại trước khi kéo thả.")
                }
                if (!allowSensitive && roots.any { hasLivePasswordNodeAlongSegment(it, px1, py1, px2, py2) }) {
                    return ActionOutcome(false, "Đường kéo thả đi qua ô mật khẩu/PIN/OTP, đã dừng để an toàn.")
                }
            } finally {
                recycleAll(roots)
            }
        }
        val clampedDuration = durationMs.coerceIn(200L, 2500L)
        val ok = if (holdBeforeDrag) {
            dispatchHoldAndDragGesture(
                px1.toFloat(), py1.toFloat(), px2.toFloat(), py2.toFloat(),
                holdMs = 550L, dragMs = clampedDuration
            )
        } else {
            dispatchSwipeGesture(px1.toFloat(), py1.toFloat(), px2.toFloat(), py2.toFloat(), clampedDuration)
        }
        return if (ok) {
            ActionOutcome(true, "Đã kéo thả từ ($x1,$y1) đến ($x2,$y2).")
        } else {
            ActionOutcome(false, "Không thể kéo thả từ ($x1,$y1) đến ($x2,$y2).")
        }
    }

    override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome {
        val locator = synchronized(snapshotLock) { lastNodeSpecs[id] }
            ?: return ActionOutcome(false, "Không tìm thấy ô nhập #$id.")

        val firstRes = setTextOnLocator(locator, text, submit, allowSensitive)
        when (firstRes) {
            SetTextResult.OK ->
                return ActionOutcome(true, if (submit) "Đã nhập và gửi ở ô #$id." else "Đã nhập nội dung vào ô #$id.")
            SetTextResult.OK_SUBMIT_FAILED ->
                return ActionOutcome(true, "Đã nhập nội dung vào ô #$id nhưng bàn phím không tự gửi — hãy bấm nút Gửi/Tìm trên màn hình.")
            SetTextResult.BLOCKED_SAFETY ->
                return ActionOutcome(false, "Đã chặn nhập văn bản vào ô mật khẩu hoặc ứng dụng nhạy cảm.")
            SetTextResult.APP_CHANGED ->
                return ActionOutcome(false, "Màn hình đã đổi ứng dụng, đã hủy nhập văn bản.")
            SetTextResult.FAILED, SetTextResult.NEEDS_FOCUS_RETRY -> Unit
        }

        if (firstRes == SetTextResult.NEEDS_FOCUS_RETRY && locator.bounds.width() > 0 && locator.bounds.height() > 0) {
            dispatchTapGesture(locator.bounds.exactCenterX(), locator.bounds.exactCenterY())
            delay(180L)
            when (setTextOnLocator(locator, text, submit, allowSensitive)) {
                SetTextResult.OK ->
                    return ActionOutcome(true, if (submit) "Đã nhập và gửi ở ô #$id." else "Đã nhập nội dung vào ô #$id.")
                SetTextResult.OK_SUBMIT_FAILED ->
                    return ActionOutcome(true, "Đã nhập nội dung vào ô #$id nhưng bàn phím không tự gửi — hãy bấm nút Gửi/Tìm trên màn hình.")
                SetTextResult.BLOCKED_SAFETY ->
                    return ActionOutcome(false, "Đã chặn nhập văn bản vào ô mật khẩu hoặc ứng dụng nhạy cảm.")
                else -> Unit
            }
        }
        return ActionOutcome(false, "Không thể nhập văn bản vào ô #$id.")
    }

    private enum class SetTextResult { OK, OK_SUBMIT_FAILED, NEEDS_FOCUS_RETRY, FAILED, BLOCKED_SAFETY, APP_CHANGED }

    private fun setTextOnLocator(
        locator: NodeLocator,
        text: String,
        submit: Boolean,
        allowSensitive: Boolean
    ): SetTextResult {
        val roots = acquireTargetAppRoots()
        if (roots.isEmpty()) return SetTextResult.FAILED
        return try {
            if (!allowSensitive && findSensitivePackage(roots) != null) {
                return SetTextResult.BLOCKED_SAFETY
            }
            val matchingRoots = if (locator.packageName.isBlank()) {
                roots
            } else {
                roots.filter { it.packageName?.toString().orEmpty() == locator.packageName }
            }
            if (matchingRoots.isEmpty()) {
                return SetTextResult.APP_CHANGED
            }
            for (root in matchingRoots) {
                val target = findMatchingNode(root, locator) ?: continue
                try {
                    if (!allowSensitive && isLivePasswordNode(target)) {
                        return SetTextResult.BLOCKED_SAFETY
                    }
                    if (!target.isEnabled) {
                        return SetTextResult.FAILED
                    }
                    target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    val args = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                    }
                    val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    if (!ok) return SetTextResult.NEEDS_FOCUS_RETRY
                    if (submit) {
                        val enterOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                        } else {
                            false
                        }
                        return if (enterOk) SetTextResult.OK else SetTextResult.OK_SUBMIT_FAILED
                    }
                    return SetTextResult.OK
                } finally {
                    if (target !== root) safeRecycle(target)
                }
            }
            SetTextResult.FAILED
        } finally {
            recycleAll(roots)
        }
    }

    override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome {
        val dir = direction.trim().uppercase(Locale.ROOT)
        val isHorizontal = dir == "LEFT" || dir == "RIGHT"
        val isUp = dir == "UP"
        val isLeft = dir == "LEFT"
        val action = when (dir) {
            "UP", "LEFT" -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            else -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }
        val (realW, realH) = getRealScreenSize()
        val minVerticalHeightPx = (realH * 0.25f).toInt()

        val roots = acquireTargetAppRoots()
        if (roots.isNotEmpty()) {
            try {
                val sensitivePkg = findSensitivePackage(roots)
                if (!allowSensitive && sensitivePkg != null) {
                    return ActionOutcome(false, "Đang ở ứng dụng ngân hàng/ví ($sensitivePkg), đã dừng cuộn để an toàn.")
                }
                if (!isHorizontal) {
                    for (root in roots) {
                        val scrollable = findBestScrollable(root, isVertical = true, minVerticalHeightPx = minVerticalHeightPx)
                        if (scrollable != null) {
                            try {
                                if (scrollable.performAction(action)) {
                                    return ActionOutcome(true, if (isUp) "Đã cuộn lên." else "Đã cuộn xuống.")
                                }
                            } finally {
                                if (scrollable !== root) safeRecycle(scrollable)
                            }
                        }
                    }
                }
            } finally {
                recycleAll(roots)
            }
        }

        val (startX, startY, endX, endY, label) = if (isHorizontal) {
            val cy = realH * 0.5f
            if (isLeft) {
                arrayOf(realW * 0.80f, cy, realW * 0.20f, cy, "Đã vuốt trái.")
            } else {
                arrayOf(realW * 0.20f, cy, realW * 0.80f, cy, "Đã vuốt phải.")
            }
        } else {
            val cx = realW * 0.5f
            if (isUp) {
                arrayOf(cx, realH * 0.30f, cx, realH * 0.72f, "Đã vuốt cuộn lên.")
            } else {
                arrayOf(cx, realH * 0.72f, cx, realH * 0.28f, "Đã vuốt cuộn xuống.")
            }
        }
        val swiped = dispatchSwipeGesture(startX as Float, startY as Float, endX as Float, endY as Float, 260L)
        return if (swiped) {
            ActionOutcome(true, label as String)
        } else {
            ActionOutcome(false, "Không thể cuộn màn hình.")
        }
    }

    override fun pressBack(): ActionOutcome {
        val ok = performGlobalAction(GLOBAL_ACTION_BACK)
        return ActionOutcome(ok, if (ok) "Đã bấm Quay lại." else "Không bấm được Quay lại.")
    }

    override fun pressHome(): ActionOutcome {
        val ok = performGlobalAction(GLOBAL_ACTION_HOME)
        return ActionOutcome(ok, if (ok) "Đã về màn hình chính." else "Không về được màn hình chính.")
    }

    override fun resolveAppTarget(appName: String): ResolvedAppTarget? {
        val query = appName.trim()
        if (query.isEmpty()) return null
        val pm = packageManager

        for (pkg in resolveKnownAppPackages(query)) {
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                return ResolvedAppTarget(pkg, query)
            }
        }

        if (pm.getLaunchIntentForPackage(query) != null) {
            return ResolvedAppTarget(query, query)
        }

        val normQuery = WakeWordMatcher.stripDiacritics(query)
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val candidates = resolveInfos.map { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            Triple(ri.activityInfo.packageName, label, WakeWordMatcher.stripDiacritics(label))
        }

        candidates.firstOrNull { (pkg, _, labelNorm) ->
            labelNorm == normQuery || pkg.equals(query, ignoreCase = true)
        }?.let { return ResolvedAppTarget(it.first, it.second) }

        // Controlled partial match (avoid generic 3-char tokens like "com", "app", "pay")
        if (normQuery.length >= 3 && normQuery !in GENERIC_PACKAGE_TOKENS) {
            candidates.firstOrNull { (pkg, _, labelNorm) ->
                labelNorm.contains(normQuery) ||
                    (normQuery.length >= 4 && pkg.lowercase(Locale.ROOT).contains(normQuery))
            }?.let { return ResolvedAppTarget(it.first, it.second) }
        }

        return null
    }

    override fun listInstalledApps(query: String): List<ResolvedAppTarget> {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }
        val normQuery = WakeWordMatcher.stripDiacritics(query.trim())
        val dedup = LinkedHashMap<String, ResolvedAppTarget>()
        for (ri in resolveInfos) {
            val pkg = ri.activityInfo?.packageName?.trim().orEmpty()
            if (pkg.isEmpty() || dedup.containsKey(pkg)) continue
            val label = try {
                ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
            } catch (_: Exception) {
                pkg
            }
            if (normQuery.isNotEmpty()) {
                val labelNorm = WakeWordMatcher.stripDiacritics(label)
                if (!labelNorm.contains(normQuery) && !pkg.lowercase(Locale.ROOT).contains(normQuery)) {
                    continue
                }
            }
            dedup[pkg] = ResolvedAppTarget(packageName = pkg, label = label)
        }
        return dedup.values
            .sortedBy { it.label.lowercase(Locale.ROOT) }
            .take(30)
    }

    override fun openApp(appName: String): ActionOutcome {
        val target = resolveAppTarget(appName)
            ?: return ActionOutcome(false, "Không tìm thấy ứng dụng \"$appName\" trên máy.")
        val launchIntent = packageManager.getLaunchIntentForPackage(target.packageName)
            ?: return ActionOutcome(false, "Không mở được \"${target.label}\".")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            startActivity(launchIntent)
            ActionOutcome(true, "Đã mở ${target.label}.")
        } catch (e: Exception) {
            ActionOutcome(false, "Không mở được ${target.label}: ${e.message}")
        }
    }

    override fun openUrl(url: String): ActionOutcome = ScreenIntentHelper.launchValidatedUrl(this, url)

    override fun openSettings(section: String): ActionOutcome = ScreenIntentHelper.launchSettingsSection(this, section)

    private fun acquireTargetAppRoots(maxWindows: Int = MAX_MULTI_WINDOWS): List<AccessibilityNodeInfo> {
        val allWindows = try {
            windows
        } catch (_: Exception) {
            emptyList()
        }

        val candidates = allWindows
            .filter {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
                    it.type == AccessibilityWindowInfo.TYPE_SYSTEM
            }
            .sortedWith(compareByDescending<AccessibilityWindowInfo> { it.isActive }.thenByDescending { it.layer })

        val result = ArrayList<AccessibilityNodeInfo>(maxWindows)
        var primaryPkg = ""
        try {
            for (win in candidates) {
                val winRoot = try { win.root } catch (_: Exception) { null } ?: continue
                var kept = false
                try {
                    val rootDesc = winRoot.contentDescription?.toString().orEmpty()
                    if (rootDesc == SKYDIVE_OVERLAY_TAG || rootDesc == BUBBLE_OVERLAY_TAG) {
                        continue
                    }
                    val pkg = winRoot.packageName?.toString().orEmpty()
                    if (pkg.isBlank()) {
                        continue
                    }
                    if (win.type == AccessibilityWindowInfo.TYPE_SYSTEM && pkg == "com.android.systemui" && !win.isActive) {
                        continue
                    }

                    val isSensitive = ScreenSafetyGate.isSensitivePackage(pkg)
                    val shouldKeep = result.isEmpty() ||
                        isSensitive ||
                        (result.size < maxWindows && (win.isActive || pkg == primaryPkg || win.type == AccessibilityWindowInfo.TYPE_SYSTEM))
                    if (shouldKeep) {
                        if (result.isEmpty()) primaryPkg = pkg
                        result.add(winRoot)
                        kept = true
                    }
                } finally {
                    if (!kept) safeRecycle(winRoot)
                }
            }
        } catch (t: Throwable) {
            recycleAll(result)
            throw t
        }

        if (result.isNotEmpty()) return result

        val activeRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return emptyList()
        val desc = activeRoot.contentDescription?.toString().orEmpty()
        if (desc == SKYDIVE_OVERLAY_TAG || desc == BUBBLE_OVERLAY_TAG) {
            safeRecycle(activeRoot)
            return emptyList()
        }
        return listOf(activeRoot)
    }

    private fun findSensitivePackage(roots: List<AccessibilityNodeInfo>): String? {
        for (root in roots) {
            val pkg = root.packageName?.toString().orEmpty()
            if (ScreenSafetyGate.isSensitivePackage(pkg)) return pkg
        }
        return null
    }

    private fun recycleAll(nodes: List<AccessibilityNodeInfo>) {
        for (node in nodes) {
            safeRecycle(node)
        }
    }

    private fun findMatchingNode(root: AccessibilityNodeInfo, locator: NodeLocator): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var best: AccessibilityNodeInfo? = null
        var bestScore = 0
        var visited = 0
        val tempRect = Rect()

        while (queue.isNotEmpty() && visited < MAX_VISITED_NODES) {
            val node = queue.removeFirst()
            visited++
            var keep = false
            try {
                val nodeClass = node.className?.toString().orEmpty()
                val classMatches = locator.className.isBlank() || nodeClass == locator.className
                if (classMatches) {
                    node.getBoundsInScreen(tempRect)
                    var score = 0
                    val boundsExact = tempRect == locator.bounds
                    val boundsClose = !boundsExact &&
                        kotlin.math.abs(tempRect.left - locator.bounds.left) <= 12 &&
                        kotlin.math.abs(tempRect.top - locator.bounds.top) <= 12 &&
                        kotlin.math.abs(tempRect.right - locator.bounds.right) <= 12 &&
                        kotlin.math.abs(tempRect.bottom - locator.bounds.bottom) <= 12
                    val idExact = locator.viewId.isNotBlank() && node.viewIdResourceName == locator.viewId
                    val textExact = locator.text.isNotBlank() && !node.isPassword && node.text?.toString()?.trim() == locator.text
                    val descExact = locator.contentDesc.isNotBlank() && !node.isPassword && node.contentDescription?.toString()?.trim() == locator.contentDesc

                    if (boundsExact) score += 8
                    else if (boundsClose) score += 6
                    if (idExact) score += 6
                    if (textExact) score += 5
                    if (descExact) score += 5
                    if (locator.isEditable && node.isEditable) score += 2
                    if (locator.isClickable && node.isClickable) score += 1

                    // Prevent bounds-only false match when node id, text, or contentDesc actively disagrees
                    val hasDisagreeingId = locator.viewId.isNotBlank() && !node.viewIdResourceName.isNullOrBlank() && !idExact
                    val hasDisagreeingText = locator.text.isNotBlank() && !node.isPassword && !node.text.isNullOrBlank() && !textExact
                    val hasDisagreeingDesc = locator.contentDesc.isNotBlank() && !node.isPassword && !node.contentDescription.isNullOrBlank() && !descExact
                    val acceptable = score >= 8 && !hasDisagreeingId && !hasDisagreeingText && !hasDisagreeingDesc &&
                        (idExact || textExact || descExact ||
                            (boundsExact && locator.text.isBlank() && locator.viewId.isBlank() && locator.contentDesc.isBlank()))

                    if (acceptable && score > bestScore) {
                        if (best != null && best !== root) safeRecycle(best)
                        best = node
                        bestScore = score
                        keep = true
                    }
                }

                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.addLast(it) }
                }
            } finally {
                if (!keep && node !== root) {
                    safeRecycle(node)
                }
            }
        }
        while (queue.isNotEmpty()) {
            val leftover = queue.removeFirst()
            if (leftover !== root) safeRecycle(leftover)
        }
        return best
    }

    private fun findBestScrollable(
        root: AccessibilityNodeInfo,
        isVertical: Boolean,
        minVerticalHeightPx: Int
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        var visited = 0
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L
        val tempRect = Rect()
        try {
            queue.add(root)
            while (queue.isNotEmpty() && visited < MAX_VISITED_NODES) {
                val node = queue.removeFirst()
                visited++
                var keep = false
                try {
                    if (node.isScrollable && node.isVisibleToUser) {
                        node.getBoundsInScreen(tempRect)
                        val w = tempRect.width().coerceAtLeast(0)
                        val h = tempRect.height().coerceAtLeast(0)
                        val orientationOk = if (isVertical) h >= minVerticalHeightPx else w > h
                        val area = w.toLong() * h.toLong()
                        if (orientationOk && area > bestArea) {
                            if (best != null && best !== root) safeRecycle(best)
                            best = node
                            bestArea = area
                            keep = true
                        }
                    }
                    for (i in 0 until node.childCount) {
                        node.getChild(i)?.let { queue.addLast(it) }
                    }
                } finally {
                    if (!keep && node !== root) safeRecycle(node)
                }
            }
            return best
        } catch (t: Throwable) {
            if (best != null && best !== root) safeRecycle(best)
            throw t
        } finally {
            while (queue.isNotEmpty()) {
                val leftover = queue.removeFirst()
                if (leftover !== root) safeRecycle(leftover)
            }
        }
    }

    private fun isLivePasswordNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return true
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString().orEmpty()
        } else {
            ""
        }
        return ScreenSafetyGate.isPasswordMetadata(
            text = node.text?.toString().orEmpty(),
            contentDescription = node.contentDescription?.toString().orEmpty(),
            hintText = hint,
            viewIdResourceName = node.viewIdResourceName.orEmpty()
        )
    }

    // Use physical screen bounds (including nav/status bars) so coordinates match takeScreenshot & dispatchGesture
    private fun getRealScreenSize(): Pair<Int, Int> {
        try {
            val wm = getSystemService(WindowManager::class.java)
            if (wm != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bounds = wm.maximumWindowMetrics.bounds
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        return bounds.width() to bounds.height()
                    }
                } else {
                    val real = DisplayMetrics()
                    @Suppress("DEPRECATION")
                    wm.defaultDisplay?.getRealMetrics(real)
                    if (real.widthPixels > 0 && real.heightPixels > 0) {
                        return real.widthPixels to real.heightPixels
                    }
                }
            }
        } catch (_: Exception) {}
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private suspend fun dispatchTapGesture(x: Float, y: Float, durationMs: Long = 60L): Boolean =
        suspendCancellableCoroutine { cont ->
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }
                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }

    private suspend fun dispatchHoldAndDragGesture(
        x1: Float, y1: Float, x2: Float, y2: Float, holdMs: Long, dragMs: Long
    ): Boolean {
        // Must reuse the exact dispatched StrokeDescription instance so Android continues the same pointer ID
        val holdPath = Path().apply { moveTo(x1, y1) }
        val holdStroke = GestureDescription.StrokeDescription(holdPath, 0L, holdMs, true)
        var dragDispatched = false
        val holdCompleted = try {
            suspendCancellableCoroutine<Boolean> { cont ->
                val holdGesture = GestureDescription.Builder().addStroke(holdStroke).build()
                val dispatched = dispatchGesture(
                    holdGesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }
                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null
                )
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } catch (e: CancellationException) {
            releaseContinuedStroke(holdStroke, x1, y1)
            throw e
        }
        if (!holdCompleted) return false
        return try {
            suspendCancellableCoroutine<Boolean> { cont ->
                val movePath = Path().apply {
                    moveTo(x1, y1)
                    lineTo(x2, y2)
                }
                val dragStroke = holdStroke.continueStroke(movePath, 0L, dragMs, false)
                val dragGesture = GestureDescription.Builder().addStroke(dragStroke).build()
                val dispatched = dispatchGesture(
                    dragGesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }
                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null
                )
                dragDispatched = dispatched
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } catch (e: CancellationException) {
            if (!dragDispatched) releaseContinuedStroke(holdStroke, x1, y1)
            throw e
        }
    }

    private fun releaseContinuedStroke(stroke: GestureDescription.StrokeDescription, x: Float, y: Float) {
        try {
            val endStroke = stroke.continueStroke(Path().apply { moveTo(x, y) }, 0L, 1L, false)
            dispatchGesture(GestureDescription.Builder().addStroke(endStroke).build(), null, null)
        } catch (_: Exception) {}
    }

    private suspend fun dispatchSwipeGesture(
        x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long
    ): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            },
            null
        )
        if (!dispatched && cont.isActive) {
            cont.resume(false)
        }
    }

    private fun safeRecycle(node: AccessibilityNodeInfo?) {
        if (node == null) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            try { node.recycle() } catch (_: Exception) {}
        }
    }

    private fun resolveKnownAppPackages(rawName: String): List<String> {
        val norm = WakeWordMatcher.stripDiacritics(rawName)
        return when (norm) {
            "zalo" -> listOf("com.zing.zalo")
            "messenger", "mess" -> listOf("com.facebook.orca", "com.facebook.mlite")
            "telegram", "tele" -> listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")
            "facebook", "fb" -> listOf("com.facebook.katana")
            "youtube", "yt" -> listOf("com.google.android.youtube")
            "chrome" -> listOf("com.android.chrome")
            "tiktok" -> listOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically")
            "cai dat", "settings", "setting" -> listOf("com.android.settings")
            "ban do", "maps", "google maps" -> listOf("com.google.android.apps.maps")
            "gmail", "mail" -> listOf("com.google.android.gm")
            else -> emptyList()
        }
    }

    companion object {
        private const val TAG = "AituScreenA11y"
        const val SKYDIVE_OVERLAY_TAG = "ORCA_SKYDIVE_OVERLAY"
        const val BUBBLE_OVERLAY_TAG = "ORCA_BUBBLE_OVERLAY"
        private const val MAX_VISITED_NODES = 1400
        private const val MAX_VISITED_NODES_PER_WINDOW = 900
        private const val MAX_CAPTURED_NODES = 120
        private const val MAX_DFS_DEPTH = 30
        private const val MAX_FOLD_VISITED_NODES = 60
        private const val MAX_MULTI_WINDOWS = 3
        private const val MIN_SCREENSHOT_INTERVAL_MS = 1100L
        private const val SCREENSHOT_TIMEOUT_MS = 5000L
        private val GENERIC_PACKAGE_TOKENS = setOf("com", "app", "pay", "org", "net", "pro", "one", "my")

        @Volatile
        var activeInstance: AituScreenAccessibilityService? = null
            private set

        fun isConnected(context: android.content.Context): Boolean {
            if (activeInstance != null) return true
            return isServiceEnabledInSettings(context)
        }

        fun isServiceEnabledInSettings(context: android.content.Context): Boolean {
            return try {
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ).orEmpty()
                val full = "${context.packageName}/${AituScreenAccessibilityService::class.java.name}"
                val short = "${context.packageName}/.${AituScreenAccessibilityService::class.java.simpleName}"
                enabled.split(':').any { entry ->
                    entry.equals(full, ignoreCase = true) || entry.equals(short, ignoreCase = true)
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
