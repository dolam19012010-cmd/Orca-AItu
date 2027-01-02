package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTreeFormatterTest {

    @Test
    fun redactsPasswordNodeTextAndPreservesFlags() {
        val snap = ScreenSnapshot(
            packageName = "com.example.login",
            nodes = listOf(
                ScreenUiNode(
                    id = 1,
                    className = "android.widget.EditText",
                    text = "SuperSecret123!",
                    viewIdResourceName = "com.example.login:id/et_password",
                    bounds = ScreenBounds(100, 400, 900, 520),
                    isClickable = true,
                    isEditable = true,
                    isPassword = true
                ),
                ScreenUiNode(
                    id = 2,
                    className = "android.widget.Button",
                    text = "Đăng nhập",
                    bounds = ScreenBounds(200, 600, 800, 720),
                    isClickable = true,
                    isEnabled = false
                )
            )
        )

        val formatted = ScreenTreeFormatter.formatForPrompt(snap)
        assertFalse("Must never leak raw password value", formatted.contains("SuperSecret123!"))
        assertTrue(formatted.contains(ScreenTreeFormatter.PASSWORD_REDACTED))
        assertTrue(formatted.contains("password=true"))
        assertTrue(formatted.contains("enabled=false"))
        assertTrue(formatted.contains("(500,460)"))
    }

    @Test
    fun capsFormattedNodesAndReportsOverflow() {
        val nodes = (1..15).map { i ->
            ScreenUiNode(
                id = i,
                className = "android.widget.TextView",
                text = "Item $i",
                bounds = ScreenBounds(0, i * 10, 100, i * 10 + 8)
            )
        }
        val formatted = ScreenTreeFormatter.formatForPrompt(
            ScreenSnapshot(packageName = "com.demo", nodes = nodes),
            maxNodes = 5
        )
        assertTrue(formatted.contains("[5]"))
        assertFalse(formatted.contains("[6]"))
        assertTrue(formatted.contains("còn 10 phần tử khác"))
    }

    @Test
    fun includesScreenDimensionsAndComputesChangingFingerprint() {
        val snap1 = ScreenSnapshot(
            packageName = "com.zing.zalo",
            screenWidth = 1080,
            screenHeight = 2400,
            nodes = listOf(
                ScreenUiNode(1, "android.widget.TextView", text = "Hello", bounds = ScreenBounds(0, 0, 100, 40))
            )
        )
        val snap1Same = snap1.copy(capturedAtMs = snap1.capturedAtMs + 1000L)
        val snap2 = snap1.copy(
            nodes = listOf(
                ScreenUiNode(1, "android.widget.TextView", text = "World", bounds = ScreenBounds(0, 0, 100, 40))
            )
        )

        val formatted = ScreenTreeFormatter.formatForPrompt(snap1)
        assertTrue(formatted.contains("screen: 1080x2400"))
        assertTrue(snap1.fingerprint() == snap1Same.fingerprint())
        assertFalse(snap1.fingerprint() == snap2.fingerprint())

        val nodesA = (0 until 30).map { i ->
            val label = if (i in 12..23) "PostA_$i" else "Fixed_$i"
            ScreenUiNode(i + 1, "android.widget.TextView", text = label, bounds = ScreenBounds(0, i * 20, 100, i * 20 + 18))
        }
        val nodesB = (0 until 30).map { i ->
            val label = if (i in 12..23) "PostB_$i" else "Fixed_$i"
            ScreenUiNode(i + 1, "android.widget.TextView", text = label, bounds = ScreenBounds(0, i * 20, 100, i * 20 + 18))
        }
        assertFalse(
            ScreenSnapshot("com.zing.zalo", nodes = nodesA).fingerprint() ==
                ScreenSnapshot("com.zing.zalo", nodes = nodesB).fingerprint()
        )
    }

    @Test
    fun formatsStateDescriptionSelectedTitleAndRedactsPasswordState() {
        val snap = ScreenSnapshot(
            packageName = "com.android.settings",
            activityLabel = "Cài đặt Wi-Fi",
            screenWidth = 1080,
            screenHeight = 2400,
            nodes = listOf(
                ScreenUiNode(
                    id = 1,
                    className = "android.widget.Switch",
                    text = "Wi-Fi",
                    bounds = ScreenBounds(0, 0, 200, 80),
                    stateDescription = "Đang bật",
                    isSelected = true
                ),
                ScreenUiNode(
                    id = 2,
                    className = "android.widget.EditText",
                    text = "secret",
                    bounds = ScreenBounds(0, 100, 200, 180),
                    isPassword = true,
                    stateDescription = "LEAK_PWD_STATE"
                )
            )
        )
        val formatted = ScreenTreeFormatter.formatForPrompt(snap)
        assertTrue(formatted.contains("title: Cài đặt Wi-Fi"))
        assertTrue(formatted.contains("state=\"Đang bật\""))
        assertTrue(formatted.contains("selected=true"))
        assertFalse(formatted.contains("LEAK_PWD_STATE"))

        val toggled = snap.copy(
            nodes = listOf(
                snap.nodes[0].copy(stateDescription = "Đang tắt", isSelected = false),
                snap.nodes[1]
            )
        )
        assertFalse(snap.fingerprint() == toggled.fingerprint())
    }

    @Test
    fun normalizesNodeCentersTo0To1000WhenScreenSizeProvided() {
        val snap = ScreenSnapshot(
            packageName = "com.example.app",
            screenWidth = 1080,
            screenHeight = 2400,
            nodes = listOf(
                ScreenUiNode(
                    id = 1,
                    className = "android.widget.Button",
                    text = "Giữa màn",
                    bounds = ScreenBounds(440, 1100, 640, 1300),
                    isClickable = true
                )
            )
        )
        val formatted = ScreenTreeFormatter.formatForPrompt(snap)
        assertTrue(formatted.contains("screen: 1080x2400 (coords: 0..1000)"))
        assertTrue(formatted.contains("(500,500)"))
    }
}
