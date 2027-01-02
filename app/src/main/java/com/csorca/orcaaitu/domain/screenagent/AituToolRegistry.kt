package com.csorca.orcaaitu.domain.screenagent

import com.google.gson.JsonArray
import com.google.gson.JsonObject

object AituToolRegistry {

    fun buildToolsJsonArray(): JsonArray {
        val decls = JsonArray().apply {
            add(
                func(
                    name = "click_node",
                    description = "Click a clickable UI node on the Android screen by its numeric ID from the Accessibility tree.",
                    props = mapOf("id" to prop("INTEGER", "Node ID from the Accessibility tree")),
                    required = listOf("id")
                )
            )
            add(
                func(
                    name = "type_text",
                    description = "Type text into an editable UI node (EditText/input) by its numeric ID. Set submit=true to press IME Search/Send/Enter after typing.",
                    props = mapOf(
                        "id" to prop("INTEGER", "Editable node ID"),
                        "text" to prop("STRING", "Text to enter"),
                        "submit" to prop("BOOLEAN", "Optional: press Search/Send/Enter right after typing")
                    ),
                    required = listOf("id", "text")
                )
            )
            add(
                func(
                    name = "scroll",
                    description = "Scroll the current screen vertically or horizontally.",
                    props = mapOf("direction" to prop("STRING", "UP, DOWN, LEFT, or RIGHT")),
                    required = listOf("direction")
                )
            )
            add(
                func(
                    name = "tap_point",
                    description = "Tap normalized screen coordinates (0..1000 scale: x=0 left..1000 right, y=0 top..1000 bottom) as a fallback ONLY when a WebView/Compose/Flutter/Canvas icon has no Accessibility node ID.",
                    props = mapOf(
                        "x" to prop("INTEGER", "Normalized horizontal coordinate 0..1000 (0=left, 1000=right)"),
                        "y" to prop("INTEGER", "Normalized vertical coordinate 0..1000 (0=top, 1000=bottom)")
                    ),
                    required = listOf("x", "y")
                )
            )
            add(
                func(
                    name = "long_press",
                    description = "Long-press a point using normalized 0..1000 coordinates (e.g., to open a context menu on a message or icon).",
                    props = mapOf(
                        "x" to prop("INTEGER", "Normalized horizontal coordinate 0..1000"),
                        "y" to prop("INTEGER", "Normalized vertical coordinate 0..1000"),
                        "duration_ms" to prop("INTEGER", "Optional press duration in ms (450..2500, default 650)")
                    ),
                    required = listOf("x", "y")
                )
            )
            add(
                func(
                    name = "drag",
                    description = "Drag from (x1, y1) to (x2, y2) using normalized 0..1000 coordinates (e.g., sliders, seek bars, notification shade, carousels, or drag-and-drop icons/cards). Set hold_before_drag=true when an item must be long-pressed before dragging.",
                    props = mapOf(
                        "x1" to prop("INTEGER", "Start normalized X (0..1000)"),
                        "y1" to prop("INTEGER", "Start normalized Y (0..1000)"),
                        "x2" to prop("INTEGER", "End normalized X (0..1000)"),
                        "y2" to prop("INTEGER", "End normalized Y (0..1000)"),
                        "duration_ms" to prop("INTEGER", "Optional drag duration in ms (200..2500, default 450)"),
                        "hold_before_drag" to prop("BOOLEAN", "Optional: hold ~550ms at start point before dragging")
                    ),
                    required = listOf("x1", "y1", "x2", "y2")
                )
            )
            add(
                func(
                    name = "press_back",
                    description = "Press the Android Back navigation button.",
                    props = emptyMap(),
                    required = emptyList()
                )
            )
            add(
                func(
                    name = "press_home",
                    description = "Go to the Android Home screen.",
                    props = emptyMap(),
                    required = emptyList()
                )
            )
            add(
                func(
                    name = "open_app",
                    description = "Open an installed Android app by display name (e.g. 'Zalo', 'Cài đặt', 'Chrome', 'YouTube') or package name.",
                    props = mapOf("app_name" to prop("STRING", "App name or package name")),
                    required = listOf("app_name")
                )
            )
            add(
                func(
                    name = "open_url",
                    description = "Shortcut Android Intent to jump straight to a web URL, YouTube link, Google Maps geo URI, mailto, sms, or phone dialer (tel:) in 1 step. Only http, https, geo, mailto, sms, smsto, and dial-only tel (no */# USSD) are allowed.",
                    props = mapOf("url" to prop("STRING", "Target URL/URI (e.g. 'https://youtube.com', 'geo:0,0?q=cafe', 'tel:0901234567')")),
                    required = listOf("url")
                )
            )
            add(
                func(
                    name = "open_settings",
                    description = "Shortcut Android Intent to jump straight to a system Settings page in 1 step instead of navigating menus.",
                    props = mapOf(
                        "section" to prop(
                            "STRING",
                            "One of: wifi, bluetooth, sound, display, battery, network, airplane, location, notifications, apps, storage, accessibility, date, language, security, main"
                        )
                    ),
                    required = listOf("section")
                )
            )
            add(
                func(
                    name = "look_at_screen",
                    description = "Capture a lightweight compressed screenshot of the current screen. STRICTLY ON-DEMAND ONLY — do NOT call by default! ONLY call when: (1) the Accessibility UI tree lacks buttons/labels (Canvas, game, WebView, unlabeled icons), (2) a prior action failed, got stuck, or the screen layout is ambiguous, or (3) the user explicitly asks something that requires seeing images/colors/layout. Blocked automatically on banking/wallet apps.",
                    props = mapOf("reason" to prop("STRING", "Brief reason why visual inspection is strictly needed")),
                    required = listOf("reason")
                )
            )
            add(
                func(
                    name = "get_installed_apps",
                    description = "List installed launcher apps (display name and package name), optionally filtered by query.",
                    props = mapOf("query" to prop("STRING", "Optional keyword to filter app display names or package names")),
                    required = emptyList()
                )
            )
            add(
                func(
                    name = "wait_ms",
                    description = "Wait briefly (300..3000 ms) for a screen transition or loading spinner to finish.",
                    props = mapOf("ms" to prop("INTEGER", "Milliseconds to wait (300 to 3000)")),
                    required = listOf("ms")
                )
            )
            add(
                func(
                    name = "create_note",
                    description = "Create a new note in the user's AItu note vault.",
                    props = mapOf(
                        "title" to prop("STRING", "Short note title"),
                        "content" to prop("STRING", "Note body content")
                    ),
                    required = listOf("title", "content")
                )
            )
            add(
                func(
                    name = "set_alarm",
                    description = "Set a smart alarm/reminder inside AItu.",
                    props = mapOf(
                        "label" to prop("STRING", "Reminder label"),
                        "time_hhmm" to prop("STRING", "24h time like 07:30"),
                        "date_ddmmyyyy" to prop("STRING", "Date like 02/01/2027")
                    ),
                    required = listOf("label", "time_hhmm", "date_ddmmyyyy")
                )
            )
            add(
                func(
                    name = "done",
                    description = "Finish the current task and report a concise spoken-friendly Vietnamese answer back to the user while KEEPING the hands-free Skydive session listening for follow-up commands.",
                    props = mapOf("message" to prop("STRING", "Short completion message in Vietnamese")),
                    required = listOf("message")
                )
            )
            add(
                func(
                    name = "stop_skydive",
                    description = "Turn off the hands-free Orca Skydive voice session and stop listening. Call this when the user says goodbye, thanks/wraps up, or explicitly asks to turn off/stop/close Orca or the assistant. Do NOT call this for device commands like turning off Wi-Fi, Bluetooth, notifications, alarms, or stopping a video.",
                    props = mapOf("message" to prop("STRING", "Brief friendly goodbye message in Vietnamese")),
                    required = listOf("message")
                )
            )
        }

        return JsonArray().apply {
            add(JsonObject().apply { add("functionDeclarations", decls) })
        }
    }

    private fun func(
        name: String,
        description: String,
        props: Map<String, JsonObject>,
        required: List<String>
    ): JsonObject = JsonObject().apply {
        addProperty("name", name)
        addProperty("description", description)
        add("parameters", JsonObject().apply {
            addProperty("type", "OBJECT")
            add("properties", JsonObject().apply {
                for ((k, v) in props) {
                    add(k, v)
                }
            })
            if (required.isNotEmpty()) {
                add("required", JsonArray().apply { required.forEach { add(it) } })
            }
        })
    }

    private fun prop(type: String, description: String): JsonObject = JsonObject().apply {
        addProperty("type", type)
        addProperty("description", description)
    }
}
