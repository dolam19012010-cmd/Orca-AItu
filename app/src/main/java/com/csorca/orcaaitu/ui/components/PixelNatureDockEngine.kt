package com.csorca.orcaaitu.ui.components

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class OrcaSwimState {
    SWIMMING,
    FAST_SWIM,
    LEAPING
}

data class WaterLandingPrediction(
    val xTab: Float,
    val vxTabPerSec: Float
)

internal class OrcaSplashDroplet {
    var active: Boolean = false
    var xTab: Float = 0f
    var ySurfaceOffsetUnits: Float = 0f // negative = above water surface (1 unit == ~48dp leap scale)
    var vxTabPerSec: Float = 0f
    var vyUnitsPerSec: Float = 0f
    var life: Float = 0f
    var maxLife: Float = 0.45f
    var colorIndex: Int = 0
    var large: Boolean = false
}

internal class OrcaTrailParticle {
    var active: Boolean = false
    var xTab: Float = 0f
    var yUnits: Float = 0f
    var life: Float = 0f
}

internal class OrcaRipple {
    var active: Boolean = false
    var xTab: Float = 0f
    var radiusFraction: Float = 0f
    var alpha: Float = 0f
}

/**
 * Shared Model C1 Soft-Ink Pixel Orca (34x17 integer grid).
 * Tokens: '.' transparent, 'K' deep ink #0B1120, 'D' slate rim #273449,
 * 'W' pure white #FFFFFF, 'P' cool silver belly #E2E8F0.
 */
internal val ORCA_C1_GRID: Array<String> = arrayOf(
    "..............DK..................",
    ".............DKKK.................",
    ".............KKKKD................",
    "............DKKKKKD...............",
    "..D.........KKKKKKKKKKD...........",
    ".KKD......DKKKKKKKKKKKKKKD........",
    "DKKKD....KKKKKKKKKKWWWWKKKKD......",
    ".DKKKDDKKKKKKKKKKKWWWWWWKKKKD.....",
    "..DKKKKKKKKKKKKKKKWWWWWWKKKKKKD...",
    "...DKKKKKKKKKKKKKKKKKKKKKWWKKDK...",
    "....KKKKKKKKKPPPPPPPWWWWWWWWWWK...",
    "...DKKK..KKKKKPPPPWWWWWWWWWWKKD...",
    "..KKD.....DKKKWWWWWWWWWWWWKKD.....",
    "..KD.......DKKKWWKKKWWWWKKD.......",
    "............DKKKK.................",
    "...........DKKKD..................",
    "...........DKD...................."
)

internal const val ORCA_GRID_W = 34
internal const val ORCA_GRID_H = 17

/** Pre-flattened lookup grid (0=empty, 1=K, 2=D, 3=W, 4=P) for zero-allocation Canvas drawing. */
internal val ORCA_C1_CELLS: ByteArray = ByteArray(ORCA_GRID_W * ORCA_GRID_H).apply {
    for (y in 0 until ORCA_GRID_H) {
        val row = ORCA_C1_GRID[y]
        for (x in 0 until ORCA_GRID_W) {
            this[y * ORCA_GRID_W + x] = when (row[x]) {
                'K' -> 1
                'D' -> 2
                'W' -> 3
                'P' -> 4
                else -> 0
            }
        }
    }
}

/**
 * Creates a crisp upscaled Model C1 Orca bitmap (used by the collapsed floating bubble orb).
 */
fun createOrcaC1PixelBitmap(scale: Int = 3): Bitmap {
    val s = scale.coerceAtLeast(1)
    val w = ORCA_GRID_W * s
    val h = ORCA_GRID_H * s
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(w * h)
    for (gy in 0 until ORCA_GRID_H) {
        for (gx in 0 until ORCA_GRID_W) {
            val col = when (ORCA_C1_CELLS[gy * ORCA_GRID_W + gx].toInt()) {
                1 -> 0xFF0B1120.toInt()
                2 -> 0xFF273449.toInt()
                3 -> 0xFFFFFFFF.toInt()
                4 -> 0xFFE2E8F0.toInt()
                else -> 0
            }
            if (col == 0) continue
            for (dy in 0 until s) {
                val py = gy * s + dy
                for (dx in 0 until s) {
                    pixels[py * w + (gx * s + dx)] = col
                }
            }
        }
    }
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    return bmp
}

