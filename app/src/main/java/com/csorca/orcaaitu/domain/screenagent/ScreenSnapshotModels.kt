package com.csorca.orcaaitu.domain.screenagent

/**
 * Pure JVM representation of an Android UI bounding box in screen pixels.
 */
data class ScreenBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = left + width / 2
    val centerY: Int get() = top + height / 2

    fun isValid(): Boolean = right > left && bottom > top
}

/**
 * Compact, binder-free UI node captured from AccessibilityService.
 */
data class ScreenUiNode(
    val id: Int,
    val className: String,
    val text: String = "",
    val contentDescription: String = "",
    val hintText: String = "",
    val viewIdResourceName: String = "",
    val bounds: ScreenBounds,
    val isClickable: Boolean = false,
    val isEditable: Boolean = false,
    val isScrollable: Boolean = false,
    val isCheckable: Boolean = false,
    val isChecked: Boolean = false,
    val isEnabled: Boolean = true,
    val isPassword: Boolean = false
) {
    val displayLabel: String
        get() = when {
            isPassword -> ScreenTreeFormatter.PASSWORD_REDACTED
            text.isNotBlank() -> text.trim()
            contentDescription.isNotBlank() -> contentDescription.trim()
            hintText.isNotBlank() -> hintText.trim()
            else -> ""
        }
}

/**
 * Immutable snapshot of the active foreground app window (excluding OrcaAuto's own overlay).
 */
data class ScreenSnapshot(
    val packageName: String,
    val activityLabel: String = "",
    val nodes: List<ScreenUiNode>,
    val capturedAtMs: Long = System.currentTimeMillis()
) {
    fun findNodeById(id: Int): ScreenUiNode? = nodes.firstOrNull { it.id == id }
}

/**
 * Formats [ScreenSnapshot] into a concise numbered accessibility tree for LLMs.
 * Strictly redacts password node values so secrets never leave the device.
 */
object ScreenTreeFormatter {
    const val PASSWORD_REDACTED = "[MẬT KHẨU ĐÃ ẨN]"
    const val DEFAULT_MAX_NODES = 100
    private const val MAX_LABEL_CHARS = 100

    fun formatForPrompt(snapshot: ScreenSnapshot, maxNodes: Int = DEFAULT_MAX_NODES): String {
        val sb = StringBuilder()
        sb.append("app: ").append(snapshot.packageName.ifBlank { "unknown" }).append('\n')
        if (snapshot.activityLabel.isNotBlank()) {
            sb.append("screen: ").append(snapshot.activityLabel.take(80)).append('\n')
        }

        val capped = snapshot.nodes.take(maxNodes.coerceAtLeast(1))
        if (capped.isEmpty()) {
            sb.append("(Không có phần tử UI tương tác nào trên màn hình)")
            return sb.toString()
        }

        for (node in capped) {
            val shortClass = node.className.substringAfterLast('.').ifBlank { "View" }
            val safeLabel = if (node.isPassword) {
                PASSWORD_REDACTED
            } else {
                node.displayLabel
                    .replace('\n', ' ')
                    .replace('"', '\'')
                    .take(MAX_LABEL_CHARS)
            }

            sb.append('[').append(node.id).append("] ").append(shortClass)
            if (safeLabel.isNotBlank()) {
                sb.append(" \"").append(safeLabel).append('"')
            }
            if (node.viewIdResourceName.isNotBlank()) {
                val shortId = node.viewIdResourceName.substringAfterLast('/')
                if (shortId.isNotBlank() && shortId.length <= 32) {
                    sb.append(" #").append(shortId)
                }
            }
            if (node.bounds.isValid()) {
                sb.append(" (").append(node.bounds.centerX).append(',').append(node.bounds.centerY).append(')')
            }

            val flags = ArrayList<String>(5)
            if (node.isClickable) flags.add("clickable")
            if (node.isEditable) flags.add("editable")
            if (node.isScrollable) flags.add("scrollable")
            if (node.isCheckable) flags.add("checked=${node.isChecked}")
            if (!node.isEnabled) flags.add("enabled=false")
            if (node.isPassword) flags.add("password=true")

            if (flags.isNotEmpty()) {
                sb.append(' ').append(flags.joinToString(" "))
            }
            sb.append('\n')
        }
        if (snapshot.nodes.size > capped.size) {
            sb.append("... (còn ").append(snapshot.nodes.size - capped.size).append(" phần tử khác)")
        }
        return sb.toString().trimEnd()
    }
}
