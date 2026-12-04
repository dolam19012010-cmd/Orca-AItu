package com.csorca.orcaaitu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

internal const val FLUID_DOCK_DRAG_ENGAGE_THRESHOLD = 0.12f

/**
 * Ignores tiny horizontal pager jitter during vertical scrolling in a list.
 * Once engaged past [FLUID_DOCK_DRAG_ENGAGE_THRESHOLD], hysteresis keeps the drag
 * active until [rawDragging] ends.
 */
internal fun resolveFluidDockDragEngaged(
    rawDragging: Boolean,
    wasEngaged: Boolean,
    pagerPosition: Float,
    anchorTab: Int
): Boolean {
    if (!rawDragging) return false
    if (wasEngaged) return true
    return abs(pagerPosition - anchorTab.toFloat()) >= FLUID_DOCK_DRAG_ENGAGE_THRESHOLD
}

internal fun resolveDockTabIndex(xPx: Float, totalWidthPx: Float, tabCount: Int = 3): Int {
    if (totalWidthPx <= 0f || tabCount <= 1) return 0
    val slotWidth = totalWidthPx / tabCount
    return (xPx / slotWidth).toInt().coerceIn(0, tabCount - 1)
}

internal fun resolveDockScrubPosition(xPx: Float, totalWidthPx: Float, tabCount: Int = 3): Float {
    if (totalWidthPx <= 0f || tabCount <= 1) return 0f
    val slotWidth = totalWidthPx / tabCount
    return ((xPx / slotWidth) - 0.5f).coerceIn(0f, (tabCount - 1).toFloat())
}

private class FluidDockDragLatch {
    var engaged: Boolean = false

    fun update(rawDragging: Boolean, pagerPosition: Float, anchorTab: Int): Boolean {
        engaged = resolveFluidDockDragEngaged(rawDragging, engaged, pagerPosition, anchorTab)
        return engaged
    }
}

private data class FluidDockLoopKey(
    val selected: Int,
    val dragging: Boolean,
    val pressed: Boolean,
    val scrubbing: Boolean
)

private class DockTouchState {
    var isPressed by mutableStateOf(false)
    var isScrubbing by mutableStateOf(false)
    var touchTabPos by mutableFloatStateOf(0f)
}

private class FluidSpringState(initialTab: Int) {
    var headPos by mutableFloatStateOf(initialTab.toFloat())
    var headVel = 0f
    var tailPos by mutableFloatStateOf(initialTab.toFloat())
    var tailVel = 0f
    val slotFill = floatArrayOf(0f, 0f, 0f).apply {
        this[initialTab.coerceIn(0, 2)] = 1f
    }
    val slotFillVel = floatArrayOf(0f, 0f, 0f)
    var animTick by mutableLongStateOf(0L)

    fun isSettled(targetTab: Int): Boolean {
        if (abs(headPos - targetTab) >= 0.004f) return false
        if (abs(tailPos - targetTab) >= 0.004f) return false
        if (slotFill[targetTab] <= 0.985f) return false
        for (i in 0..2) {
            if (i != targetTab && slotFill[i] >= 0.015f) return false
        }
        return true
    }
}

