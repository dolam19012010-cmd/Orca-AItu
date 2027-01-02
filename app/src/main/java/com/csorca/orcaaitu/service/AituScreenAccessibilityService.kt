package com.csorca.orcaaitu.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.csorca.orcaaitu.domain.screenagent.ActionOutcome
import com.csorca.orcaaitu.domain.screenagent.ResolvedAppTarget
import com.csorca.orcaaitu.domain.screenagent.ScreenBounds
import com.csorca.orcaaitu.domain.screenagent.ScreenController
import com.csorca.orcaaitu.domain.screenagent.ScreenSafetyGate
import com.csorca.orcaaitu.domain.screenagent.ScreenSnapshot
import com.csorca.orcaaitu.domain.screenagent.ScreenUiNode
import com.csorca.orcaaitu.domain.screenagent.WakeWordMatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.ArrayDeque
import java.util.Locale
import kotlin.coroutines.resume

/**
 * AccessibilityService powering Orca Skydive real-time screen reading and interaction.
 *
 * Strict invariants:
 * - Excludes OrcaAuto's own overlay windows (ORCA_SKYDIVE_OVERLAY / ORCA_BUBBLE_OVERLAY).
 * - Recycles every temporary AccessibilityNodeInfo on API < 34 (zero binder leaks).
 * - Never exposes raw password characters (`isPassword == true` redacts text & contentDescription).
 * - Performs live TOCTOU safety checks right before clickNode / typeText / tap gesture fallback.
 */
class AituScreenAccessibilityService : AccessibilityService(), ScreenController {

