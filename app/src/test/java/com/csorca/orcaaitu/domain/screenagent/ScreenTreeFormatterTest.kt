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
}
