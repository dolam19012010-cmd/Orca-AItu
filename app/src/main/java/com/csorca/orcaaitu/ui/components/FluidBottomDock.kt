package com.csorca.orcaaitu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.unit.dp
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

private class FluidSpringState(initialTab: Int) {
    var headPos by mutableFloatStateOf(initialTab.toFloat())
    var headVel = 0f
    var tailPos by mutableFloatStateOf(initialTab.toFloat())
    var tailVel = 0f
    val slotFill = floatArrayOf(0f, 0f, 0f).apply {
        this[initialTab.coerceIn(0, 2)] = 1f
    }
    val slotFillVel = floatArrayOf(0f, 0f, 0f)
    var animTick by mutableFloatStateOf(0f)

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
    val currentSelected by rememberUpdatedState(selectedTabIndex.coerceIn(0, 2))
    val currentPagerPos by rememberUpdatedState(pagerPosition.coerceIn(0f, 2f))
    val currentDragging by rememberUpdatedState(isUserDraggingPager)

    val spring = remember { FluidSpringState(selectedTabIndex.coerceIn(0, 2)) }

    val unionPath = remember { Path() }
    val blobPath = remember { Path() }
    val auxPath = remember { Path() }

    LaunchedEffect(Unit) {
        snapshotFlow { currentSelected to currentDragging }
            .collectLatest { (targetTab, dragging) ->
                if (!dragging && spring.isSettled(targetTab)) return@collectLatest
                var lastNanos = 0L
                while (true) {
                    val done = withFrameNanos { frameNanos ->
                        val dt = if (lastNanos == 0L) {
                            1f / 60f
                        } else {
                            ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                        }
                        lastNanos = frameNanos

                        val activeTarget = if (currentDragging) currentPagerPos else currentSelected.toFloat()
                        val focusTab = if (currentDragging) {
                            kotlin.math.round(currentPagerPos).toInt().coerceIn(0, 2)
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
                                val targetFill = if (i == focusTab && !currentDragging) {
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
                        spring.animTick = frameNanos.toFloat()
                        !currentDragging && spring.isSettled(currentSelected)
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
                        spring.animTick += 1f
                        break
                    }
                }
            }
    }

    val iconKinds = remember {
        listOf(AituIconKind.HISTORY, AituIconKind.NOTES, AituIconKind.SETTINGS)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.dockBackground)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 0.8.dp, color = palette.dockTopLine)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Read animTick to bind frame invalidations without recomposing parent composables
                @Suppress("UNUSED_VARIABLE")
                val tick = spring.animTick

                val slotW = size.width / 3f
                val halfSlotW = slotW * 0.5f
                val barH = size.height
                val halfBarH = barH * 0.5f
                val fluidColor = palette.dockFluidColor

                if (!isUserDraggingPager && spring.isSettled(selectedTabIndex.coerceIn(0, 2))) {
                    val idx = selectedTabIndex.coerceIn(0, 2)
                    drawRect(
                        color = fluidColor,
                        topLeft = Offset(idx * slotW, 0f),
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
                    val targetFocus = selectedTabIndex.coerceIn(0, 2)
                    for (i in 0..2) {
                        val f = spring.slotFill[i]
                        if (f > 0.025f) {
                            val slotCx = (i + 0.5f) * slotW
                            val sCx = if (i != targetFocus || isUserDraggingPager) {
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
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onTabSelected(index) }
                            ),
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