    private val snapshotLock = Any()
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
        // Pull-based capture keeps idle scrolling overhead near zero.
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
        val root = acquireTargetAppRoot() ?: return null
        return try {
            root.packageName?.toString()
        } finally {
            safeRecycle(root)
        }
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
        val root = acquireTargetAppRoot() ?: return null
        val pkgName = root.packageName?.toString().orEmpty()
        val dm = resources.displayMetrics
        val screenWidth = dm.widthPixels
        val screenHeight = dm.heightPixels
        val nodes = ArrayList<ScreenUiNode>(64)
        val locators = LinkedHashMap<Int, NodeLocator>(64)

        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        try {
            stack.addLast(root to 0)
            var visited = 0
            var nextId = 1

            while (stack.isNotEmpty() && visited < MAX_VISITED_NODES && nodes.size < MAX_CAPTURED_NODES) {
                val (node, depth) = stack.removeLast()
                visited++
                try {
                    if (!node.isVisibleToUser) continue

                    val rawDesc = node.contentDescription?.toString().orEmpty()
                    if (rawDesc == SKYDIVE_OVERLAY_TAG || rawDesc == BUBBLE_OVERLAY_TAG) {
                        continue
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
                    val rawText = if (isPassword) "" else node.text?.toString().orEmpty()
                    val safeDesc = if (isPassword) "" else rawDesc
                    val hintText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        node.hintText?.toString().orEmpty().trim()
                    } else {
                        ""
                    }
                    val className = node.className?.toString().orEmpty()
                    val viewId = node.viewIdResourceName.orEmpty()
                    val isClickable = node.isClickable
                    val isEditable = node.isEditable
                    val isScrollable = node.isScrollable
                    val isCheckable = node.isCheckable
                    val isChecked = node.isChecked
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
                            isPassword || nodeDisplayText.isNotBlank() || safeDesc.isNotBlank() || hintText.isNotBlank()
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
                                isPassword = isPassword
                            )
                        )
                        // CRITICAL: keep ORIGINAL container text/contentDesc (NOT folded child label) so findMatchingNode never rejects due to hasDisagreeingText
                        locators[id] = NodeLocator(
                            packageName = pkgName,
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
            safeRecycle(root)
        }

        val snapshot = ScreenSnapshot(
            packageName = pkgName,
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

        val root = acquireTargetAppRoot()
            ?: return ActionOutcome(false, "Không đọc được cửa sổ hiện tại.")

        val livePkg = root.packageName?.toString().orEmpty()
        var allowGestureFallback = false
        try {
            // Live TOCTOU guard: ALWAYS refuse blind tap if foreground app changed
            if (locator.packageName.isNotBlank() && livePkg != locator.packageName) {
                return ActionOutcome(false, "Màn hình đã đổi ứng dụng sang $livePkg, đã dừng bấm để an toàn.")
            }
            if (!allowSensitive && ScreenSafetyGate.isSensitivePackage(livePkg)) {
                return ActionOutcome(false, "Đang ở ứng dụng ngân hàng/ví ($livePkg), cần xác nhận lại trước khi bấm.")
            }

            val target = findMatchingNode(root, locator)
            if (target != null) {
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
                        if (current.isClickable && current.isEnabled) {
                            if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                                return ActionOutcome(true, "Đã chạm mục #$id.")
                            }
                        }
                        val parent = current.parent
                        if (current !== target && current !== root) {
                            safeRecycle(current)
                        }
                        current = parent
                        depth++
                    }
                    if (current != null && current !== target && current !== root) {
                        safeRecycle(current)
                    }
                    allowGestureFallback = true
                } finally {
                    if (target !== root) safeRecycle(target)
                }
            }
        } finally {
            safeRecycle(root)
        }

        // Only allow coordinate tap fallback when target was verified on the SAME live safe app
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
        val root = acquireTargetAppRoot()
        if (root == null && !allowSensitive) {
            return ActionOutcome(false, "Không đọc được cửa sổ hiện tại, đã dừng chạm để an toàn.")
        }
        if (root != null) {
            try {
                val livePkg = root.packageName?.toString().orEmpty()
                if (!allowSensitive && ScreenSafetyGate.isSensitivePackage(livePkg)) {
                    return ActionOutcome(false, "Đang ở ứng dụng ngân hàng/ví ($livePkg), cần xác nhận lại trước khi chạm tọa độ.")
                }
                if (!allowSensitive && hasLivePasswordNodeAt(root, x, y)) {
                    return ActionOutcome(false, "Tọa độ ($x,$y) nằm trên ô mật khẩu/PIN/OTP, đã dừng để an toàn.")
                }
            } finally {
                safeRecycle(root)
            }
        }
        val dm = resources.displayMetrics
        if (x < 0 || y < 0 || x >= dm.widthPixels || y >= dm.heightPixels) {
            return ActionOutcome(false, "Tọa độ ($x,$y) nằm ngoài màn hình (${dm.widthPixels}x${dm.heightPixels}).")
        }
        val tapped = dispatchTapGesture(x.toFloat(), y.toFloat())
        return if (tapped) {
            ActionOutcome(true, "Đã chạm tọa độ ($x,$y).")
        } else {
            ActionOutcome(false, "Không thể chạm tọa độ ($x,$y).")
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

        // Only tap-to-focus when a verified live safe enabled node rejected ACTION_SET_TEXT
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
        val root = acquireTargetAppRoot() ?: return SetTextResult.FAILED
        return try {
            val livePkg = root.packageName?.toString().orEmpty()
            if (locator.packageName.isNotBlank() && livePkg != locator.packageName) {
                return SetTextResult.APP_CHANGED
            }
            if (!allowSensitive && ScreenSafetyGate.isSensitivePackage(livePkg)) {
                return SetTextResult.BLOCKED_SAFETY
            }
            val target = findMatchingNode(root, locator) ?: return SetTextResult.FAILED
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
                SetTextResult.OK
            } finally {
                if (target !== root) safeRecycle(target)
            }
        } finally {
            safeRecycle(root)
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
        val dm = resources.displayMetrics
        val minVerticalHeightPx = (dm.heightPixels * 0.25f).toInt()

        val root = acquireTargetAppRoot()
        if (root != null) {
            try {
                val livePkg = root.packageName?.toString().orEmpty()
                if (!allowSensitive && ScreenSafetyGate.isSensitivePackage(livePkg)) {
                    return ActionOutcome(false, "Đang ở ứng dụng ngân hàng/ví ($livePkg), đã dừng cuộn để an toàn.")
                }
                if (!isHorizontal) {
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
            } finally {
                safeRecycle(root)
            }
        }

        val (startX, startY, endX, endY, label) = if (isHorizontal) {
            val cy = dm.heightPixels * 0.5f
            if (isLeft) {
                arrayOf(dm.widthPixels * 0.80f, cy, dm.widthPixels * 0.20f, cy, "Đã vuốt trái.")
            } else {
                arrayOf(dm.widthPixels * 0.20f, cy, dm.widthPixels * 0.80f, cy, "Đã vuốt phải.")
            }
        } else {
            val cx = dm.widthPixels * 0.5f
            if (isUp) {
                arrayOf(cx, dm.heightPixels * 0.30f, cx, dm.heightPixels * 0.72f, "Đã vuốt cuộn lên.")
            } else {
                arrayOf(cx, dm.heightPixels * 0.72f, cx, dm.heightPixels * 0.28f, "Đã vuốt cuộn xuống.")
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

        // 1) Known Vietnamese/English aliases
        for (pkg in resolveKnownAppPackages(query)) {
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                return ResolvedAppTarget(pkg, query)
            }
        }

        // 2) Exact package name
        if (pm.getLaunchIntentForPackage(query) != null) {
            return ResolvedAppTarget(query, query)
        }

        // 3) Launcher activity lookup (cache label once per entry to avoid duplicate Binder calls)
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

        // Exact label or package match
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

    private fun acquireTargetAppRoot(): AccessibilityNodeInfo? {
        val allWindows = try {
            windows
        } catch (_: Exception) {
            emptyList()
        }

        // Prefer active non-overlay application/system-dialog window ordered by layer
        val candidates = allWindows
            .filter {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
                    it.type == AccessibilityWindowInfo.TYPE_SYSTEM
            }
            .sortedWith(compareByDescending<AccessibilityWindowInfo> { it.isActive }.thenByDescending { it.layer })

        for (win in candidates) {
            val winRoot = try { win.root } catch (_: Exception) { null } ?: continue
            val rootDesc = winRoot.contentDescription?.toString().orEmpty()
            if (rootDesc == SKYDIVE_OVERLAY_TAG || rootDesc == BUBBLE_OVERLAY_TAG) {
                safeRecycle(winRoot)
                continue
            }
            val pkg = winRoot.packageName?.toString().orEmpty()
            // Skip Android system UI status/nav bar windows unless no other window exists
            if (win.type == AccessibilityWindowInfo.TYPE_SYSTEM && pkg == "com.android.systemui" && !win.isActive) {
                safeRecycle(winRoot)
                continue
            }
            if (pkg.isNotBlank()) {
                return winRoot
            }
            safeRecycle(winRoot)
        }

        val activeRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return null
        val desc = activeRoot.contentDescription?.toString().orEmpty()
        if (desc == SKYDIVE_OVERLAY_TAG || desc == BUBBLE_OVERLAY_TAG) {
            safeRecycle(activeRoot)
            return null
        }
        return activeRoot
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
                    val idExact = locator.viewId.isNotBlank() && node.viewIdResourceName == locator.viewId
                    val textExact = locator.text.isNotBlank() && !node.isPassword && node.text?.toString()?.trim() == locator.text
                    val descExact = locator.contentDesc.isNotBlank() && !node.isPassword && node.contentDescription?.toString()?.trim() == locator.contentDesc

                    if (boundsExact) score += 8
                    if (idExact) score += 6
                    if (textExact) score += 5
                    if (descExact) score += 5
                    if (locator.isEditable && node.isEditable) score += 2
                    if (locator.isClickable && node.isClickable) score += 1

                    // Prevent bounds-only false match when node text or viewId actively disagrees
                    val hasDisagreeingId = locator.viewId.isNotBlank() && !node.viewIdResourceName.isNullOrBlank() && !idExact
                    val hasDisagreeingText = locator.text.isNotBlank() && !node.isPassword && !node.text.isNullOrBlank() && !textExact
                    val acceptable = score >= 8 && !hasDisagreeingId && !hasDisagreeingText &&
                        (idExact || textExact || descExact || (boundsExact && (locator.text.isBlank() && locator.viewId.isBlank())))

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

    private suspend fun dispatchTapGesture(x: Float, y: Float): Boolean =
        suspendCancellableCoroutine { cont ->
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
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
        private const val MAX_VISITED_NODES = 900
        private const val MAX_CAPTURED_NODES = 120
        private const val MAX_DFS_DEPTH = 24
        private const val MAX_FOLD_VISITED_NODES = 60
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
