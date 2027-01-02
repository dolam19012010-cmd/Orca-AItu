package com.csorca.orcaaitu.domain.screenagent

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
    val isPassword: Boolean = false,
    val stateDescription: String = "",
    val isSelected: Boolean = false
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

data class ScreenSnapshot(
    val packageName: String,
    val activityLabel: String = "",
    val nodes: List<ScreenUiNode>,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val capturedAtMs: Long = System.currentTimeMillis()
) {
    fun findNodeById(id: Int): ScreenUiNode? = nodes.firstOrNull { it.id == id }

    fun fingerprint(): String {
        val sb = StringBuilder()
        sb.append(packageName).append('|').append(nodes.size)
        val indices = if (nodes.size <= 18) {
            nodes.indices.toList()
        } else {
            val out = ArrayList<Int>(18)
            val step = (nodes.size - 1) / 17.0
            for (k in 0 until 18) {
                val idx = Math.round(k * step).toInt().coerceIn(0, nodes.size - 1)
                if (out.isEmpty() || out.last() != idx) out.add(idx)
            }
            out
        }
        for (i in indices) {
            val n = nodes[i]
            sb.append('|')
                .append(n.className.substringAfterLast('.'))
                .append(':')
                .append(n.displayLabel.take(24))
                .append(':')
                .append(n.bounds.left).append(',').append(n.bounds.top).append(',').append(n.bounds.right).append(',').append(n.bounds.bottom)
                .append(':')
                .append(if (n.isChecked) '1' else '0')
                .append(if (n.isEnabled) '1' else '0')
                .append(if (n.isSelected) '1' else '0')
                .append(':')
                .append(if (!n.isPassword) n.stateDescription.take(16) else "")
        }
        return sb.toString()
    }
}

object ScreenTreeFormatter {
    const val PASSWORD_REDACTED = "[MẬT KHẨU ĐÃ ẨN]"
    const val DEFAULT_MAX_NODES = 100
    private const val MAX_LABEL_CHARS = 100

    fun formatForPrompt(snapshot: ScreenSnapshot, maxNodes: Int = DEFAULT_MAX_NODES): String {
        val sb = StringBuilder()
        sb.append("app: ").append(snapshot.packageName.ifBlank { "unknown" }).append('\n')
        if (snapshot.screenWidth > 0 && snapshot.screenHeight > 0) {
            sb.append("screen: ").append(snapshot.screenWidth).append('x').append(snapshot.screenHeight)
                .append(" (coords: 0..1000)\n")
        }
        if (snapshot.activityLabel.isNotBlank()) {
            sb.append("title: ").append(snapshot.activityLabel.take(80)).append('\n')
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
                val cx = if (snapshot.screenWidth > 0 && snapshot.screenHeight > 0) {
                    ScreenCaptureHelper.pixelToNormalized(node.bounds.centerX, snapshot.screenWidth)
                } else {
                    node.bounds.centerX
                }
                val cy = if (snapshot.screenWidth > 0 && snapshot.screenHeight > 0) {
                    ScreenCaptureHelper.pixelToNormalized(node.bounds.centerY, snapshot.screenHeight)
                } else {
                    node.bounds.centerY
                }
                sb.append(" (").append(cx).append(',').append(cy).append(')')
            }
            if (!node.isPassword && node.stateDescription.isNotBlank()) {
                val safeState = node.stateDescription
                    .replace('\n', ' ')
                    .replace('"', '\'')
                    .take(36)
                sb.append(" state=\"").append(safeState).append('"')
            }

            val flags = ArrayList<String>(6)
            if (node.isClickable) flags.add("clickable")
            if (node.isEditable) flags.add("editable")
            if (node.isScrollable) flags.add("scrollable")
            if (node.isCheckable) flags.add("checked=${node.isChecked}")
            if (node.isSelected) flags.add("selected=true")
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
