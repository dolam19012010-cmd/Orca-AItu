package com.csorca.orcaaitu.ui.theme

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin 16-bit pixel-art rasterizer for the PIXEL_NATURE collapsed floating bubble:
 * - 64x64 sunlit meadow orb with Q4-B overhanging oak-leaf canopy (7h30 -> 12h30) and
 *   curved bottom-right oak wood branch & leaves (no outer closed border).
 * - 16x16 crimson Pixel Red Poppy badge replacing the standard unread red dot at 1h30.
 */
object PixelMeadowOrbArt {

    const val ORB_GRID_SIZE = 64
    const val POPPY_BADGE_GRID_SIZE = 16

    private fun blendOver(dstArgb: Int, srcArgb: Int): Int {
        val sa = (srcArgb ushr 24) and 0xFF
        if (sa == 0) return dstArgb
        if (sa == 255 || dstArgb == 0) return srcArgb
        val sr = (srcArgb ushr 16) and 0xFF
        val sg = (srcArgb ushr 8) and 0xFF
        val sb = srcArgb and 0xFF

        val da = (dstArgb ushr 24) and 0xFF
        val dr = (dstArgb ushr 16) and 0xFF
        val dg = (dstArgb ushr 8) and 0xFF
        val db = dstArgb and 0xFF

        val invA = 255 - sa
        val outA = (sa + (da * invA + 127) / 255).coerceIn(0, 255)
        val outR = ((sr * sa + dr * invA + 127) / 255).coerceIn(0, 255)
        val outG = ((sg * sa + dg * invA + 127) / 255).coerceIn(0, 255)
        val outB = ((sb * sa + db * invA + 127) / 255).coerceIn(0, 255)
        return (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    fun buildMeadowOrbPixels(): IntArray {
        val n = ORB_GRID_SIZE
        val mid = 31.5f
        val rDisc = 25.0f
        val rDiscSq = rDisc * rDisc
        val buf = IntArray(n * n)

        fun inDisc(gx: Float, gy: Float, rSq: Float = rDiscSq): Boolean {
            val dx = gx - mid
            val dy = gy - mid
            return dx * dx + dy * dy <= rSq
        }

        fun put(gx: Int, gy: Int, argb: Int) {
            if (gx in 0 until n && gy in 0 until n) {
                buf[gy * n + gx] = argb
            }
        }

        fun putBlend(gx: Int, gy: Int, argb: Int) {
            if (gx in 0 until n && gy in 0 until n) {
                val idx = gy * n + gx
                buf[idx] = blendOver(buf[idx], argb)
            }
        }

        // 1. Soft pixel elevation shadow under the unbordered core disc
        for (gy in 0 until n) {
            for (gx in 0 until n) {
                if (inDisc(gx - 0.5f, gy - 2.0f)) {
                    put(gx, gy, 0x330F172A)
                }
            }
        }

        // 2. Sunlit meadow scene inside the 0px-border circular disc
        for (gy in 0 until n) {
            for (gx in 0 until n) {
                if (!inDisc(gx.toFloat(), gy.toFloat())) continue

                val hillY = 31.5f + sin((gx - 12) * 0.12f) * 3.8f + (gx - 32) * 0.08f
                val midHillY = 39.0f + cos((gx - 18) * 0.14f) * 3.0f
                val streamY = 47.0f - sin((gx - 10) * 0.11f) * 2.8f

                val dxF = gx - 16f
                val dyF = gy - 14f
                val distF = hypot(dxF, dyF)
                val beamVal = sin(atan2(dyF, dxF) * 7.0f)

                val col = when {
                    gy < hillY - 3.5f -> {
                        val cloudA = hypot((gx - 42f) / 8.5f, (gy - 16f) / 3.2f) < 1.0f
                        val cloudB = hypot((gx - 47f) / 5.5f, (gy - 17f) / 2.4f) < 1.0f
                        when {
                            cloudA || cloudB -> if (gy < 16.2f) 0xFFFFFFFF.toInt() else 0xFFE0F2FE.toInt()
                            gy < 15 -> if (beamVal > 0.38f && distF < 30f) 0xFF7DD3FC.toInt() else 0xFF38BDF8.toInt()
                            gy < 23 -> if (beamVal > 0.38f && distF < 34f) 0xFFBAE6FD.toInt() else 0xFF7DD3FC.toInt()
                            else -> 0xFFBAE6FD.toInt()
                        }
                    }
                    gy < hillY -> {
                        val treeBump = if ((gx * 7) % 5 == 0) 1.5f else 0f
                        if (gy < hillY - 1.5f - treeBump) 0xFF93C5FD.toInt() else 0xFF5B8C69.toInt()
                    }
                    gy < midHillY -> {
                        val warmPatch = ((gx + gy) % 3 == 0) && gx < 36
                        if (gy < hillY + 2.5f) {
                            if (warmPatch) 0xFFD9F99D.toInt() else 0xFFBEF264.toInt()
                        } else {
                            if (warmPatch) 0xFFA3E635.toInt() else 0xFF84CC16.toInt()
                        }
                    }
                    gy < streamY -> if ((gx + gy) % 2 == 0) 0xFF4ADE80.toInt() else 0xFF22C55E.toInt()
                    else -> {
                        val deepWater = gy > streamY + 3.2f
                        if (deepWater) {
                            if ((gx + gy) % 2 == 0) 0xFF0284C7.toInt() else 0xFF0EA5E9.toInt()
                        } else {
                            if ((gx * 2 + gy) % 3 == 0) 0xFF7DD3FC.toInt() else 0xFF38BDF8.toInt()
                        }
                    }
                }
                put(gx, gy, col)
            }
        }

        // 3. Interior tree & micro wildflowers inside meadow
        val innerRDiscSq = (rDisc - 0.5f) * (rDisc - 0.5f)
        fun stampMicro(points: Array<IntArray>, col: Int) {
            for (pt in points) {
                val px = pt[0]
                val py = pt[1]
                if (inDisc(px.toFloat(), py.toFloat(), innerRDiscSq)) {
                    put(px, py, col)
                }
            }
        }
        stampMicro(arrayOf(intArrayOf(15, 43), intArrayOf(16, 43), intArrayOf(25, 52), intArrayOf(26, 52)), 0xFFFACC15.toInt())
        stampMicro(arrayOf(intArrayOf(19, 47), intArrayOf(20, 47), intArrayOf(32, 54)), 0xFFFFFFFF.toInt())
        stampMicro(arrayOf(intArrayOf(20, 48)), 0xFFFACC15.toInt())
        stampMicro(arrayOf(intArrayOf(14, 39), intArrayOf(15, 39), intArrayOf(29, 48)), 0xFFF472B6.toInt())
        stampMicro(arrayOf(intArrayOf(22, 42), intArrayOf(22, 43), intArrayOf(12, 42)), 0xFFA78BFA.toInt())

        // 4. Whisper cloud behind upper-left foliage canopy
        for (gy in 7..21) {
            for (gx in 10..36) {
                val dxC = (gx - 28f) / 7.5f
                val dyC = (gy - 13f) / 4.2f
                if (dxC * dxC + dyC * dyC < 1.0f) {
                    put(gx, gy, if (gy < 13) 0xFFFFFFFF.toInt() else 0xFFE0F2FE.toInt())
                }
            }
        }

        // 5. Q4-B deep forest leaf canopy wrapping 7h30 -> 12h30 (leaving 1h30 clear for Poppy badge)
        val clusters = arrayOf(
            floatArrayOf(9f, 34f, 3.4f, 3.2f),
            floatArrayOf(7f, 29f, 4.6f, 4.0f),
            floatArrayOf(8f, 23f, 5.2f, 4.6f),
            floatArrayOf(11f, 17f, 6.0f, 5.2f),
            floatArrayOf(9f, 11f, 5.2f, 4.6f),
            floatArrayOf(16f, 10f, 6.4f, 5.2f),
            floatArrayOf(23f, 8f, 5.6f, 4.6f),
            floatArrayOf(30f, 8f, 4.6f, 3.6f),
            floatArrayOf(35f, 9f, 3.4f, 2.8f)
        )

        // Subtle dark-green contact shadow inside disc under canopy
        for (gy in 3..44) {
            for (gx in 2..42) {
                if (!inDisc(gx.toFloat(), gy.toFloat())) continue
                var f = 0f
                for (c in clusters) {
                    val dx = (gx - c[0]) / c[2]
                    val dy = (gy - 1.2f - c[1]) / c[3]
                    val d2 = dx * dx + dy * dy
                    if (d2 < 1.65f) f += 1f / maxOf(0.15f, d2)
                }
                if (f >= 1.38f) {
                    putBlend(gx, gy, 0x4714532D)
                }
            }
        }

        // Small rustic twig anchor supporting left drop-leaf at ~7h30
        put(8, 36, 0xFF5C3A21.toInt())
        put(9, 37, 0xFF6E4B32.toInt())
        put(9, 38, 0xFF3E2718.toInt())
        put(10, 38, 0xFF966A47.toInt())
        put(10, 39, 0xFF3E2718.toInt())

        // Layered bumpy foliage pixels
        for (gy in 2..44) {
            for (gx in 1..43) {
                var f = 0f
                var maxLocal = 0f
                for (c in clusters) {
                    val dx = (gx - c[0]) / c[2]
                    val dy = (gy - c[1]) / c[3]
                    val d2 = dx * dx + dy * dy
                    val loc = 1f / maxOf(0.15f, d2)
                    if (d2 < 1.65f) f += loc
                    if (loc > maxLocal) maxLocal = loc
                }
                val ruffle = if (((gx * 7 + gy * 11) % 5) == 0 && f < 1.62f) -0.14f else 0f
                if (f + ruffle < 1.38f) continue

                var fIn = 0f
                for (c in clusters) {
                    val dx = (gx - c[0]) / (c[2] - 0.85f)
                    val dy = (gy - c[1]) / (c[3] - 0.85f)
                    val d2 = dx * dx + dy * dy
                    if (d2 < 1.65f) fIn += 1f / maxOf(0.15f, d2)
                }

                val distCenter = hypot(gx - mid, gy - mid)
                val sunlit = (gx + gy) < 29 || distCenter > rDisc - 1.5f
                val deepFold = maxLocal < 1.45f && (gx + gy) > 20
                val dither = (gx * 3 + gy * 2) % 4 == 0

                val lCol = when {
                    fIn + ruffle < 1.38f -> if (gy < 18 && gx < 28) 0xFF16A34A.toInt() else 0xFF14532D.toInt()
                    deepFold -> 0xFF15803D.toInt()
                    sunlit && gy < 17 -> if (dither) 0xFFD9F99D.toInt() else 0xFFBEF264.toInt()
                    sunlit || dither -> 0xFF4ADE80.toInt()
                    else -> 0xFF16A34A.toInt()
                }
                put(gx, gy, lCol)
            }
        }

        // Tiny bright meadow blossoms perched cleanly on the canopy
        val canopyFlowers = arrayOf(
            intArrayOf(15, 14, 0xFFFFFFFF.toInt()),
            intArrayOf(16, 14, 0xFFFACC15.toInt()),
            intArrayOf(7, 24, 0xFF60A5FA.toInt()),
            intArrayOf(8, 24, 0xFFFEF08A.toInt()),
            intArrayOf(27, 8, 0xFFFDE047.toInt()),
            intArrayOf(28, 8, 0xFFFFFFFF.toInt()),
            intArrayOf(8, 33, 0xFFF472B6.toInt()),
            intArrayOf(9, 33, 0xFFFBCFE8.toInt())
        )
        for (fl in canopyFlowers) {
            put(fl[0], fl[1], fl[2])
        }

        // 6. Bottom-right embracing curved oak wood branch with bark striations and leaves
        for (gy in 30 until n) {
            for (gx in 24 until n) {
                val dx = gx - mid
                val dy = gy - mid
                val deg = atan2(dy, dx) * (180f / PI.toFloat())
                if (deg < 8f || deg > 106f) continue

                val taper = sin(((deg - 8f) / (106f - 8f)) * PI.toFloat())
                val thickness = 1.1f + taper * 2.2f
                val rTarget = rDisc + 0.4f + sin(deg * 0.25f) * 0.4f
                val innerDist = hypot(dx, dy)
                val rDist = abs(innerDist - rTarget)

                if (rDist <= thickness) {
                    val outerEdge = rDist > thickness - 0.85f
                    val innerLit = innerDist < rTarget
                    val barkGrain = (((deg * 0.4f).roundToInt() + innerDist.roundToInt()) % 3) == 0
                    val wCol = when {
                        outerEdge -> 0xFF3E2718.toInt()
                        innerLit && barkGrain -> 0xFFC28546.toInt()
                        innerLit -> 0xFF966A47.toInt()
                        else -> if (barkGrain) 0xFF5C3A21.toInt() else 0xFF6E4B32.toInt()
                    }
                    put(gx, gy, wCol)
                }
            }
        }

        val branchLeaves = arrayOf(
            intArrayOf(56, 35, 0xFF15803D.toInt()), intArrayOf(57, 34, 0xFF22C55E.toInt()),
            intArrayOf(58, 34, 0xFF86EFAC.toInt()), intArrayOf(57, 35, 0xFF4ADE80.toInt()),
            intArrayOf(58, 35, 0xFF15803D.toInt()), intArrayOf(54, 34, 0xFF166534.toInt()),
            intArrayOf(55, 33, 0xFF4ADE80.toInt()), intArrayOf(56, 33, 0xFF86EFAC.toInt()),
            intArrayOf(52, 46, 0xFF15803D.toInt()), intArrayOf(53, 45, 0xFF22C55E.toInt()),
            intArrayOf(54, 45, 0xFF86EFAC.toInt()), intArrayOf(55, 45, 0xFF4ADE80.toInt()),
            intArrayOf(54, 46, 0xFF22C55E.toInt()), intArrayOf(55, 46, 0xFF15803D.toInt()),
            intArrayOf(53, 47, 0xFF166534.toInt()), intArrayOf(48, 46, 0xFF166534.toInt()),
            intArrayOf(49, 45, 0xFF4ADE80.toInt()), intArrayOf(50, 45, 0xFF86EFAC.toInt()),
            intArrayOf(41, 56, 0xFF15803D.toInt()), intArrayOf(42, 55, 0xFF22C55E.toInt()),
            intArrayOf(43, 55, 0xFF86EFAC.toInt()), intArrayOf(42, 57, 0xFF4ADE80.toInt()),
            intArrayOf(43, 56, 0xFF15803D.toInt()), intArrayOf(35, 57, 0xFF166534.toInt()),
            intArrayOf(36, 56, 0xFF4ADE80.toInt()), intArrayOf(37, 56, 0xFF86EFAC.toInt()),
            intArrayOf(36, 57, 0xFF22C55E.toInt()),
            intArrayOf(50, 50, 0xFFFDE047.toInt()), intArrayOf(51, 50, 0xFFFFFFFF.toInt()),
            intArrayOf(50, 51, 0xFFF59E0B.toInt())
        )
        for (bl in branchLeaves) {
            put(bl[0], bl[1], bl[2])
        }

        return buf
    }

    fun buildPixelPoppyBadgePixels(): IntArray {
        val n = POPPY_BADGE_GRID_SIZE
        val center = (n - 1) / 2f // 7.5f so 1px white rim fits cleanly inside 16x16 with zero clipping
        val buf = IntArray(n * n)

        fun poppyRadius(dx: Float, dy: Float): Pair<Float, Float> {
            val th = atan2(dy, dx) - 0.3f
            val wave = cos(th * 5f)
            val rPoppy = 5.1f + 1.3f * (((wave + 1f) * 0.5f).pow(0.85f))
            return rPoppy to wave
        }

        // Crisp white outer halo for visibility across bright/dark backgrounds
        for (py in 0 until n) {
            for (px in 0 until n) {
                val dx = px - center
                val dy = py - center
                val r = hypot(dx, dy)
                val (rPoppy, _) = poppyRadius(dx, dy)
                if (r <= rPoppy + 0.95f && r > rPoppy - 0.2f) {
                    buf[py * n + px] = 0xF0FFFFFF.toInt()
                }
            }
        }

        // Cupped crimson scarlet poppy petals + plum core + golden pollen flecks
        for (py in 0 until n) {
            for (px in 0 until n) {
                val dx = px - center
                val dy = py - center
                val r = hypot(dx, dy)
                val (rPoppy, wave) = poppyRadius(dx, dy)
                if (r > rPoppy) continue

                val lit = (dx + dy) < 0f
                val isPollen = (px == 7 && py == 7) || (px == 8 && py == 6)
                buf[py * n + px] = when {
                    r <= 1.95f -> if (isPollen) 0xFFFDE047.toInt() else 0xFF3B0712.toInt()
                    r <= 2.75f -> 0xFF7F1D1D.toInt()
                    wave < -0.5f -> 0xFF991B1B.toInt()
                    r > rPoppy - 1.0f -> if (lit) 0xFFFCA5A5.toInt() else 0xFFDC2626.toInt()
                    else -> if (lit) 0xFFEF4444.toInt() else 0xFFDC2626.toInt()
                }
            }
        }

        return buf
    }
}