/**
 * Pure unit-testable physics engine for the Pixel Nature dock:
 * dual-spring rushing water stream + 3 tab ponds + flexible Model C1 Orca kinematics
 * with jump cooldown (`FAST_SWIM` fallback) and coupled ODE mid-air intercept solver.
 */
internal class PixelNatureDockEngine(initialTab: Int = 0) {
    private val clampedInit = initialTab.coerceIn(0, 2)

    var timeSec: Float = 0f
    var targetTab: Int = clampedInit
        private set
    var waterOmega: Float = 22f

    var waterHead: Float = clampedInit.toFloat()
    var waterHeadVel: Float = 0f
    var waterTail: Float = clampedInit.toFloat()
    var waterTailVel: Float = 0f

    val pondFill = floatArrayOf(0f, 0f, 0f).apply {
        this[clampedInit] = 1f
    }
    private val pondFillVel = floatArrayOf(0f, 0f, 0f)

    // Orca kinematics in normalized tab coordinates (0f..2f) horizontally and
    // normalized water-surface vertical coordinates (0f == waterline, negative == high above dock)
    var orcaXTab: Float = clampedInit.toFloat()
    var orcaYUnits: Float = 0.08f
    var orcaVxTabPerSec: Float = 0f
    var orcaVyUnitsPerSec: Float = 0f
    var orcaFacing: Int = 1
    var orcaBankScale: Float = 1f
    var orcaAngleRad: Float = 0f
    var orcaState: OrcaSwimState = OrcaSwimState.SWIMMING
    var orcaSwimPhase: Float = 0f
    var orcaArchCurvature: Float = 0f
    var leapCooldownSec: Float = 0f
    var redirectedMidAir: Boolean = false
    private var patrolPhase: Float = 0f
    private var lastTrailEmitSec: Float = 0f

    // Pre-allocated fixed pools for zero-GC splash, wake trail, and ripples
    val droplets = Array(28) { OrcaSplashDroplet() }
    val trail = Array(20) { OrcaTrailParticle() }
    val ripples = Array(6) { OrcaRipple() }
    private var dropletCursor = 0
    private var trailCursor = 0
    private var rippleCursor = 0

    companion object {
        const val LEAP_COOLDOWN_SEC = 1.65f
        const val SHORT_HOP_PROBABILITY = 0.12f
        private const val LEAP_GRAVITY_UNITS = 15.4f
        private const val LEAP_VY_FAR_UNITS = -6.15f
        private const val LEAP_VY_SHORT_UNITS = -4.48f
    }

    fun snapToTab(tab: Int) {
        val c = tab.coerceIn(0, 2)
        targetTab = c
        waterHead = c.toFloat()
        waterHeadVel = 0f
        waterTail = c.toFloat()
        waterTailVel = 0f
        for (i in 0..2) {
            pondFill[i] = if (i == c) 1f else 0f
            pondFillVel[i] = 0f
        }
        orcaXTab = c.toFloat()
        orcaYUnits = 0.08f
        orcaVxTabPerSec = 0f
        orcaVyUnitsPerSec = 0f
        orcaState = OrcaSwimState.SWIMMING
        orcaArchCurvature = 0f
        redirectedMidAir = false
    }

