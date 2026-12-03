package com.csorca.orcaaitu.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FluidDockDragFilterTest {

    @Test
    fun `resolveFluidDockDragEngaged ignores vertical scroll jitter below deadzone`() {
        assertFalse(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 0.0f, anchorTab = 0))
        assertFalse(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 0.04f, anchorTab = 0))
        assertFalse(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 0.119f, anchorTab = 0))

        assertFalse(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 1.0f, anchorTab = 1))
        assertFalse(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 0.89f, anchorTab = 1))
        assertFalse(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 1.11f, anchorTab = 1))

        assertFalse(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 2.0f, anchorTab = 2))
        assertFalse(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 1.89f, anchorTab = 2))
    }

    @Test
    fun `resolveFluidDockDragEngaged engages once threshold is crossed and latches with hysteresis`() {
        assertTrue(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 0.12f, anchorTab = 0))
        assertTrue(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 0.25f, anchorTab = 0))
        assertTrue(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = false, pagerPosition = 1.88f, anchorTab = 2))

        // Hysteresis keeps drag active even if user rocks back near anchor while holding finger down
        assertTrue(resolveFluidDockDragEngaged(rawDragging = true, wasEngaged = true, pagerPosition = 0.02f, anchorTab = 0))

        // Releases immediately when drag stops
        assertFalse(resolveFluidDockDragEngaged(rawDragging = false, wasEngaged = true, pagerPosition = 0.45f, anchorTab = 0))
    }

    @Test
    fun `resolveDockTabIndex and resolveDockScrubPosition clamp cleanly`() {
        assertEquals(0, resolveDockTabIndex(xPx = 10f, totalWidthPx = 0f))
        assertEquals(0f, resolveDockScrubPosition(xPx = 10f, totalWidthPx = 0f), 1e-4f)

        val totalW = 900f
        assertEquals(0, resolveDockTabIndex(-40f, totalW))
        assertEquals(0, resolveDockTabIndex(150f, totalW))
        assertEquals(1, resolveDockTabIndex(450f, totalW))
        assertEquals(2, resolveDockTabIndex(750f, totalW))
        assertEquals(2, resolveDockTabIndex(1200f, totalW))

        assertEquals(0f, resolveDockScrubPosition(-40f, totalW), 1e-4f)
        assertEquals(0f, resolveDockScrubPosition(150f, totalW), 1e-4f)
        assertEquals(1f, resolveDockScrubPosition(450f, totalW), 1e-4f)
        assertEquals(2f, resolveDockScrubPosition(750f, totalW), 1e-4f)
        assertEquals(2f, resolveDockScrubPosition(1200f, totalW), 1e-4f)
    }
}
