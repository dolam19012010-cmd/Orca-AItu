package com.csorca.orcaaitu.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.SharedNoteEntity
import com.csorca.orcaaitu.data.local.SmartAlarmEntity
import com.csorca.orcaaitu.data.local.SmartAlarmStatus
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.alarm.AlarmCascadeMode
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.filter.TaskItem
import com.csorca.orcaaitu.ui.theme.BubblePixelStyleHelper
import com.csorca.orcaaitu.ui.theme.resolveBubbleThemeColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Controller responsible for rendering floating confirmation dialogs,
 * modal task configuration dialogs, and extracted local note cards.
 *
 * Preserves zero View leaks across lifecycle changes and enforces commit invariants
 * (422ffcb: disarm hardware-only + PROPOSED status, f2912ee: rollover past alarms).
 */
class BubbleDialogRenderer(
    private val context: Context,
    private val serviceScope: CoroutineScope,
    private val rootViewProvider: () -> ViewGroup?,
    var taskBoardController: BubbleTaskBoardController? = null
) {

    /**
     * Renders local note cards extracted from the user's device into the target notes container.
     */
    fun renderLocalNoteCardsInBubble(container: LinearLayout?, notes: List<SharedNoteEntity>) {
        if (container == null || notes.isEmpty()) return
        container.removeAllViews()
        val theme = resolveBubbleThemeColors(context)

        val labelTv = TextView(context).apply {
            text = "📌 Ghi chú trích xuất từ máy:"
            setTextColor(theme.accent)
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dpToPx(8), 0, dpToPx(4))
        }
        BubblePixelStyleHelper.applyBubbleTypography(labelTv, context, theme.isPixelNature)
        container.addView(labelTv)

        val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

        for (note in notes) {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = BubblePixelStyleHelper.createThemedBackground(
                    context = context,
                    theme = theme,
                    fillColor = theme.innerCardBg,
                    strokeColor = if (note.isPrivate) theme.accent else theme.innerCardStroke,
                    cornerDp = 8,
                    strokeDp = 1,
                    subtle = true
                )
                setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dpToPx(6)
                }
            }

            // Note title row
            val titleRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val iconTv = TextView(context).apply {
                text = if (note.isPrivate) "🔒 " else "📝 "
                textSize = 12f
            }
            titleRow.addView(iconTv)

            val titleTv = TextView(context).apply {
                text = note.title
                setTextColor(theme.textPrimary)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            titleRow.addView(titleTv)

            if (note.isPrivate) {
                val privateBadge = TextView(context).apply {
                    text = "Riêng tư"
                    setTextColor(theme.accent)
                    textSize = 10f
                    background = BubblePixelStyleHelper.createThemedBackground(
                        context = context,
                        theme = theme,
                        fillColor = theme.alarmIdleBg,
                        strokeColor = theme.accent,
                        cornerDp = 4,
                        strokeDp = 1,
                        subtle = true
                    )
                    setPadding(dpToPx(5), dpToPx(1), dpToPx(5), dpToPx(1))
                }
                titleRow.addView(privateBadge)
            }

            card.addView(titleRow)

            // Content
            if (note.content.isNotBlank()) {
                val contentTv = TextView(context).apply {
                    text = note.content
                    setTextColor(theme.textSecondary)
                    textSize = 11.5f
                    setLineSpacing(dpToPx(1).toFloat(), 1.15f)
                    setPadding(0, dpToPx(4), 0, dpToPx(4))
                }
                card.addView(contentTv)
            }

            // Time footer
            val timeStr = try { dateFormat.format(Date(note.updatedAt)) } catch (_: Exception) { "" }
            if (timeStr.isNotBlank()) {
                val timeTv = TextView(context).apply {
                    text = "Cập nhật: $timeStr"
                    setTextColor(theme.textMuted)
                    textSize = 10f
                }
                card.addView(timeTv)
            }

            BubblePixelStyleHelper.applyBubbleTypography(card, context, theme.isPixelNature)
            container.addView(card)
        }
    }

    /**
     * Displays a floating modal confirmation dialog (e.g. mic permission, task uncomplete, task restore).
     */
    fun showFloatingConfirmationDialog(
        title: String,
        message: String,
        confirmText: String = "Xác nhận",
        confirmColor: Int? = null,
        cancelText: String = "Hủy bỏ",
        onCancel: (() -> Unit)? = null,
        onConfirm: () -> Unit
    ) {
        val root = rootViewProvider() ?: return
        if (root.findViewWithTag<View>("CONFIRM_MODAL_SCRIM") != null) return

        val theme = resolveBubbleThemeColors(context)
        val resolvedConfirmColor = confirmColor ?: theme.primary
        val confirmLuminance = Color.red(resolvedConfirmColor) * 0.299 +
            Color.green(resolvedConfirmColor) * 0.587 +
            Color.blue(resolvedConfirmColor) * 0.114
        val resolvedConfirmTextColor = when {
            resolvedConfirmColor == theme.primary -> theme.onPrimary
            confirmLuminance > 165.0 -> Color.BLACK
            else -> Color.WHITE
        }

        val dm = context.resources.displayMetrics
        val dialogWidth = (dm.widthPixels * 0.86f).toInt().coerceAtMost(dpToPx(380))

        val modalScrim = FrameLayout(context).apply {
            tag = "CONFIRM_MODAL_SCRIM"
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(theme.dialogBackdrop)
            elevation = dpToPx(100).toFloat()
            translationZ = dpToPx(100).toFloat()
            isClickable = true
            isFocusable = true
        }

        val dialogBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            }
            elevation = dpToPx(110).toFloat()
            translationZ = dpToPx(110).toFloat()
            background = BubblePixelStyleHelper.createThemedBackground(
                context = context,
                theme = theme,
                fillColor = theme.dialogBg,
                strokeColor = theme.dialogStroke,
                cornerDp = 16,
                strokeDp = 1,
                subtle = false
            )
            setPadding(dpToPx(18), dpToPx(18), dpToPx(18), dpToPx(18))
        }

        val titleTv = TextView(context).apply {
            text = title
            setTextColor(theme.textPrimary)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
        }
        dialogBox.addView(titleTv)

        val msgTv = TextView(context).apply {
            text = message
            setTextColor(theme.textSecondary)
            textSize = 12.5f
            setLineSpacing(dpToPx(2).toFloat(), 1.15f)
            setPadding(0, dpToPx(8), 0, dpToPx(16))
        }
        dialogBox.addView(msgTv)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val cancelBtn = TextView(context).apply {
            text = cancelText
            setTextColor(theme.textSecondary)
            textSize = 13f
            setPadding(dpToPx(14), dpToPx(8), dpToPx(14), dpToPx(8))
            isClickable = true
            setOnClickListener {
                root.removeView(modalScrim)
                onCancel?.invoke()
            }
        }
        btnRow.addView(cancelBtn)

        val confirmBtn = TextView(context).apply {
            text = confirmText
            setTextColor(resolvedConfirmTextColor)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            background = BubblePixelStyleHelper.createThemedBackground(
                context = context,
                theme = theme,
                fillColor = resolvedConfirmColor,
                strokeColor = resolvedConfirmColor,
                cornerDp = 8,
                strokeDp = 0,
                subtle = false
            )
            setPadding(dpToPx(16), dpToPx(8), dpToPx(16), dpToPx(8))
            isClickable = true
            setOnClickListener {
                root.removeView(modalScrim)
                onConfirm()
            }
        }
        btnRow.addView(confirmBtn)

        dialogBox.addView(btnRow)
        modalScrim.addView(dialogBox)

        modalScrim.setOnClickListener {
            root.removeView(modalScrim)
            onCancel?.invoke()
        }
        dialogBox.setOnClickListener { /* consume click */ }

        BubblePixelStyleHelper.applyBubbleTypography(dialogBox, context, theme.isPixelNature)
        root.addView(modalScrim)
        modalScrim.bringToFront()
    }

    /**
     * Displays a floating modal task configuration dialog allowing task pinning, custom alarm timing,
     * cascade alarm modes, and immediate alarm disarm.
     */
    fun showFloatingTaskConfigDialog(
        task: TaskItem,
        alarmId: String = "",
        existingAlarm: SmartAlarmEntity? = null,
        anchorView: View? = null
    ) {
        val root = rootViewProvider() ?: return
        if (root.findViewWithTag<View>("TASK_CONFIG_SCRIM") != null) return

        val dm = context.resources.displayMetrics
        val screenWidth = dm.widthPixels
        val screenHeight = dm.heightPixels
        val dialogWidth = (screenWidth * 0.92f).toInt().coerceAtMost(dpToPx(440))
        val dialogMaxHeight = (screenHeight * 0.74f).toInt().coerceAtMost(dpToPx(620))

        val cleanTitle = SystemAlarmHelper.cleanTaskTitle(task.title)
        val prefs = UserPreferences.getInstance(context)
        var isPinned = prefs.isTaskPinned(cleanTitle)

        val parsedDateTime = SystemAlarmHelper.parseDateTimeFromText(task.deadline)
        val targetCal = (parsedDateTime?.calendar?.clone() as? Calendar) ?: Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
        }
        existingAlarm?.takeIf {
            (it.status == SmartAlarmStatus.ACTIVE || it.status == SmartAlarmStatus.PROPOSED) &&
                it.targetTimeMillis > System.currentTimeMillis()
        }?.let { targetCal.timeInMillis = it.targetTimeMillis }
        var hour = targetCal.get(Calendar.HOUR_OF_DAY)
        var minute = targetCal.get(Calendar.MINUTE)
        var cascadeMode = existingAlarm?.cascadeMode?.let { AlarmCascadeMode.fromCode(it) } ?: AlarmCascadeMode.X1
        var cascadeIntervalMinutes = existingAlarm?.intervalMinutes?.coerceIn(5, 60) ?: 15
        var isAlarmEnabled = existingAlarm?.status == SmartAlarmStatus.ACTIVE

        val theme = resolveBubbleThemeColors(context)

        val modalScrim = FrameLayout(context).apply {
            tag = "TASK_CONFIG_SCRIM"
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(theme.dialogBackdrop)
            elevation = dpToPx(100).toFloat()
            translationZ = dpToPx(100).toFloat()
            isClickable = true
            isFocusable = true
        }

        val dialogContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            }
            elevation = dpToPx(110).toFloat()
            translationZ = dpToPx(110).toFloat()
            background = BubblePixelStyleHelper.createThemedBackground(
                context = context,
                theme = theme,
                fillColor = theme.dialogBg,
                strokeColor = theme.dialogStroke,
                cornerDp = 20,
                strokeDp = 1,
                subtle = false
            )
            setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16))
            isClickable = true
        }

        // Title Header
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dpToPx(10))
        }
        val iconTv = TextView(context).apply {
            text = "✏️"
            textSize = 16f
            setPadding(0, 0, dpToPx(8), 0)
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val headerTitle = TextView(context).apply {
            text = "Cấu Hình Nhiệm Vụ"
            setTextColor(theme.textPrimary)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
        }
        val headerSub = TextView(context).apply {
            text = cleanTitle
            setTextColor(theme.textSecondary)
            textSize = 11.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        titleCol.addView(headerTitle)
        titleCol.addView(headerSub)
        headerRow.addView(iconTv)
        headerRow.addView(titleCol)
        dialogContainer.addView(headerRow)

        // Scrollable Body with safe max height constraint
        val bodyScroll = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val maxHeight = (context.resources.displayMetrics.heightPixels * 0.60f).toInt().coerceAtMost(dpToPx(480))
                val customHeightSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST)
                super.onMeasure(widthMeasureSpec, customHeightSpec)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            isFillViewport = true
        }
        val bodyLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Task Pinning Toggle Row
        val togglePinRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = BubblePixelStyleHelper.createThemedBackground(
                context = context,
                theme = theme,
                fillColor = if (isPinned) theme.pinPillBg else theme.innerCardBg,
                strokeColor = if (isPinned) theme.taskRowStrokePinned else theme.innerCardStroke,
                cornerDp = 8,
                strokeDp = 1,
                subtle = true
            )
            setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(10)
            }
            isClickable = true
        }

        val pinIconTv = TextView(context).apply {
            text = if (isPinned) "📌" else "📍"
            textSize = 16f
            setPadding(0, 0, dpToPx(8), 0)
        }
        val pinLabelCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pinLabelMain = TextView(context).apply {
            text = "Ghim lên đầu danh sách"
            setTextColor(theme.textPrimary)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val pinLabelSub = TextView(context).apply {
            text = if (isPinned) "Luôn hiển thị ở vị trí ưu tiên trên bảng nhiệm vụ" else "Không ghim ưu tiên"
            setTextColor(theme.textSecondary)
            textSize = 10.5f
        }
        val pinCheckTv = TextView(context).apply {
            text = if (isPinned) "☑" else "☐"
            setTextColor(if (isPinned) theme.pinPillText else theme.textMuted)
            textSize = 18f
        }
        pinLabelCol.addView(pinLabelMain)
        pinLabelCol.addView(pinLabelSub)
        togglePinRow.addView(pinIconTv)
        togglePinRow.addView(pinLabelCol)
        togglePinRow.addView(pinCheckTv)

        togglePinRow.setOnClickListener {
            isPinned = !isPinned
            pinIconTv.text = if (isPinned) "📌" else "📍"
            pinCheckTv.text = if (isPinned) "☑" else "☐"
            pinCheckTv.setTextColor(if (isPinned) theme.pinPillText else theme.textMuted)
            pinLabelSub.text = if (isPinned) "Luôn hiển thị ở vị trí ưu tiên trên bảng nhiệm vụ" else "Không ghim ưu tiên"
            BubblePixelStyleHelper.setThemedFillAndStroke(
                togglePinRow.background,
                if (isPinned) theme.pinPillBg else theme.innerCardBg,
                dpToPx(1),
                if (isPinned) theme.taskRowStrokePinned else theme.innerCardStroke
            )
        }
        bodyLayout.addView(togglePinRow)

        // Section 2: Checkbox Báo Thức
        val toggleAlarmRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = BubblePixelStyleHelper.createThemedBackground(
                context = context,
                theme = theme,
                fillColor = theme.alarmIdleBg,
                strokeColor = theme.alarmIdleStroke,
                cornerDp = 8,
                strokeDp = 1,
                subtle = true
            )
            setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))
            isClickable = true
        }

        val checkTv = TextView(context).apply {
            text = if (isAlarmEnabled) "☑" else "☐"
            setTextColor(if (isAlarmEnabled) theme.accent else theme.textMuted)
            textSize = 18f
            setPadding(0, 0, dpToPx(8), 0)
        }
        val labelCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val labelMain = TextView(context).apply {
            text = "Đặt báo thức nhắc nhở"
            setTextColor(theme.textPrimary)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val labelSub = TextView(context).apply {
            text = if (isAlarmEnabled) "Bật chuông báo hệ thống khi đến hạn" else "Không đặt chuông báo cho việc này"
            setTextColor(theme.textSecondary)
            textSize = 10.5f
        }
        labelCol.addView(labelMain)
        labelCol.addView(labelSub)
        toggleAlarmRow.addView(checkTv)
        toggleAlarmRow.addView(labelCol)
        bodyLayout.addView(toggleAlarmRow)

        // Alarm configuration controls container
        val alarmConfigContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dpToPx(8), 0, 0)
            visibility = if (isAlarmEnabled) View.VISIBLE else View.GONE
        }

        // Time display
        val timeDisplayBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = BubblePixelStyleHelper.createThemedBackground(
                context = context,
                theme = theme,
                fillColor = theme.innerCardBg,
                strokeColor = theme.innerCardStroke,
                cornerDp = 10,
                strokeDp = 1,
                subtle = true
            )
            setPadding(0, dpToPx(8), 0, dpToPx(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(6)
            }
        }
        val timeTv = TextView(context).apply {
            text = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
            setTextColor(theme.accent)
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
        }
        val dateSubTv = TextView(context).apply {
            text = "📅 ${parsedDateTime?.dateLabel ?: "Hôm nay"} • ${if (task.deadline.isNotBlank()) task.deadline else "Gợi ý tự động"}"
            setTextColor(theme.textSecondary)
            textSize = 10f
        }
        timeDisplayBox.addView(timeTv)
        timeDisplayBox.addView(dateSubTv)
        alarmConfigContainer.addView(timeDisplayBox)

        fun updateTimeDisplay() {
            timeTv.text = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
            targetCal.set(Calendar.HOUR_OF_DAY, hour)
            targetCal.set(Calendar.MINUTE, minute)
            targetCal.set(Calendar.SECOND, 0)
            targetCal.set(Calendar.MILLISECOND, 0)
        }

        // Delta buttons (-15, -5, +5, +15)
        val deltaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(8)
            }
        }
        listOf(-15, -5, 5, 15).forEach { delta ->
            val deltaBtn = TextView(context).apply {
                text = if (delta > 0) "+${delta}p" else "${delta}p"
                setTextColor(theme.textPrimary)
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = BubblePixelStyleHelper.createThemedBackground(
                    context = context,
                    theme = theme,
                    fillColor = theme.innerCardBg,
                    strokeColor = theme.innerCardStroke,
                    cornerDp = 6,
                    strokeDp = 1,
                    subtle = true
                )
                setPadding(0, dpToPx(6), 0, dpToPx(6))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dpToPx(2), 0, dpToPx(2), 0)
                }
                isClickable = true
                setOnClickListener {
                    val total = (hour * 60 + minute + delta + 1440) % 1440
                    hour = total / 60
                    minute = total % 60
                    updateTimeDisplay()
                }
            }
            deltaRow.addView(deltaBtn)
        }
        alarmConfigContainer.addView(deltaRow)

        // Cascade mode selector
        val cascadeLabel = TextView(context).apply {
            text = "CHẾ ĐỘ CHUÔNG BÁO LIÊN TIẾP:"
            setTextColor(theme.emerald)
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dpToPx(4))
        }
        alarmConfigContainer.addView(cascadeLabel)

        val cascadeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(8)
            }
        }

        val cascadeViews = mutableListOf<TextView>()
        AlarmCascadeMode.entries.forEach { mode ->
            val modeBtn = TextView(context).apply {
                text = mode.code
                setTextColor(if (mode == cascadeMode) theme.thinkingSelectedText else theme.thinkingIdleText)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = BubblePixelStyleHelper.createThemedBackground(
                    context = context,
                    theme = theme,
                    fillColor = if (mode == cascadeMode) theme.thinkingSelectedBg else theme.thinkingIdleBg,
                    strokeColor = if (mode == cascadeMode) theme.thinkingSelectedStroke else theme.thinkingIdleStroke,
                    cornerDp = 6,
                    strokeDp = 1,
                    subtle = mode != cascadeMode
                )
                setPadding(dpToPx(4), dpToPx(8), dpToPx(4), dpToPx(8))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dpToPx(2), 0, dpToPx(2), 0)
                }
                isClickable = true
                setOnClickListener {
                    cascadeMode = mode
                    cascadeViews.forEachIndexed { idx, v ->
                        val m = AlarmCascadeMode.entries[idx]
                        val sel = m == cascadeMode
                        v.setTextColor(if (sel) theme.thinkingSelectedText else theme.thinkingIdleText)
                        BubblePixelStyleHelper.setThemedFillAndStroke(
                            v.background,
                            if (sel) theme.thinkingSelectedBg else theme.thinkingIdleBg,
                            dpToPx(1),
                            if (sel) theme.thinkingSelectedStroke else theme.thinkingIdleStroke
                        )
                    }
                }
            }
            cascadeViews.add(modeBtn)
            cascadeRow.addView(modeBtn)
        }
        alarmConfigContainer.addView(cascadeRow)

        // Smart Alarm customizable interval selection: Options (5m, 10m, 15m default, 30m)
        val intervalLabel = TextView(context).apply {
            text = "KHOẢNG CÁCH GIỮA CÁC LẦN CHUÔNG:"
            setTextColor(theme.accent)
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dpToPx(4), 0, dpToPx(4))
        }
        alarmConfigContainer.addView(intervalLabel)

        val intervalRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(8)
            }
        }

        val intervalOptions = listOf(5, 10, 15, 20, 30)
        val intervalViews = mutableListOf<TextView>()
        intervalOptions.forEach { minutes ->
            val intervalBtn = TextView(context).apply {
                text = "${minutes}p"
                setTextColor(if (minutes == cascadeIntervalMinutes) theme.thinkingSelectedText else theme.thinkingIdleText)
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = BubblePixelStyleHelper.createThemedBackground(
                    context = context,
                    theme = theme,
                    fillColor = if (minutes == cascadeIntervalMinutes) theme.thinkingSelectedBg else theme.thinkingIdleBg,
                    strokeColor = if (minutes == cascadeIntervalMinutes) theme.thinkingSelectedStroke else theme.thinkingIdleStroke,
                    cornerDp = 6,
                    strokeDp = 1,
                    subtle = minutes != cascadeIntervalMinutes
                )
                setPadding(dpToPx(4), dpToPx(6), dpToPx(4), dpToPx(6))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dpToPx(2), 0, dpToPx(2), 0)
                }
                isClickable = true
                setOnClickListener {
                    cascadeIntervalMinutes = minutes
                    intervalViews.forEachIndexed { idx, v ->
                        val m = intervalOptions[idx]
                        val sel = m == cascadeIntervalMinutes
                        v.setTextColor(if (sel) theme.thinkingSelectedText else theme.thinkingIdleText)
                        BubblePixelStyleHelper.setThemedFillAndStroke(
                            v.background,
                            if (sel) theme.thinkingSelectedBg else theme.thinkingIdleBg,
                            dpToPx(1),
                            if (sel) theme.thinkingSelectedStroke else theme.thinkingIdleStroke
                        )
                    }
                }
            }
            intervalViews.add(intervalBtn)
            intervalRow.addView(intervalBtn)
        }
        alarmConfigContainer.addView(intervalRow)

        // Cancel existing alarm button if active
        if (existingAlarm?.status == SmartAlarmStatus.ACTIVE) {
            val cancelAlarmBtn = TextView(context).apply {
                text = "🗑 Hủy bỏ chuông báo này ngay lập tức"
                setTextColor(theme.rose)
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = BubblePixelStyleHelper.createThemedBackground(
                    context = context,
                    theme = theme,
                    fillColor = theme.cancelledPillBg,
                    strokeColor = theme.cancelledPillStroke,
                    cornerDp = 6,
                    strokeDp = 1,
                    subtle = true
                )
                setPadding(0, dpToPx(6), 0, dpToPx(6))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dpToPx(4)
                }
                isClickable = true
                setOnClickListener {
                    val activeAlarmId = existingAlarm?.alarmId ?: alarmId
                    val proposedTime = parsedDateTime?.timeLabel ?: "Hẹn giờ"
                    val generatedAlarmId = SystemAlarmHelper.generateAlarmId(cleanTitle, targetCal)
                    val disarmed = (existingAlarm ?: SmartAlarmEntity(
                        alarmId = activeAlarmId,
                        taskTitle = cleanTitle,
                        targetTimeMillis = targetCal.timeInMillis,
                        targetDateLabel = proposedTime,
                        status = SmartAlarmStatus.PROPOSED
                    )).copy(status = SmartAlarmStatus.PROPOSED, updatedAt = System.currentTimeMillis())

                    taskBoardController?.onAlarmStateUpdated(
                        alarmId = activeAlarmId,
                        generatedAlarmId = generatedAlarmId,
                        cleanTitle = cleanTitle,
                        entity = disarmed
                    )

                    SystemAlarmHelper.markTaskProposed(context, cleanTitle, activeAlarmId, generatedAlarmId)
                    isAlarmEnabled = false
                    checkTv.text = "☐"
                    checkTv.setTextColor(theme.textMuted)
                    labelSub.text = "Không đặt chuông báo cho việc này"
                    alarmConfigContainer.visibility = View.GONE
                    Toast.makeText(context, "Đã tắt chuông báo cho: ${cleanTitle.take(20)}...", Toast.LENGTH_SHORT).show()
                }
            }
            alarmConfigContainer.addView(cancelAlarmBtn)
        }

        toggleAlarmRow.setOnClickListener {
            isAlarmEnabled = !isAlarmEnabled
            checkTv.text = if (isAlarmEnabled) "☑" else "☐"
            checkTv.setTextColor(if (isAlarmEnabled) theme.accent else theme.textMuted)
            labelSub.text = if (isAlarmEnabled) "Bật chuông báo hệ thống khi đến hạn" else "Không đặt chuông báo cho việc này"
            alarmConfigContainer.visibility = if (isAlarmEnabled) View.VISIBLE else View.GONE
        }

        bodyLayout.addView(alarmConfigContainer)
        bodyScroll.addView(bodyLayout)
        dialogContainer.addView(bodyScroll)

        // Bottom Actions Row (Đóng / Lưu thiết lập)
        val bottomActions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dpToPx(12), 0, 0)
        }

        val closeBtn = TextView(context).apply {
            text = "Đóng"
            setTextColor(theme.textSecondary)
            textSize = 12.5f
            setPadding(dpToPx(14), dpToPx(8), dpToPx(14), dpToPx(8))
            isClickable = true
            setOnClickListener {
                root.removeView(modalScrim)
            }
        }
        bottomActions.addView(closeBtn)

        val saveBtn = TextView(context).apply {
            text = "Lưu thiết lập"
            setTextColor(theme.onPrimary)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            background = BubblePixelStyleHelper.createThemedBackground(
                context = context,
                theme = theme,
                fillColor = theme.primary,
                strokeColor = theme.primary,
                cornerDp = 8,
                strokeDp = 0,
                subtle = false
            )
            setPadding(dpToPx(16), dpToPx(8), dpToPx(16), dpToPx(8))
            isClickable = true
            setOnClickListener {
                prefs.setTaskPinned(cleanTitle, isPinned)

                if (isAlarmEnabled) {
                    if (existingAlarm != null) {
                        SystemAlarmHelper.disarmAlarmHardwareOnly(context, cleanTitle, existingAlarm.alarmId)
                    }
                    val res = SystemAlarmHelper.scheduleSmartAlarms(
                        context = context,
                        taskTitle = cleanTitle,
                        targetCalendar = targetCal,
                        mode = cascadeMode,
                        intervalMinutes = cascadeIntervalMinutes
                    )
                    res.onSuccess {
                        val activeAlarmId = existingAlarm?.alarmId ?: alarmId
                        val savedTimeLabel = String.format(Locale.getDefault(), "%02d:%02d (%s)", targetCal.get(Calendar.HOUR_OF_DAY), targetCal.get(Calendar.MINUTE), cascadeMode.code)
                        val generatedAlarmId = SystemAlarmHelper.generateAlarmId(cleanTitle, targetCal)
                        val armed = (existingAlarm ?: SmartAlarmEntity(
                            alarmId = generatedAlarmId,
                            taskTitle = cleanTitle,
                            targetTimeMillis = targetCal.timeInMillis,
                            targetDateLabel = savedTimeLabel,
                            cascadeMode = cascadeMode.code,
                            intervalMinutes = cascadeIntervalMinutes,
                            status = SmartAlarmStatus.ACTIVE
                        )).copy(
                            alarmId = generatedAlarmId,
                            targetTimeMillis = targetCal.timeInMillis,
                            targetDateLabel = savedTimeLabel,
                            cascadeMode = cascadeMode.code,
                            intervalMinutes = cascadeIntervalMinutes,
                            status = SmartAlarmStatus.ACTIVE,
                            updatedAt = System.currentTimeMillis()
                        )

                        taskBoardController?.onAlarmStateUpdated(
                            alarmId = activeAlarmId,
                            generatedAlarmId = generatedAlarmId,
                            cleanTitle = cleanTitle,
                            entity = armed
                        )

                        val pinMsg = if (isPinned) " (Đã ghim ưu tiên)" else ""
                        Toast.makeText(context, "Đã lên lịch báo thức$pinMsg ($savedTimeLabel)!", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "Lỗi đặt báo thức: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val activeAlarmId = existingAlarm?.alarmId ?: alarmId
                    val proposedTime = parsedDateTime?.timeLabel ?: "Hẹn giờ"
                    val generatedAlarmId = SystemAlarmHelper.generateAlarmId(cleanTitle, targetCal)
                    val disarmed = (existingAlarm ?: SmartAlarmEntity(
                        alarmId = activeAlarmId,
                        taskTitle = cleanTitle,
                        targetTimeMillis = targetCal.timeInMillis,
                        targetDateLabel = proposedTime,
                        status = SmartAlarmStatus.PROPOSED
                    )).copy(status = SmartAlarmStatus.PROPOSED, updatedAt = System.currentTimeMillis())

                    taskBoardController?.onAlarmStateUpdated(
                        alarmId = activeAlarmId,
                        generatedAlarmId = generatedAlarmId,
                        cleanTitle = cleanTitle,
                        entity = disarmed
                    )

                    SystemAlarmHelper.markTaskProposed(context, cleanTitle, activeAlarmId, generatedAlarmId)

                    val pinMsg = if (isPinned) "Đã ghim nhiệm vụ lên đầu!" else "Đã lưu thiết lập nhiệm vụ!"
                    Toast.makeText(context, pinMsg, Toast.LENGTH_SHORT).show()
                }

                root.removeView(modalScrim)
                taskBoardController?.refreshTasksBoardOnly()
            }
        }
        bottomActions.addView(saveBtn)

        dialogContainer.addView(bottomActions)
        modalScrim.addView(dialogContainer)

        modalScrim.setOnClickListener {
            root.removeView(modalScrim)
        }
        dialogContainer.setOnClickListener { /* prevent closing */ }

        BubblePixelStyleHelper.applyBubbleTypography(dialogContainer, context, theme.isPixelNature)
        root.addView(modalScrim)
        modalScrim.bringToFront()
    }

    /**
     * Dismisses any active modal scrims to ensure zero memory leaks when bubble collapses or closes.
     */
    fun dismissActiveDialogs() {
        val root = rootViewProvider() ?: return
        root.findViewWithTag<View>("CONFIRM_MODAL_SCRIM")?.let { root.removeView(it) }
        root.findViewWithTag<View>("TASK_CONFIG_SCRIM")?.let { root.removeView(it) }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