    fun onTargetTabChanged(newTab: Int, random01: Float = 0.5f) {
        val clamped = newTab.coerceIn(0, 2)
        val prevTarget = targetTab
        targetTab = clamped
        val distTabs = abs(clamped - orcaXTab)

        if (orcaState == OrcaSwimState.LEAPING) {
            if (clamped != prevTarget) {
                redirectedMidAir = true
                // Slight apex extension cushion when redirected mid-flight
                if (orcaVyUnitsPerSec > -0.7f && orcaYUnits < -0.3f) {
                    orcaVyUnitsPerSec -= 1.0f
                }
            }
            return
        }

        val allowShortHop = distTabs < 1.25f && distTabs > 0.35f && random01 < SHORT_HOP_PROBABILITY
        val wantLeap = (distTabs >= 1.25f || allowShortHop) && leapCooldownSec <= 0f

        if (wantLeap) {
            waterOmega = 22f
            orcaState = OrcaSwimState.LEAPING
            redirectedMidAir = false
            orcaVyUnitsPerSec = if (distTabs >= 1.25f) LEAP_VY_FAR_UNITS else LEAP_VY_SHORT_UNITS
            val estAirSec = (-2f * orcaVyUnitsPerSec) / LEAP_GRAVITY_UNITS
            val pred = solveFutureWaterLanding(
                head = waterHead,
                headVel = waterHeadVel,
                tail = waterTail,
                tailVel = waterTailVel,
                targetTab = clamped,
                omegaHead = waterOmega,
                dtTotalSec = estAirSec
            )
            orcaVxTabPerSec = (pred.xTab - orcaXTab) / max(0.32f, estAirSec)
            if (abs(orcaVxTabPerSec) > 0.05f) {
                orcaFacing = if (orcaVxTabPerSec >= 0f) 1 else -1
            }
            spawnSplash(orcaXTab, count = 16, power = 1.0f)
        } else if (distTabs >= 1.10f && leapCooldownSec > 0f) {
            // Recently landed -> energetic FAST_SWIM turbo sprint instead of spamming jumps
            waterOmega = 31f
            orcaState = OrcaSwimState.FAST_SWIM
        } else if (clamped != prevTarget) {
            waterOmega = 21f
            orcaState = OrcaSwimState.SWIMMING
        }
    }