private fun stepDampedSpring(
    x: Float,
    v: Float,
    target: Float,
    omega: Float,
    zeta: Float,
    dt: Float
): Pair<Float, Float> {
    val f = 1f + 2f * dt * zeta * omega
    val oo = omega * omega
    val hoo = dt * oo
    val hhoo = dt * hoo
    val detInv = 1f / (f + hhoo)
    val detX = f * x + dt * v + hhoo * target
    val detV = v + hoo * (target - x)
    return (detX * detInv) to (detV * detInv)
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Unrounded full-width bottom dock with interruptible Dual-Spring viscous suction indicator
 * filling flush 100% of the active 1/3 slot with zero corners or border outline.
 */
@Composable
fun FluidBottomDock(
    selectedTabIndex: Int,
    pagerPosition: Float,
    isUserDraggingPager: Boolean,
    showSettingsBadge: Boolean,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    val clampedSelected = selectedTabIndex.coerceIn(0, 2)
    val clampedPagerPos = pagerPosition.coerceIn(0f, 2f)
    val dragLatch = remember { FluidDockDragLatch() }
    val effectiveDragging = dragLatch.update(isUserDraggingPager, clampedPagerPos, clampedSelected)
    val touchState = remember { DockTouchState() }

    val currentSelected by rememberUpdatedState(clampedSelected)
    val currentPagerPos by rememberUpdatedState(clampedPagerPos)
    val currentEffectiveDragging by rememberUpdatedState(effectiveDragging)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    val spring = remember { FluidSpringState(clampedSelected) }

    val unionPath = remember { Path() }
    val blobPath = remember { Path() }
    val auxPath = remember { Path() }

    LaunchedEffect(isPixelNature) {
        if (isPixelNature) return@LaunchedEffect
        snapshotFlow {
            FluidDockLoopKey(
                selected = currentSelected,
                dragging = currentEffectiveDragging,
                pressed = touchState.isPressed,
                scrubbing = touchState.isScrubbing
            )
        }
            .collectLatest { key ->
                if (!key.dragging && !key.pressed && !key.scrubbing && spring.isSettled(key.selected)) {
                    return@collectLatest
                }
                var lastNanos = 0L
                while (true) {
                    val done = withFrameNanos { frameNanos ->
                        val dt = if (lastNanos == 0L) {
                            1f / 60f
                        } else {
                            ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                        }
                        lastNanos = frameNanos

                        val isGrabbed = currentEffectiveDragging || touchState.isScrubbing
                        val isPressedInPlace = touchState.isPressed && !touchState.isScrubbing && !currentEffectiveDragging
                        val activeTarget = when {
                            touchState.isScrubbing -> touchState.touchTabPos
                            currentEffectiveDragging -> currentPagerPos
                            else -> currentSelected.toFloat()
                        }
                        val focusTab = if (isGrabbed) {
                            kotlin.math.round(activeTarget).toInt().coerceIn(0, 2)
                        } else {
                            currentSelected
                        }

                        val substeps = 4
                        val sdt = dt / substeps
                        repeat(substeps) {
                            val (nh, nhv) = stepDampedSpring(spring.headPos, spring.headVel, activeTarget, 30f, 0.86f, sdt)
                            spring.headPos = nh
                            spring.headVel = nhv

                            val (nt, ntv) = stepDampedSpring(spring.tailPos, spring.tailVel, spring.headPos, 19.5f, 0.93f, sdt)
                            spring.tailPos = nt
                            spring.tailVel = ntv

                            for (i in 0..2) {
                                val dist = abs(spring.headPos - i)
                                val tailDist = abs(spring.tailPos - i)
                                val targetFill = if (i == focusTab && !isGrabbed && !isPressedInPlace) {
                                    when {
                                        dist < 0.05f && tailDist < 0.08f -> 1f
                                        dist < 0.42f -> ((0.42f - dist) / 0.28f).coerceIn(0f, 1f)
                                        else -> 0f
                                    }
                                } else {
                                    0f
                                }
                                val omegaFill = if (i == focusTab) 26f else 38f
                                val (nf, nfv) = stepDampedSpring(spring.slotFill[i], spring.slotFillVel[i], targetFill, omegaFill, 0.95f, sdt)
                                spring.slotFill[i] = nf.coerceIn(0f, 1.02f)
                                spring.slotFillVel[i] = nfv
                            }
                        }
                        spring.animTick = frameNanos
                        !currentEffectiveDragging && !touchState.isPressed && !touchState.isScrubbing &&
                            spring.isSettled(currentSelected)
                    }
                    if (done) {
                        spring.headPos = currentSelected.toFloat()
                        spring.headVel = 0f
                        spring.tailPos = currentSelected.toFloat()
                        spring.tailVel = 0f
                        for (i in 0..2) {
                            spring.slotFill[i] = if (i == currentSelected) 1f else 0f
                            spring.slotFillVel[i] = 0f
                        }
                        spring.animTick += 1L
                        break
                    }
                }
            }
    }

    val iconKinds = remember {
        listOf(AituIconKind.HISTORY, AituIconKind.NOTES, AituIconKind.SETTINGS)
    }

    val isInteractive = effectiveDragging || touchState.isPressed || touchState.isScrubbing

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.dockBackground)
            .navigationBarsPadding()
            .graphicsLayer { clip = false }
    ) {
        if (!isPixelNature) {
            HorizontalDivider(thickness = 0.8.dp, color = palette.dockTopLine)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .graphicsLayer { clip = false }
                .pointerInput(Unit) {
                    val slopPx = viewConfiguration.touchSlop
                    val verticalCancelMargin = 28.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val barWidth = size.width.toFloat()
                        val startTab = resolveDockTabIndex(down.position.x, barWidth)
                        var lastPos = down.position
                        touchState.isPressed = true
                        touchState.isScrubbing = false
                        touchState.touchTabPos = startTab.toFloat()
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                lastPos = change.position
                                if (!change.pressed) {
                                    if (!change.isConsumed &&
                                        lastPos.y in -verticalCancelMargin..(size.height + verticalCancelMargin)
                                    ) {
                                        val finalTab = resolveDockTabIndex(lastPos.x, barWidth)
                                        currentOnTabSelected(finalTab)
                                    }
                                    break
                                }
                                if (change.isConsumed) break
                                if (!touchState.isScrubbing && abs(lastPos.x - down.position.x) > slopPx) {
                                    touchState.isScrubbing = true
                                }
                                if (touchState.isScrubbing) {
                                    touchState.touchTabPos = resolveDockScrubPosition(lastPos.x, barWidth)
                                    change.consume()
                                }
                            }
                        } finally {
                            touchState.isPressed = false
                            touchState.isScrubbing = false
                        }
                    }
                }
        ) {
            if (isPixelNature) {
                val activeDragPos = when {
                    touchState.isScrubbing -> touchState.touchTabPos
                    effectiveDragging -> clampedPagerPos
                    else -> null
                }
                val focusTab = activeDragPos?.roundToInt()?.coerceIn(0, 2) ?: clampedSelected
                PixelNatureDockView(
                    selectedTabIndex = clampedSelected,
                    focusTab = focusTab,
                    dragTabPos = activeDragPos,
                    showSettingsBadge = showSettingsBadge,
                    onTabSelected = currentOnTabSelected
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                // Read animTick to bind frame invalidations without recomposing parent composables
                @Suppress("UNUSED_VARIABLE")
                val tick = spring.animTick

                val slotW = size.width / 3f
                val halfSlotW = slotW * 0.5f
                val barH = size.height
                val halfBarH = barH * 0.5f
                val fluidColor = palette.dockFluidColor

                if (!isInteractive && spring.isSettled(clampedSelected)) {
                    drawRect(
                        color = fluidColor,
                        topLeft = Offset(clampedSelected * slotW, 0f),
                        size = Size(slotW, barH)
                    )
                } else {
                    unionPath.reset()
                    val headX = (spring.headPos + 0.5f) * slotW
                    val tailX = (spring.tailPos + 0.5f) * slotW
                    val spanPx = abs(headX - tailX)
                    val velFactor = (abs(spring.headVel) / 7f).coerceIn(0f, 1f)

                    val headHW = (19f * density) + velFactor * (6f * density)
                    val headHH = (16f * density) - velFactor * (3f * density)
                    val tailHW = (14f * density) + spanPx * 0.14f
                    val tailHH = max(9.5f * density, (15f * density) - velFactor * (4.5f * density))

                    // 1. Lead droplet at head
                    blobPath.reset()
                    blobPath.addRoundRect(
                        RoundRect(
                            rect = Rect(
                                left = headX - headHW,
                                top = halfBarH - headHH,
                                right = headX + headHW,
                                bottom = halfBarH + headHH
                            ),
                            cornerRadius = CornerRadius(min(headHW, headHH), min(headHW, headHH))
                        )
                    )
                    unionPath.op(unionPath, blobPath, PathOperation.Union)

                    // 2. Concave hourglass suction bridge connecting tail -> head smoothly
                    if (spanPx > 3f) {
                        val minX = min(tailX, headX)
                        val maxX = max(tailX, headX)
                        val midX = (tailX + headX) * 0.5f
                        val rLeft = if (tailX <= headX) tailHH else headHH
                        val rRight = if (tailX <= headX) headHH else tailHH
                        val waistRatio = 1f - 0.52f * min(1f, spanPx / slotW)
                        val waistHalfH = min(rLeft, rRight) * waistRatio.coerceIn(0.36f, 0.92f)

                        auxPath.reset()
                        auxPath.addRoundRect(
                            RoundRect(
                                rect = Rect(
                                    left = tailX - tailHW,
                                    top = halfBarH - tailHH,
                                    right = tailX + tailHW,
                                    bottom = halfBarH + tailHH
                                ),
                                cornerRadius = CornerRadius(min(tailHW, tailHH), min(tailHW, tailHH))
                            )
                        )
                        unionPath.op(unionPath, auxPath, PathOperation.Union)

                        // Concave hourglass bridge band
                        blobPath.reset()
                        blobPath.moveTo(minX, halfBarH - rLeft)
                        blobPath.quadraticBezierTo(midX, halfBarH - waistHalfH, maxX, halfBarH - rRight)
                        blobPath.lineTo(maxX, halfBarH + rRight)
                        blobPath.quadraticBezierTo(midX, halfBarH + waistHalfH, minX, halfBarH + rLeft)
                        blobPath.close()
                        unionPath.op(unionPath, blobPath, PathOperation.Union)
                    }

                    // 3. Merge active draining/blooming 1/3 slot reservoirs (draining slides cleanly toward tailX)
                    val targetFocus = if (touchState.isScrubbing) {
                        kotlin.math.round(touchState.touchTabPos).toInt().coerceIn(0, 2)
                    } else {
                        clampedSelected
                    }
                    for (i in 0..2) {
                        val f = spring.slotFill[i]
                        if (f > 0.025f) {
                            val slotCx = (i + 0.5f) * slotW
                            val sCx = if (i != targetFocus || isInteractive) {
                                slotCx + (tailX - slotCx) * (1f - min(1f, f)).coerceAtLeast(0f).pow(0.72f)
                            } else {
                                slotCx
                            }
                            val baseHW = 11f * density
                            val baseHH = 11f * density
                            val fClamped = min(1f, f)
                            val sHW = baseHW + (halfSlotW - baseHW) * fClamped.pow(0.78f)
                            val sHH = baseHH + (halfBarH - baseHH) * smoothstep(0.05f, 0.92f, fClamped)
                            val sR = min(sHW, sHH) * (1f - smoothstep(0.68f, 0.99f, f))

                            auxPath.reset()
                            auxPath.addRoundRect(
                                RoundRect(
                                    rect = Rect(
                                        left = sCx - sHW,
                                        top = halfBarH - sHH,
                                        right = sCx + sHW,
                                        bottom = halfBarH + sHH
                                    ),
                                    cornerRadius = CornerRadius(sR, sR)
                                )
                            )
                            unionPath.op(unionPath, auxPath, PathOperation.Union)
                        }
                    }

                    drawPath(path = unionPath, color = fluidColor)
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                for (index in 0..2) {
                    val isCoveredByLiquid = run {
                        @Suppress("UNUSED_VARIABLE")
                        val tick = spring.animTick
                        val lo = min(spring.headPos, spring.tailPos) - 0.22f
                        val hi = max(spring.headPos, spring.tailPos) + 0.22f
                        (index >= lo && index <= hi) || spring.slotFill[index] > 0.36f
                    }
                    val isNearest = selectedTabIndex == index
                    val iconTint = when {
                        palette.isLight && !palette.isCustomWallpaper ->
                            if (isCoveredByLiquid) palette.dockIconActive
                            else if (isNearest) palette.accent
                            else palette.dockIconMuted
                        else ->
                            if (isCoveredByLiquid || isNearest) palette.dockIconActive
                            else palette.dockIconMuted
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                role = Role.Tab
                                selected = isNearest
                                onClick {
                                    currentOnTabSelected(index)
                                    true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AituVectorIcon(
                            kind = iconKinds[index],
                            tint = iconTint,
                            active = isNearest || isCoveredByLiquid,
                            size = 23.dp
                        )
                        if (index == 2 && showSettingsBadge) {
                            Box(
                                modifier = Modifier
                                    .offset(x = 12.dp, y = (-10).dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.rose)
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
