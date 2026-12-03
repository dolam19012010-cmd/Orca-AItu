package com.csorca.orcaaitu.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDissolveEngineTest {

    @Test
    fun `generateDustParticles is deterministic and honors requested count`() {
        val a = TaskDissolveEngine.generateDustParticles(seed = 42, count = 56, kind = TaskDissolveKind.DUST_COMPLETE)
        val b = TaskDissolveEngine.generateDustParticles(seed = 42, count = 56, kind = TaskDissolveKind.DUST_COMPLETE)

        assertEquals(56, a.size)
        assertEquals(a, b)
        assertTrue(a.all { it.nx in 0.03f..0.97f && it.ny in 0.08f..0.92f && it.delay in 0f..0.48f })
    }

    @Test
    fun `sampleCardContentAlpha fades smoothly from 1 to 0 over first half of progress`() {
        assertEquals(1f, TaskDissolveEngine.sampleCardContentAlpha(0f), 1e-4f)
        assertEquals(0.5f, TaskDissolveEngine.sampleCardContentAlpha(0.25f), 1e-4f)
        assertEquals(0f, TaskDissolveEngine.sampleCardContentAlpha(0.5f), 1e-4f)
        assertEquals(0f, TaskDissolveEngine.sampleCardContentAlpha(1f), 1e-4f)
    }

    @Test
    fun `sampleParticle floats upward on complete and crumbles downward on cancel`() {
        val completeParticles = TaskDissolveEngine.generateDustParticles(seed = 99, count = 24, kind = TaskDissolveKind.DUST_COMPLETE)
        val cancelParticles = TaskDissolveEngine.generateDustParticles(seed = 99, count = 24, kind = TaskDissolveKind.DUST_CANCEL)

        val delayedComplete = completeParticles.first { it.delay > 0.05f }
        assertEquals(0f, TaskDissolveEngine.sampleParticle(delayedComplete, 0f).alpha, 1e-4f)
        assertEquals(0f, TaskDissolveEngine.sampleParticle(delayedComplete, 1f).alpha, 1e-4f)

        val completeMid = completeParticles.map { TaskDissolveEngine.sampleParticle(it, 0.65f) }
        assertTrue("Expected positive particle alpha mid-flight", completeMid.any { it.alpha > 0.2f })
        assertTrue(
            "Complete dust motes should float upward overall",
            completeMid.zip(completeParticles).all { (sampled, base) ->
                sampled.alpha <= 0.01f || sampled.yNorm < base.ny
            }
        )

        val cancelMid = cancelParticles.map { TaskDissolveEngine.sampleParticle(it, 0.65f) }
        assertTrue(
            "Cancel dust motes should crumble downward overall",
            cancelMid.zip(cancelParticles).all { (sampled, base) ->
                sampled.alpha <= 0.01f || sampled.yNorm > base.ny
            }
        )
    }
}