    fun step(dtSec: Float, dragPosTab: Float? = null) {
        val dt = dtSec.coerceIn(0.001f, 0.033f)
        timeSec += dt
        if (leapCooldownSec > 0f) {
            leapCooldownSec = max(0f, leapCooldownSec - dt)
        }

        val activeTarget = dragPosTab?.coerceIn(0f, 2f) ?: targetTab.toFloat()
        val effectiveOmega = if (dragPosTab != null) 34f else waterOmega

        val sub = 4
        val sdt = dt / sub
        for (s in 0 until sub) {
            val (nh, nhv) = stepSpring(waterHead, waterHeadVel, activeTarget, effectiveOmega, 0.85f, sdt)
            waterHead = nh
            waterHeadVel = nhv

            val (nt, ntv) = stepSpring(waterTail, waterTailVel, waterHead, 14.5f, 0.91f, sdt)
            waterTail = nt
            waterTailVel = ntv

            val focusTab = if (dragPosTab != null) activeTarget.roundToInt().coerceIn(0, 2) else targetTab
            for (i in 0..2) {
                val hd = abs(waterHead - i)
                val td = abs(waterTail - i)
                val tf = if (i == focusTab && dragPosTab == null) {
                    when {
                        hd < 0.08f && td < 0.14f -> 1f
                        hd < 0.45f -> ((0.45f - hd) / 0.30f).coerceIn(0f, 1f)
                        else -> 0f
                    }
                } else if (dragPosTab != null && i == focusTab && hd < 0.30f) {
                    ((0.30f - hd) / 0.25f).coerceIn(0f, 0.72f)
                } else {
                    0f
                }
                val omegaPond = if (i == focusTab) 20f else 32f
                val (nf, nfv) = stepSpring(pondFill[i], pondFillVel[i], tf, omegaPond, 0.94f, sdt)
                pondFill[i] = nf.coerceIn(0f, 1.03f)
                pondFillVel[i] = nfv
            }

            if (orcaState == OrcaSwimState.SWIMMING || orcaState == OrcaSwimState.FAST_SWIM) {
                val isFast = orcaState == OrcaSwimState.FAST_SWIM
                val flowSpeed = abs(waterHeadVel)
                orcaArchCurvature *= 0.05f.pow(sdt)

                if (dragPosTab != null || flowSpeed > 0.22f || abs(waterHead - waterTail) > 0.07f) {
                    val followTab = if (isFast || dragPosTab != null) {
                        waterHead * 0.72f + waterTail * 0.28f
                    } else {
                        waterTail * 0.56f + waterHead * 0.44f
                    }
                    val (nx, nvx) = stepSpring(orcaXTab, orcaVxTabPerSec, followTab, if (isFast) 26f else 18f, 0.85f, sdt)
                    orcaXTab = nx
                    orcaVxTabPerSec = nvx
                    orcaSwimPhase += sdt * (if (isFast) 28f else 16f)
                    orcaYUnits = 0.08f + sin(orcaSwimPhase * 0.5f) * (if (isFast) 0.065f else 0.045f)
                    orcaAngleRad = (orcaVxTabPerSec * 0.065f).coerceIn(-0.20f, 0.20f)
                    if (abs(orcaVxTabPerSec) > 0.14f) {
                        orcaFacing = if (orcaVxTabPerSec >= 0f) 1 else -1
                    }
                    if (isFast && s == 0 && timeSec - lastTrailEmitSec >= 0.032f) {
                        lastTrailEmitSec = timeSec
                        spawnTrail(orcaXTab - orcaFacing * 0.14f, orcaYUnits - 0.04f)
                    }
                } else {
                    if (orcaState == OrcaSwimState.FAST_SWIM && abs(orcaVxTabPerSec) < 0.24f) {
                        orcaState = OrcaSwimState.SWIMMING
                    }
                    patrolPhase += sdt * 2.0f
                    orcaSwimPhase += sdt * 9.5f
                    val patrolX = targetTab.toFloat() + sin(patrolPhase) * 0.15f
                    val (nx, nvx) = stepSpring(orcaXTab, orcaVxTabPerSec, patrolX, 11f, 0.90f, sdt)
                    orcaXTab = nx
                    orcaVxTabPerSec = nvx
                    orcaYUnits = 0.10f + cos(patrolPhase * 2f) * 0.04f
                    orcaAngleRad = cos(patrolPhase) * 0.06f
                    if (abs(orcaVxTabPerSec) > 0.03f) {
                        orcaFacing = if (orcaVxTabPerSec >= 0f) 1 else -1
                    }
                }
            } else if (orcaState == OrcaSwimState.LEAPING) {
                val gEff = if (redirectedMidAir && orcaVyUnitsPerSec > -0.7f) {
                    LEAP_GRAVITY_UNITS * 0.80f
                } else {
                    LEAP_GRAVITY_UNITS
                }
                val disc = max(0f, orcaVyUnitsPerSec * orcaVyUnitsPerSec + 2f * gEff * (0f - orcaYUnits))
                val remSec = max(0.05f, (-orcaVyUnitsPerSec + sqrt(disc)) / gEff)
                val futureWater = solveFutureWaterLanding(
                    head = waterHead,
                    headVel = waterHeadVel,
                    tail = waterTail,
                    tailVel = waterTailVel,
                    targetTab = targetTab,
                    omegaHead = waterOmega,
                    dtTotalSec = remSec
                )
                val neededVx = ((futureWater.xTab - orcaXTab) / remSec).coerceIn(-4.8f, 4.8f)
                val steerRate = if (redirectedMidAir) 16.0f else 10.5f
                orcaVxTabPerSec += (neededVx - orcaVxTabPerSec) * min(1f, steerRate * sdt)

                orcaVyUnitsPerSec += gEff * sdt
                orcaXTab += orcaVxTabPerSec * sdt
                orcaYUnits += orcaVyUnitsPerSec * sdt

                if (abs(orcaVxTabPerSec) > 0.15f) {
                    orcaFacing = if (orcaVxTabPerSec >= 0f) 1 else -1
                }
                val targetAngle = atan2(
                    orcaVyUnitsPerSec * 0.28f,
                    max(0.35f, abs(orcaVxTabPerSec))
                ) * orcaFacing
                orcaAngleRad += (targetAngle - orcaAngleRad) * min(1f, 16f * sdt)
                val targetArch = (4.0f + abs(orcaVyUnitsPerSec) * 0.35f).coerceIn(3.0f, 5.8f)
                orcaArchCurvature += (targetArch - orcaArchCurvature) * min(1f, 12f * sdt)
                orcaSwimPhase += sdt * 14f

                if (s == 0 && timeSec - lastTrailEmitSec >= 0.032f) {
                    lastTrailEmitSec = timeSec
                    spawnTrail(orcaXTab - orcaFacing * 0.11f, orcaYUnits + 0.04f)
                }

                if (orcaYUnits >= 0f && orcaVyUnitsPerSec > 0f) {
                    orcaYUnits = 0.08f
                    orcaVyUnitsPerSec = 0f
                    orcaVxTabPerSec = orcaVxTabPerSec * 0.45f + futureWater.vxTabPerSec * 0.55f
                    orcaState = OrcaSwimState.SWIMMING
                    leapCooldownSec = LEAP_COOLDOWN_SEC
                    redirectedMidAir = false
                    spawnSplash(orcaXTab, count = 18, power = 1.1f)
                }
            }

            // Smooth 3D bank roll turn (never snaps in 1 frame)
            orcaBankScale += (orcaFacing.toFloat() - orcaBankScale) * min(1f, 18f * sdt)
        }

        // Update droplets, ripples, trail in place (zero allocations)
        for (d in droplets) {
            if (!d.active) continue
            d.life += dt
            if (d.life >= d.maxLife) {
                d.active = false
            } else {
                d.vyUnitsPerSec += 12.1f * dt
                d.xTab += d.vxTabPerSec * dt
                d.ySurfaceOffsetUnits += d.vyUnitsPerSec * dt
            }
        }
        for (r in ripples) {
            if (!r.active) continue
            r.radiusFraction += 0.9f * dt
            r.alpha -= 1.55f * dt
            if (r.alpha <= 0.02f) r.active = false
        }
        for (tr in trail) {
            if (!tr.active) continue
            tr.life += dt
            if (tr.life >= 0.28f) tr.active = false
        }
    }

    private fun spawnSplash(xTab: Float, count: Int, power: Float) {
        val actualCount = count.coerceAtMost(droplets.size)
        for (i in 0 until actualCount) {
            val slot = droplets[dropletCursor]
            dropletCursor = (dropletCursor + 1) % droplets.size
            val frac = i.toFloat() / max(1, actualCount - 1)
            val angle = -PI.toFloat() * (0.14f + 0.72f * frac) + sin(i * 19f + timeSec * 40f) * 0.14f
            val speed = (1.85f + ((i * 37) % 19) * 0.095f) * power
            slot.active = true
            slot.xTab = xTab + sin(i * 7f) * 0.06f
            slot.ySurfaceOffsetUnits = -0.04f
            slot.vxTabPerSec = cos(angle) * speed * 0.56f
            slot.vyUnitsPerSec = sin(angle) * speed * 1.65f
            slot.life = 0f
            slot.maxLife = 0.40f + ((i * 13) % 24) * 0.01f
            slot.colorIndex = i % 4
            slot.large = (i % 3 == 0)
        }
        val rip = ripples[rippleCursor]
        rippleCursor = (rippleCursor + 1) % ripples.size
        rip.active = true
        rip.xTab = xTab
        rip.radiusFraction = 0.16f
        rip.alpha = 0.90f
    }

    private fun spawnTrail(xTab: Float, yUnits: Float) {
        val tr = trail[trailCursor]
        trailCursor = (trailCursor + 1) % trail.size
        tr.active = true
        tr.xTab = xTab
        tr.yUnits = yUnits
        tr.life = 0f
    }

    fun solveFutureWaterLanding(
        head: Float,
        headVel: Float,
        tail: Float,
        tailVel: Float,
        targetTab: Int,
        omegaHead: Float,
        dtTotalSec: Float
    ): WaterLandingPrediction {
        val steps = 8
        val dt = max(0.001f, dtTotalSec / steps)
        var h = head
        var hv = headVel
        var tl = tail
        var tlv = tailVel
        val target = targetTab.toFloat()
        for (i in 0 until steps) {
            val (nh, nhv) = stepSpring(h, hv, target, omegaHead, 0.85f, dt)
            h = nh
            hv = nhv
            val (nt, ntv) = stepSpring(tl, tlv, h, 14.5f, 0.91f, dt)
            tl = nt
            tlv = ntv
        }
        val predX = (h * 0.65f + tl * 0.35f).coerceIn(-0.15f, 2.15f)
        return WaterLandingPrediction(xTab = predX, vxTabPerSec = hv)
    }

    private fun stepSpring(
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
        val inv = 1f / (f + hhoo)
        return ((f * x + dt * v + hhoo * target) * inv) to ((v + hoo * (target - x)) * inv)
    }
}
