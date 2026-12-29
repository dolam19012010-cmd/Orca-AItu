package com.csorca.orcaaitu.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.SmartAlarmEntity
import com.csorca.orcaaitu.data.local.SmartAlarmStatus
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.alarm.AlarmCascadeMode
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.filter.ParsedSummary
import com.csorca.orcaaitu.domain.filter.SummaryParser
import com.csorca.orcaaitu.domain.filter.TaskItem
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.components.PixelTaskVisualState
import com.csorca.orcaaitu.ui.components.createPixelArtIconDrawable
import com.csorca.orcaaitu.ui.components.resolvePixelTaskVisualState
import com.csorca.orcaaitu.domain.filter.TaskStatus
import com.csorca.orcaaitu.ui.components.PixelVfxParticleEngine
import com.csorca.orcaaitu.ui.components.TaskDissolveEngine
import com.csorca.orcaaitu.ui.components.TaskDissolveKind
import com.csorca.orcaaitu.ui.components.TaskDissolveOverlayView
import com.csorca.orcaaitu.ui.theme.BubblePixelStyleHelper
import com.csorca.orcaaitu.ui.theme.BubbleThemeColors
import com.csorca.orcaaitu.ui.theme.resolveBubbleThemeColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Controller responsible for task board state, rendering task rows, gesture swipe interactions,
 * alarm toggling, and fast in-place diffing (< 0.05ms).
 *
 * Preserves commit invariants:
 * - c7d2d0e: Chat room jump via chatRefId.
 * - 422ffcb: Alarm toggle disarms hardware only and sets PROPOSED status (never CANCELLED).
 * - f2912ee: Rollover past alarm to tomorrow + toast.
 */
class BubbleTaskBoardController(
    private val context: Context,
    private val serviceScope: CoroutineScope,
    private val getBubbleRootView: () -> ViewGroup?,
    private val getParsedSummary: () -> ParsedSummary?,
    private val hasAdviceProvider: () -> Boolean,
    private val isExpandedProvider: () -> Boolean,
    private val onCollapseRequested: (ViewGroup) -> Unit
) {
    var dialogRenderer: BubbleDialogRenderer? = null

    @Volatile
    var alarmDbMap: Map<String, SmartAlarmEntity> = emptyMap()
        internal set

    @Volatile
    var alarmNormalizedTitleMap: Map<String, SmartAlarmEntity> = emptyMap()
        internal set

    val dismissedTaskTitles: MutableSet<String> = mutableSetOf()

    @Volatile
    var isSwipeAnimating: Boolean = false
        internal set

    @Volatile
    var isUserInteractingWithTask: Boolean = false
        internal set

    @Volatile
    var hasPendingTaskBoardUpdate: Boolean = false
        internal set

    private var currentTasksBoardLayout: LinearLayout? = null
    private var currentCardLayoutRef: View? = null
    private val activeRootVfxOverlays = mutableListOf<Pair<TaskDissolveOverlayView, ValueAnimator>>()

    private val px1 by lazy { dpToPx(1) }
    private val px2 by lazy { dpToPx(2) }
    private val px3 by lazy { dpToPx(3) }
    private val px4 by lazy { dpToPx(4) }
    private val px6 by lazy { dpToPx(6) }
    private val px7 by lazy { dpToPx(7) }
    private val px8 by lazy { dpToPx(8) }
    private val px10 by lazy { dpToPx(10) }
    private val px14 by lazy { dpToPx(14) }
    private val px20 by lazy { dpToPx(20) }
    private val px24 by lazy { dpToPx(24) }
    private val px38 by lazy { dpToPx(38) }

    internal class TaskRowHolder(
        val container: FrameLayout,
        val bgSwipeLayout: FrameLayout,
        val leftSwipeAction: LinearLayout,
        val rightSwipeAction: LinearLayout,
        val taskRow: LinearLayout,
        var rowBgDrawable: Drawable,
        val titleRow: LinearLayout,
        val checkCircle: TextView,
        val title: TextView,
        val badgeRow: ViewGroup,
        val pinPill: TextView,
        val deadlinePill: TextView,
        var deadlinePillDrawable: Drawable,
        val sourcePill: TextView,
        val actionRow: LinearLayout,
        val alarmPill: TextView,
        var alarmPillDrawable: Drawable,
        val cancelledPill: TextView,
        var boundTask: TaskItem? = null,
        var boundAlarmId: String? = null,
        var boundAlarm: SmartAlarmEntity? = null,
        var boundTargetCal: Calendar? = null,
        var boundGeneratedAlarmId: String? = null,
        var boundProposedTime: String = "Hẹn giờ",
        var boundIsAlarmActive: Boolean = false,
        var lastRowStyleKey: Int = -1,
        var lastThemeKey: String = "",
        var lastThemeIsPixelNature: Boolean? = null,
        var lastDeadlinePlanned: Boolean? = null,
        var lastAlarmVisualActive: Boolean? = null,
        var lastAlarmVisualText: String? = null,
        var collapseAnimator: ValueAnimator? = null,
        var dissolveOverlay: TaskDissolveOverlayView? = null
    )

    fun attachBoard(tasksBoardLayout: LinearLayout, cardLayout: View) {
        currentTasksBoardLayout = tasksBoardLayout
        currentCardLayoutRef = cardLayout
    }

    fun clearEmptyBox() {
        currentTasksBoardLayout?.findViewWithTag<View>("EMPTY_BOX_TAG")?.let { currentTasksBoardLayout?.removeView(it) }
    }

    fun populateTaskBoard(container: LinearLayout, cardLayout: View, hasAdvice: Boolean = false) {
        if ((isSwipeAnimating || isUserInteractingWithTask) && container.childCount > 0) {
            hasPendingTaskBoardUpdate = true
            return
        }
        val parsed = getParsedSummary() ?: SummaryParser.parse("")
        val speakableParsed = SystemAlarmHelper.filterOutCancelledFast(parsed, alarmNormalizedTitleMap)

        // Filter out dismissed tasks and completed tasks from parsed TODO/Planned
        val parsedTasksToDo = speakableParsed.tasksToDo.filterNot { task ->
            dismissedTaskTitles.any { SystemAlarmHelper.isTitleMatching(task.title, it) } ||
            SystemAlarmHelper.isTaskCompletedFast(task.title, alarmNormalizedTitleMap)
        }
        val parsedTasksPlanned = speakableParsed.tasksPlanned.filterNot { task ->
            dismissedTaskTitles.any { SystemAlarmHelper.isTitleMatching(task.title, it) } ||
            SystemAlarmHelper.isTaskCompletedFast(task.title, alarmNormalizedTitleMap)
        }
        val parsedTasksDone = speakableParsed.tasksDone.filterNot { task ->
            dismissedTaskTitles.any { SystemAlarmHelper.isTitleMatching(task.title, it) } ||
            SystemAlarmHelper.isTaskCompletedFast(task.title, alarmNormalizedTitleMap)
        }
        val (revertedToDoFromDone, stillDoneTasks) = parsedTasksDone.partition { task ->
            val matchingStatus = SystemAlarmHelper.findMatchingAlarmFast(task.title, alarmNormalizedTitleMap)?.status
            !SystemAlarmHelper.isTaskEffectivelyCompleted(task.status, matchingStatus)
        }

        val allTasksToDo = (parsedTasksToDo + revertedToDoFromDone).distinctBy { it.title }
        val allTasksPlanned = parsedTasksPlanned
        val allTasksDone = stillDoneTasks

        val prefs = UserPreferences.getInstance(context)
        val pinnedTitles = prefs.getPinnedTaskTitles()

        fun isTaskPinned(task: TaskItem): Boolean {
            if (pinnedTitles.isEmpty()) return false
            val clean = SystemAlarmHelper.cleanTaskTitle(task.title)
            return pinnedTitles.any { SystemAlarmHelper.isTitleMatching(clean, it) || clean.equals(it, ignoreCase = true) }
        }

        val (pinnedToDo, unpinnedToDo) = allTasksToDo.partition { isTaskPinned(it) }
        val (pinnedPlanned, unpinnedPlanned) = allTasksPlanned.partition { isTaskPinned(it) }

        class TaskRowItem(val task: TaskItem, val isPlanned: Boolean, val isPinned: Boolean)
        val taskItems = ArrayList<TaskRowItem>(allTasksToDo.size + allTasksPlanned.size + allTasksDone.size)
        pinnedToDo.forEach { taskItems.add(TaskRowItem(it, isPlanned = false, isPinned = true)) }
        pinnedPlanned.forEach { taskItems.add(TaskRowItem(it, isPlanned = true, isPinned = true)) }
        unpinnedToDo.forEach { taskItems.add(TaskRowItem(it, isPlanned = false, isPinned = false)) }
        unpinnedPlanned.forEach { taskItems.add(TaskRowItem(it, isPlanned = true, isPinned = false)) }
        allTasksDone.forEach { taskItems.add(TaskRowItem(it, isPlanned = false, isPinned = false)) }

        if (taskItems.isEmpty()) {
            if (container.childCount > 0) {
                container.removeAllViews()
            }
            container.visibility = View.GONE
            return
        }

        container.clipChildren = false
        container.clipToPadding = false
        container.visibility = View.VISIBLE
        val targetCount = taskItems.size
        val currentCount = container.childCount

        // In-Place Diff:
        // 1. Remove excess trailing children if targetCount < currentCount
        if (currentCount > targetCount) {
            container.removeViews(targetCount, currentCount - targetCount)
        }

        // 2. In-place update existing child views via TaskRowHolder (< 0.05ms)
        val updateCount = minOf(currentCount, targetCount)
        for (i in 0 until updateCount) {
            val child = container.getChildAt(i)
            val holder = child.tag as? TaskRowHolder
            val item = taskItems[i]
            if (holder != null) {
                bindTaskRow(holder, item.task, item.isPlanned, cardLayout, item.isPinned)
            } else {
                val newView = renderTaskRow(item.task, item.isPlanned, cardLayout, item.isPinned)
                container.removeViewAt(i)
                container.addView(newView, i)
            }
        }

        // 3. Append only new views if needed
        for (i in updateCount until targetCount) {
            val item = taskItems[i]
            container.addView(renderTaskRow(item.task, item.isPlanned, cardLayout, item.isPinned))
        }
    }

    fun refreshTasksBoardOnly() {
        val board = currentTasksBoardLayout ?: return
        val card = currentCardLayoutRef ?: return
        val hasAdvice = hasAdviceProvider()
        populateTaskBoard(board, card, hasAdvice = hasAdvice)
    }

    fun updateAlarmsFromDb(alarms: List<SmartAlarmEntity>) {
        alarmDbMap = alarms.associateBy { it.alarmId }
        alarmNormalizedTitleMap = SystemAlarmHelper.buildNormalizedTitleMap(alarms)
        if (isExpandedProvider()) {
            if (!isSwipeAnimating && !isUserInteractingWithTask) {
                currentTasksBoardLayout?.let { board ->
                    currentCardLayoutRef?.let { card ->
                        populateTaskBoard(board, card, hasAdvice = hasAdviceProvider())
                    }
                }
            } else {
                hasPendingTaskBoardUpdate = true
            }
        }
    }

    fun clearActiveVfxOverlays() {
        val snapshot = activeRootVfxOverlays.toList()
        activeRootVfxOverlays.clear()
        for ((overlay, anim) in snapshot) {
            anim.cancel()
            (overlay.parent as? ViewGroup)?.removeView(overlay)
        }
    }

    fun clearSessionTransientState() {
        clearActiveVfxOverlays()
        currentTasksBoardLayout?.let { board ->
            for (i in 0 until board.childCount) {
                val holder = board.getChildAt(i).tag as? TaskRowHolder ?: continue
                holder.collapseAnimator?.cancel()
                holder.collapseAnimator = null
            }
        }
        currentTasksBoardLayout = null
        currentCardLayoutRef = null
        dismissedTaskTitles.clear()
        isSwipeAnimating = false
        isUserInteractingWithTask = false
        hasPendingTaskBoardUpdate = false
    }

    fun resetDismissedTasks() {
        dismissedTaskTitles.clear()
        isSwipeAnimating = false
        isUserInteractingWithTask = false
        hasPendingTaskBoardUpdate = false
    }

    fun filterCancelledTasks(summary: ParsedSummary): ParsedSummary {
        return SystemAlarmHelper.filterOutCancelledFast(summary, alarmNormalizedTitleMap)
    }

    fun onAlarmStateUpdated(
        alarmId: String,
        generatedAlarmId: String,
        cleanTitle: String,
        entity: SmartAlarmEntity
    ) {
        alarmDbMap = alarmDbMap + (alarmId to entity) + (generatedAlarmId to entity)
        alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(cleanTitle) to entity)
    }

    private fun updateAlarmPillVisuals(holder: TaskRowHolder, theme: BubbleThemeColors = resolveBubbleThemeColors(context)) {
        val active = holder.boundIsAlarmActive
        val activeText = holder.boundAlarm?.targetDateLabel?.takeIf { active && it.isNotBlank() } ?: holder.boundProposedTime
        val targetText = if (theme.isPixelNature) {
            if (active) "✓ $activeText" else "Đặt ${holder.boundProposedTime}"
        } else {
            if (active) "✓ Đã đặt $activeText" else "🔔 Đặt ${holder.boundProposedTime}"
        }
        if (holder.lastAlarmVisualText != targetText) {
            holder.alarmPill.text = targetText
            holder.lastAlarmVisualText = targetText
        }
        if (holder.lastAlarmVisualActive != active) {
            val tint = if (active) theme.alarmActiveText else theme.alarmIdleText
            holder.alarmPill.setTextColor(tint)
            if (theme.isPixelNature) {
                holder.alarmPill.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    createPixelArtIconDrawable(
                        context = context,
                        kind = if (active) AituIconKind.CHECK else AituIconKind.ALARM_CLOCK,
                        tintArgb = tint,
                        sizeDp = 11,
                        active = active
                    ),
                    null,
                    null,
                    null
                )
                holder.alarmPill.compoundDrawablePadding = px4
            } else {
                holder.alarmPill.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
            }
            BubblePixelStyleHelper.setThemedFillAndStroke(
                holder.alarmPillDrawable,
                if (active) theme.alarmActiveBg else theme.alarmIdleBg,
                px1,
                if (active) theme.alarmActiveStroke else theme.alarmIdleStroke
            )
            holder.lastAlarmVisualActive = active
        }
    }

    private fun bindTaskRow(
        holder: TaskRowHolder,
        task: TaskItem,
        isPlanned: Boolean,
        cardLayout: View,
        isPinnedOverride: Boolean? = null
    ) {
        val cleanTitle = SystemAlarmHelper.cleanTaskTitle(task.title)
        val isPinned = isPinnedOverride ?: UserPreferences.getInstance(context).isTaskPinned(cleanTitle)

        val parsedDt = SystemAlarmHelper.parseDateTimeFromText(task.deadline)
        val targetCal = parsedDt?.calendar ?: Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
        val generatedAlarmId = SystemAlarmHelper.generateAlarmId(cleanTitle, targetCal)
        val existingAlarm = alarmDbMap[generatedAlarmId] ?: SystemAlarmHelper.findMatchingAlarmFast(cleanTitle, alarmNormalizedTitleMap)
        val alarmId = existingAlarm?.alarmId ?: generatedAlarmId

        val isCancelled = existingAlarm?.status == SmartAlarmStatus.CANCELLED
        val isCompleted = SystemAlarmHelper.isTaskEffectivelyCompleted(task.status, existingAlarm?.status)
        val isAlarmActive = existingAlarm?.status == SmartAlarmStatus.ACTIVE
        val proposedTime = parsedDt?.timeLabel ?: "Hẹn giờ"

        holder.boundTask = task
        holder.boundAlarmId = alarmId
        holder.boundAlarm = existingAlarm
        holder.boundTargetCal = targetCal
        holder.boundGeneratedAlarmId = generatedAlarmId
        holder.boundProposedTime = proposedTime
        holder.boundIsAlarmActive = isAlarmActive

        // Reset visual translation, running animators, layout height/margin, & swipe actions
        holder.taskRow.animate().cancel()
        holder.collapseAnimator?.cancel()
        holder.collapseAnimator = null
        holder.dissolveOverlay?.let { overlay ->
            (overlay.parent as? ViewGroup)?.removeView(overlay)
            holder.dissolveOverlay = null
        }
        if (holder.taskRow.translationX != 0f) holder.taskRow.translationX = 0f
        if (holder.taskRow.alpha != 1.0f) holder.taskRow.alpha = 1.0f
        if (holder.container.visibility != View.VISIBLE) holder.container.visibility = View.VISIBLE
        val containerLp = holder.container.layoutParams as? LinearLayout.LayoutParams
        if (containerLp != null && (containerLp.height != ViewGroup.LayoutParams.WRAP_CONTENT || containerLp.bottomMargin != px8)) {
            containerLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            containerLp.bottomMargin = px8
            holder.container.layoutParams = containerLp
        }
        if (holder.leftSwipeAction.visibility != View.GONE) holder.leftSwipeAction.visibility = View.GONE
        if (holder.rightSwipeAction.visibility != View.GONE) holder.rightSwipeAction.visibility = View.GONE

        // Foreground Card Background styling (cached per holder & themeKey, zero allocations)
        val theme = resolveBubbleThemeColors(context)
        val visualState = resolvePixelTaskVisualState(
            isCompleted = isCompleted,
            isCancelled = isCancelled,
            isToDoSection = !isPlanned,
            isPinned = isPinned,
            parsedDeadline = parsedDt
        )
        val themeChanged = holder.lastThemeKey != theme.themeKey
        if (themeChanged) {
            holder.lastThemeKey = theme.themeKey
            holder.lastDeadlinePlanned = null
            holder.lastAlarmVisualActive = null
            if (holder.lastThemeIsPixelNature != theme.isPixelNature) {
                holder.lastThemeIsPixelNature = theme.isPixelNature
                holder.rowBgDrawable = BubblePixelStyleHelper.createTaskCardBackground(
                    context = context,
                    theme = theme,
                    visualState = visualState,
                    seed = task.title.hashCode(),
                    fillColor = if (isCancelled) theme.taskRowCancelledBg else theme.taskRowBg,
                    strokeColor = theme.taskRowStrokeNormal,
                    cornerDp = 10,
                    strokeDp = 1
                )
                holder.taskRow.background = holder.rowBgDrawable
                holder.leftSwipeAction.background = BubblePixelStyleHelper.createThemedBackground(
                    context, theme, Color.parseColor("#10B981"), Color.parseColor("#10B981"), cornerDp = 10, strokeDp = 0
                )
                holder.rightSwipeAction.background = BubblePixelStyleHelper.createThemedBackground(
                    context, theme, Color.parseColor("#EF4444"), Color.parseColor("#EF4444"), cornerDp = 10, strokeDp = 0
                )
                holder.pinPill.background = BubblePixelStyleHelper.createThemedBackground(
                    context, theme, theme.pinPillBg, theme.taskRowStrokePinned, cornerDp = 4, strokeDp = 1, subtle = true
                )
                holder.deadlinePillDrawable = BubblePixelStyleHelper.createThemedBackground(
                    context, theme, theme.deadlinePlannedBg, theme.deadlinePlannedStroke, cornerDp = 4, strokeDp = 1, subtle = true
                )
                holder.deadlinePill.background = holder.deadlinePillDrawable
                holder.sourcePill.background = BubblePixelStyleHelper.createThemedBackground(
                    context, theme, theme.sourcePillBg, theme.sourcePillStroke, cornerDp = 4, strokeDp = 1, subtle = true
                )
                holder.alarmPillDrawable = BubblePixelStyleHelper.createThemedBackground(
                    context, theme, theme.alarmIdleBg, theme.alarmIdleStroke, cornerDp = 4, strokeDp = 1, subtle = true
                )
                holder.alarmPill.background = holder.alarmPillDrawable
                holder.cancelledPill.background = BubblePixelStyleHelper.createThemedBackground(
                    context, theme, theme.cancelledPillBg, theme.cancelledPillStroke, cornerDp = 4, strokeDp = 1, subtle = true
                )
                if (theme.isPixelNature) {
                    holder.checkCircle.layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    holder.checkCircle.gravity = Gravity.CENTER
                    holder.checkCircle.textSize = 13f
                    holder.checkCircle.setPadding(0, 0, px6, 0)
                    holder.checkCircle.background = null
                } else {
                    holder.checkCircle.layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    holder.checkCircle.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    holder.checkCircle.textSize = 15f
                    holder.checkCircle.setPadding(0, 0, px8, 0)
                    holder.checkCircle.background = null
                }
                (holder.badgeRow.layoutParams as? LinearLayout.LayoutParams)?.leftMargin =
                    if (theme.isPixelNature) 0 else px20
                (holder.actionRow.layoutParams as? LinearLayout.LayoutParams)?.leftMargin =
                    if (theme.isPixelNature) 0 else px20
                BubblePixelStyleHelper.applyBubbleTypography(holder.container, context, theme.isPixelNature)
            }

            holder.pinPill.setTextColor(theme.pinPillText)
            holder.pinPill.text = if (theme.isPixelNature) "Đã ghim" else "📌 Đã ghim"
            if (theme.isPixelNature) {
                holder.pinPill.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    createPixelArtIconDrawable(context, AituIconKind.PIN, theme.pinPillText, sizeDp = 11, active = true),
                    null, null, null
                )
                holder.pinPill.compoundDrawablePadding = px4
            } else {
                holder.pinPill.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
            }
            BubblePixelStyleHelper.setThemedFillAndStroke(holder.pinPill.background, theme.pinPillBg, px1, theme.taskRowStrokePinned)
            holder.sourcePill.setTextColor(theme.sourcePillText)
            if (theme.isPixelNature) {
                holder.sourcePill.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    createPixelArtIconDrawable(context, AituIconKind.CHAT_BUBBLE, theme.sourcePillText, sizeDp = 11, active = false),
                    null, null, null
                )
                holder.sourcePill.compoundDrawablePadding = px4
            } else {
                holder.sourcePill.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
            }
            BubblePixelStyleHelper.setThemedFillAndStroke(holder.sourcePill.background, theme.sourcePillBg, px1, theme.sourcePillStroke)
            holder.cancelledPill.setTextColor(theme.rose)
            holder.cancelledPill.text = if (theme.isPixelNature) "Đã hủy (Nhấn giữ khôi phục)" else "↺ Đã hủy (Nhấn giữ khôi phục)"
            if (theme.isPixelNature) {
                holder.cancelledPill.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    createPixelArtIconDrawable(context, AituIconKind.RESTORE, theme.rose, sizeDp = 11, active = true),
                    null, null, null
                )
                holder.cancelledPill.compoundDrawablePadding = px4
            } else {
                holder.cancelledPill.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
            }
            BubblePixelStyleHelper.setThemedFillAndStroke(holder.cancelledPill.background, theme.cancelledPillBg, px1, theme.cancelledPillStroke)
        }

        val rowStyleKey = when {
            isCancelled -> 1
            isCompleted -> 2
            isPinned -> 3
            isPlanned -> 4
            else -> 0
        }
        if (themeChanged || holder.lastRowStyleKey != rowStyleKey) {
            holder.lastRowStyleKey = rowStyleKey
            val strokeColor = when (rowStyleKey) {
                1 -> theme.taskRowStrokeCancelled
                2 -> theme.emerald
                3 -> theme.taskRowStrokePinned
                4 -> theme.taskRowStrokePlanned
                else -> theme.taskRowStrokeNormal
            }
            BubblePixelStyleHelper.setTaskCardStateAndFill(
                holder.rowBgDrawable,
                visualState,
                if (isCancelled) theme.taskRowCancelledBg else theme.taskRowBg,
                px1,
                strokeColor
            )
            if (theme.isPixelNature) {
                if (isCompleted) {
                    holder.checkCircle.visibility = View.VISIBLE
                    holder.checkCircle.text = BubblePixelStyleHelper.makePixelIconLabel(
                        context, AituIconKind.CHECK, theme.emerald, "", sizeDp = 15, active = true
                    )
                    holder.checkCircle.setTextColor(theme.emerald)
                } else {
                    holder.checkCircle.visibility = View.GONE
                    holder.checkCircle.text = ""
                }
            } else {
                holder.checkCircle.visibility = View.VISIBLE
                holder.checkCircle.text = when {
                    isCompleted -> "✓"
                    isCancelled -> "✕"
                    else -> "○"
                }
                holder.checkCircle.setTextColor(
                    when {
                        isCompleted -> theme.emerald
                        isCancelled -> theme.rose
                        else -> theme.textSecondary
                    }
                )
            }
            holder.title.setTextColor(if (isCompleted || isCancelled) theme.textMuted else theme.textPrimary)
            if (isCompleted || isCancelled) {
                holder.title.paintFlags = holder.title.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                holder.title.paintFlags = holder.title.paintFlags and android.graphics.Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }
        }
        if (holder.title.text != task.title) {
            holder.title.text = task.title
        }

        // Badge row pills (toggled visibility on pre-mounted views, zero allocations)
        val showPin = isPinned && !isCompleted && !isCancelled
        holder.pinPill.visibility = if (showPin) View.VISIBLE else View.GONE

        val showDeadline = task.deadline.isNotBlank()
        holder.deadlinePill.visibility = if (showDeadline) View.VISIBLE else View.GONE
        if (showDeadline) {
            val deadlineText = if (theme.isPixelNature) task.deadline else "⏰ ${task.deadline}"
            if (holder.deadlinePill.text != deadlineText) {
                holder.deadlinePill.text = deadlineText
            }
            if (holder.lastDeadlinePlanned != isPlanned) {
                holder.lastDeadlinePlanned = isPlanned
                val dTextCol = if (isPlanned) theme.deadlinePlannedText else theme.deadlineUrgentText
                holder.deadlinePill.setTextColor(dTextCol)
                if (theme.isPixelNature) {
                    holder.deadlinePill.setCompoundDrawablesRelativeWithIntrinsicBounds(
                        createPixelArtIconDrawable(context, AituIconKind.ALARM_CLOCK, dTextCol, sizeDp = 11, active = true),
                        null, null, null
                    )
                    holder.deadlinePill.compoundDrawablePadding = px4
                } else {
                    holder.deadlinePill.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
                }
                BubblePixelStyleHelper.setThemedFillAndStroke(
                    holder.deadlinePillDrawable,
                    if (isPlanned) theme.deadlinePlannedBg else theme.deadlineUrgentBg,
                    px1,
                    if (isPlanned) theme.deadlinePlannedStroke else theme.deadlineUrgentStroke
                )
            }
        }

        val showSource = task.source.isNotBlank()
        holder.sourcePill.visibility = if (showSource) View.VISIBLE else View.GONE
        if (showSource) {
            val sourceText = if (theme.isPixelNature) task.source else "💬 ${task.source}"
            if (holder.sourcePill.text != sourceText) {
                holder.sourcePill.text = sourceText
            }
        }
        holder.badgeRow.visibility = if (showPin || showDeadline || showSource) View.VISIBLE else View.GONE

        // Action row (Status pill or Alarm button)
        when {
            isCancelled -> {
                holder.cancelledPill.visibility = View.VISIBLE
                holder.alarmPill.visibility = View.GONE
                holder.actionRow.visibility = View.VISIBLE
            }
            !isCompleted -> {
                holder.cancelledPill.visibility = View.GONE
                holder.alarmPill.visibility = View.VISIBLE
                updateAlarmPillVisuals(holder, theme)
                holder.actionRow.visibility = View.VISIBLE
            }
            else -> {
                holder.cancelledPill.visibility = View.GONE
                holder.alarmPill.visibility = View.GONE
                holder.actionRow.visibility = View.GONE
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun renderTaskRow(task: TaskItem, isPlanned: Boolean, cardLayout: View, isPinned: Boolean? = null): View {
        val dm = context.resources.displayMetrics
        val cardWidth = (dm.widthPixels * 0.94f).toInt().coerceAtMost(dpToPx(500))

        // Root container for gesture swiping
        val container = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(8)
            }
        }

        val collapseAndRemoveRow: () -> Unit = {
            val rowHolder = container.tag as? TaskRowHolder
            rowHolder?.collapseAnimator?.cancel()
            isSwipeAnimating = true
            val initialHeight = container.height.takeIf { it > 0 } ?: dpToPx(56)
            val initialBottomMargin = (container.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
            val collapseAnim = ValueAnimator.ofFloat(1f, 0f).apply {
                duration = 140
                interpolator = DecelerateInterpolator()
                addUpdateListener { va ->
                    val fraction = va.animatedValue as Float
                    val lp = container.layoutParams as? ViewGroup.MarginLayoutParams
                    if (lp != null) {
                        lp.height = (initialHeight * fraction).toInt()
                        lp.bottomMargin = (initialBottomMargin * fraction).toInt()
                        container.layoutParams = lp
                    }
                }
                addListener(object : AnimatorListenerAdapter() {
                    private var wasCancelled = false

                    override fun onAnimationCancel(animation: Animator) {
                        wasCancelled = true
                        isSwipeAnimating = false
                        if (rowHolder?.collapseAnimator === animation) {
                            rowHolder.collapseAnimator = null
                        }
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        if (rowHolder?.collapseAnimator === animation) {
                            rowHolder.collapseAnimator = null
                        }
                        if (wasCancelled) return
                        container.visibility = View.GONE
                        currentTasksBoardLayout?.removeView(container)
                        val hasVisibleChild = currentTasksBoardLayout?.let { board ->
                            (0 until board.childCount).any { idx -> board.getChildAt(idx).visibility == View.VISIBLE }
                        } ?: false
                        if (!hasVisibleChild) {
                            currentTasksBoardLayout?.visibility = View.GONE
                        }
                        isSwipeAnimating = false
                        if (hasPendingTaskBoardUpdate) {
                            hasPendingTaskBoardUpdate = false
                            refreshTasksBoardOnly()
                        }
                    }
                })
            }
            rowHolder?.collapseAnimator = collapseAnim
            collapseAnim.start()
        }

        val playDustDissolveAndRemove: (TaskDissolveKind, String) -> Unit = { kind, seedTitle ->
            val rowHolder = container.tag as? TaskRowHolder
            rowHolder?.collapseAnimator?.cancel()
            val taskRowView = rowHolder?.taskRow
            taskRowView?.animate()?.cancel()
            isSwipeAnimating = true
            isUserInteractingWithTask = false
            rowHolder?.leftSwipeAction?.visibility = View.GONE
            rowHolder?.rightSwipeAction?.visibility = View.GONE
            val startTx = taskRowView?.translationX ?: 0f

            rowHolder?.dissolveOverlay?.let { prev ->
                (prev.parent as? ViewGroup)?.removeView(prev)
                rowHolder.dissolveOverlay = null
            }

            val theme = resolveBubbleThemeColors(context)
            container.clipChildren = false
            container.clipToPadding = false
            currentTasksBoardLayout?.clipChildren = false
            val runtimeSeed = PixelVfxParticleEngine.uniqueRuntimeSeed(seedTitle.hashCode(), System.nanoTime())
            val isPixelVfx = kind == TaskDissolveKind.PIXEL_SMOKE || kind == TaskDissolveKind.PIXEL_BURN
            val rootHost = if (isPixelVfx) getBubbleRootView() else null
            val rootRect = if (rootHost != null && container.width > 0 && container.height > 0) {
                try {
                    val r = Rect(0, 0, container.width, container.height)
                    rootHost.offsetDescendantRectToMyCoords(container, r)
                    RectF(r)
                } catch (_: IllegalArgumentException) {
                    null
                }
            } else {
                null
            }

            if (rootHost != null && rootRect != null) {
                val overlay = TaskDissolveOverlayView(context).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    configure(
                        seed = runtimeSeed,
                        kind = kind,
                        baseColor = theme.textSecondary,
                        accentColor = if (kind.isCompleteKind) theme.emerald else theme.rose,
                        originRect = rootRect
                    )
                }
                rootHost.clipChildren = false
                rootHost.clipToPadding = false
                rootHost.addView(overlay)
                overlay.bringToFront()

                val vfxAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 720L
                    interpolator = android.view.animation.LinearInterpolator()
                    addUpdateListener { va ->
                        overlay.progress = va.animatedValue as Float
                    }
                }
                val overlayEntry = overlay to vfxAnim
                activeRootVfxOverlays.add(overlayEntry)
                vfxAnim.addListener(object : AnimatorListenerAdapter() {
                    private var cleaned = false
                    private fun cleanup() {
                        if (cleaned) return
                        cleaned = true
                        (overlay.parent as? ViewGroup)?.removeView(overlay)
                        activeRootVfxOverlays.remove(overlayEntry)
                    }
                    override fun onAnimationCancel(animation: Animator) = cleanup()
                    override fun onAnimationEnd(animation: Animator) = cleanup()
                })
                vfxAnim.start()

                val rowFadeAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 340L
                    interpolator = android.view.animation.LinearInterpolator()
                    addUpdateListener { va ->
                        val p = va.animatedValue as Float
                        if (taskRowView != null) {
                            if (startTx != 0f) {
                                val snapT = (p * 4f).coerceIn(0f, 1f)
                                taskRowView.translationX = startTx * (1f - snapT)
                            }
                            taskRowView.alpha = TaskDissolveEngine.sampleCardContentAlpha(p)
                        }
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        private var wasCancelled = false
                        override fun onAnimationCancel(animation: Animator) {
                            wasCancelled = true
                            if (rowHolder?.collapseAnimator === animation) rowHolder.collapseAnimator = null
                            taskRowView?.translationX = 0f
                            taskRowView?.alpha = 1.0f
                            isSwipeAnimating = false
                        }
                        override fun onAnimationEnd(animation: Animator) {
                            if (rowHolder?.collapseAnimator === animation) rowHolder.collapseAnimator = null
                            if (wasCancelled) return
                            collapseAndRemoveRow()
                        }
                    })
                }
                rowHolder?.collapseAnimator = rowFadeAnim
                rowFadeAnim.start()
            } else {
                val overlay = TaskDissolveOverlayView(context).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    configure(
                        seed = runtimeSeed,
                        kind = kind,
                        baseColor = theme.textSecondary,
                        accentColor = if (kind.isCompleteKind) theme.emerald else theme.rose
                    )
                }
                container.addView(overlay)
                overlay.bringToFront()
                rowHolder?.dissolveOverlay = overlay

                val dissolveAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = if (isPixelVfx) 420L else 380L
                    interpolator = android.view.animation.LinearInterpolator()
                    addUpdateListener { va ->
                        val p = va.animatedValue as Float
                        if (taskRowView != null) {
                            if (startTx != 0f) {
                                val snapT = (p * 4f).coerceIn(0f, 1f)
                                taskRowView.translationX = startTx * (1f - snapT)
                            }
                            taskRowView.alpha = TaskDissolveEngine.sampleCardContentAlpha(p)
                        }
                        overlay.progress = p
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        private var wasCancelled = false

                        override fun onAnimationCancel(animation: Animator) {
                            wasCancelled = true
                            container.removeView(overlay)
                            if (rowHolder?.dissolveOverlay === overlay) rowHolder.dissolveOverlay = null
                            if (rowHolder?.collapseAnimator === animation) rowHolder.collapseAnimator = null
                            taskRowView?.translationX = 0f
                            taskRowView?.alpha = 1.0f
                            isSwipeAnimating = false
                        }

                        override fun onAnimationEnd(animation: Animator) {
                            container.removeView(overlay)
                            if (rowHolder?.dissolveOverlay === overlay) rowHolder.dissolveOverlay = null
                            if (rowHolder?.collapseAnimator === animation) rowHolder.collapseAnimator = null
                            if (wasCancelled) return
                            collapseAndRemoveRow()
                        }
                    })
                }
                rowHolder?.collapseAnimator = dissolveAnim
                dissolveAnim.start()
            }
        }

        // Swipe Background Action View
        val bgSwipeLayout = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val initialTheme = resolveBubbleThemeColors(context)
        val leftSwipeAction = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = BubblePixelStyleHelper.createThemedBackground(
                context, initialTheme, Color.parseColor("#10B981"), Color.parseColor("#10B981"), cornerDp = 10, strokeDp = 0
            )
            setPadding(dpToPx(14), 0, dpToPx(14), 0)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = View.GONE

            val tv = TextView(context).apply {
                text = "✓ Hoàn thành"
                setTextColor(Color.WHITE)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
            }
            addView(tv)
        }
        bgSwipeLayout.addView(leftSwipeAction)

        val rightSwipeAction = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            background = BubblePixelStyleHelper.createThemedBackground(
                context, initialTheme, Color.parseColor("#EF4444"), Color.parseColor("#EF4444"), cornerDp = 10, strokeDp = 0
            )
            setPadding(dpToPx(14), 0, dpToPx(14), 0)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = View.GONE

            val tv = TextView(context).apply {
                text = "Hủy việc ✕"
                setTextColor(Color.WHITE)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
            }
            addView(tv)
        }
        bgSwipeLayout.addView(rightSwipeAction)
        container.addView(bgSwipeLayout)

        // Foreground Card + Reusable View-Owned Drawables
        val rowBgDrawable = BubblePixelStyleHelper.createTaskCardBackground(
            context = context,
            theme = initialTheme,
            visualState = PixelTaskVisualState.IMMINENT,
            seed = task.title.hashCode(),
            fillColor = initialTheme.taskRowBg,
            strokeColor = initialTheme.taskRowStrokeNormal,
            cornerDp = 10,
            strokeDp = 1
        )
        val taskRow = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            background = rowBgDrawable
            setPadding(dpToPx(12), px10, dpToPx(12), px10)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            isClickable = true
            isFocusable = true
        }

        // Title row: Checkbox + Title
        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val checkCircle = TextView(context).apply {
            typeface = Typeface.DEFAULT_BOLD
            isClickable = true
            if (initialTheme.isPixelNature) {
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(0, 0, px6, 0)
            } else {
                textSize = 15f
                setPadding(0, 0, px8, 0)
            }
        }
        titleRow.addView(checkCircle)

        // Single-Pass Measure: explicit width instead of weight = 1f to eliminate double measure pass
        val titleWidth = (cardWidth - dpToPx(84)).coerceAtLeast(dpToPx(150))
        val title = TextView(context).apply {
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(titleWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        titleRow.addView(title)
        taskRow.addView(titleRow)

        // Badge row (Pre-mounted Pin, Deadline & Source pills with clean horizontal wrap)
        val badgeRow = FlowWrapLayout(context, hGapPx = px6, vGapPx = px4).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpToPx(5)
                leftMargin = if (initialTheme.isPixelNature) 0 else px20
            }
        }

        val pinPill = TextView(context).apply {
            text = if (initialTheme.isPixelNature) "Đã ghim" else "📌 Đã ghim"
            setTextColor(initialTheme.pinPillText)
            textSize = 10f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
            background = BubblePixelStyleHelper.createThemedBackground(
                context, initialTheme, initialTheme.pinPillBg, initialTheme.taskRowStrokePinned, cornerDp = 4, strokeDp = 1, subtle = true
            )
            if (initialTheme.isPixelNature) {
                setCompoundDrawablesRelativeWithIntrinsicBounds(
                    createPixelArtIconDrawable(context, AituIconKind.PIN, initialTheme.pinPillText, sizeDp = 11, active = true),
                    null, null, null
                )
                compoundDrawablePadding = px4
            }
            setPadding(px7, px2, px7, px3)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
        }
        badgeRow.addView(pinPill)

        val deadlinePillDrawable = BubblePixelStyleHelper.createThemedBackground(
            context, initialTheme, initialTheme.deadlinePlannedBg, initialTheme.deadlinePlannedStroke, cornerDp = 4, strokeDp = 1, subtle = true
        )
        val deadlinePill = TextView(context).apply {
            textSize = 10f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
            background = deadlinePillDrawable
            setPadding(px7, px2, px7, px3)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
        }
        badgeRow.addView(deadlinePill)

        val sourcePill = TextView(context).apply {
            setTextColor(initialTheme.sourcePillText)
            textSize = 10f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            background = BubblePixelStyleHelper.createThemedBackground(
                context, initialTheme, initialTheme.sourcePillBg, initialTheme.sourcePillStroke, cornerDp = 4, strokeDp = 1, subtle = true
            )
            if (initialTheme.isPixelNature) {
                setCompoundDrawablesRelativeWithIntrinsicBounds(
                    createPixelArtIconDrawable(context, AituIconKind.CHAT_BUBBLE, initialTheme.sourcePillText, sizeDp = 11, active = false),
                    null, null, null
                )
                compoundDrawablePadding = px4
            }
            setPadding(px7, px2, px7, px3)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            isClickable = true
            isFocusable = true
            visibility = View.GONE
        }
        badgeRow.addView(sourcePill)
        taskRow.addView(badgeRow)

        // Action row (Pre-mounted Cancelled & Alarm pills)
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = px4
                leftMargin = if (initialTheme.isPixelNature) 0 else px20
            }
        }

        val cancelledPill = TextView(context).apply {
            text = if (initialTheme.isPixelNature) "Đã hủy (Nhấn giữ khôi phục)" else "↺ Đã hủy (Nhấn giữ khôi phục)"
            setTextColor(initialTheme.rose)
            textSize = 10f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
            background = BubblePixelStyleHelper.createThemedBackground(
                context, initialTheme, initialTheme.cancelledPillBg, initialTheme.cancelledPillStroke, cornerDp = 4, strokeDp = 1, subtle = true
            )
            if (initialTheme.isPixelNature) {
                setCompoundDrawablesRelativeWithIntrinsicBounds(
                    createPixelArtIconDrawable(context, AituIconKind.RESTORE, initialTheme.rose, sizeDp = 11, active = true),
                    null, null, null
                )
                compoundDrawablePadding = px4
            }
            setPadding(px7, px2, px7, px3)
            isClickable = true
            setOnClickListener {
                Toast.makeText(context, "Nhấn giữ để khôi phục nhiệm vụ đã hủy", Toast.LENGTH_SHORT).show()
            }
            visibility = View.GONE
        }
        actionRow.addView(cancelledPill)

        val alarmPillDrawable = BubblePixelStyleHelper.createThemedBackground(
            context, initialTheme, initialTheme.alarmIdleBg, initialTheme.alarmIdleStroke, cornerDp = 4, strokeDp = 1, subtle = true
        )
        val alarmPill = TextView(context).apply {
            textSize = 10f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT_BOLD
            background = alarmPillDrawable
            setPadding(px7, px2, px7, px3)
            isClickable = true
            visibility = View.GONE
        }
        actionRow.addView(alarmPill)
        taskRow.addView(actionRow)
        container.addView(taskRow)

        // Attach TaskRowHolder
        val holder = TaskRowHolder(
            container = container,
            bgSwipeLayout = bgSwipeLayout,
            leftSwipeAction = leftSwipeAction,
            rightSwipeAction = rightSwipeAction,
            taskRow = taskRow,
            rowBgDrawable = rowBgDrawable,
            titleRow = titleRow,
            checkCircle = checkCircle,
            title = title,
            badgeRow = badgeRow,
            pinPill = pinPill,
            deadlinePill = deadlinePill,
            deadlinePillDrawable = deadlinePillDrawable,
            sourcePill = sourcePill,
            actionRow = actionRow,
            alarmPill = alarmPill,
            alarmPillDrawable = alarmPillDrawable,
            cancelledPill = cancelledPill,
            lastThemeIsPixelNature = initialTheme.isPixelNature
        )
        container.tag = holder

        sourcePill.setOnClickListener {
            val curTask = holder.boundTask ?: task
            val jumpResult = ChatIntentManager.jumpToChat(
                context = context,
                chatRefId = curTask.chatRefId,
                sourceText = curTask.source,
                taskTitle = curTask.title
            )
            val root = getBubbleRootView()
            if (root != null && jumpResult != ChatIntentManager.JumpResult.FAILED) {
                onCollapseRequested(root)
            }
        }

        alarmPill.setOnClickListener {
            val curTask = holder.boundTask ?: task
            val curTitle = SystemAlarmHelper.cleanTaskTitle(curTask.title)
            val curAlarmId = holder.boundAlarmId ?: return@setOnClickListener
            val generatedAlarmId = holder.boundGeneratedAlarmId ?: curAlarmId
            val targetCal = holder.boundTargetCal ?: Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
            val proposedTime = holder.boundProposedTime
            val curExisting = holder.boundAlarm

            if (holder.boundIsAlarmActive) {
                val disarmed = (curExisting ?: SmartAlarmEntity(
                    alarmId = curAlarmId,
                    taskTitle = curTitle,
                    targetTimeMillis = targetCal.timeInMillis,
                    targetDateLabel = proposedTime,
                    status = SmartAlarmStatus.PROPOSED
                )).copy(status = SmartAlarmStatus.PROPOSED, updatedAt = System.currentTimeMillis())
                holder.boundAlarm = disarmed
                holder.boundIsAlarmActive = false
                alarmDbMap = alarmDbMap + (curAlarmId to disarmed) + (generatedAlarmId to disarmed)
                alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(curTitle) to disarmed)
                updateAlarmPillVisuals(holder)
                SystemAlarmHelper.markTaskProposed(context, curTitle, curAlarmId, generatedAlarmId)
                Toast.makeText(context, "Đã tắt chuông báo: ${curTitle.take(24)}...", Toast.LENGTH_SHORT).show()
            } else {
                val now = System.currentTimeMillis()
                val isRolledOver = targetCal.timeInMillis <= now
                val effectiveCal = (targetCal.clone() as Calendar).apply {
                    while (timeInMillis <= now) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                val result = SystemAlarmHelper.scheduleSmartAlarms(
                    context = context,
                    taskTitle = curTitle,
                    targetCalendar = effectiveCal,
                    mode = AlarmCascadeMode.X1
                )
                result.onSuccess {
                    val newAlarmId = SystemAlarmHelper.generateAlarmId(curTitle, effectiveCal)
                    val savedLabel = String.format(Locale.getDefault(), "%02d:%02d (%s)", effectiveCal.get(Calendar.HOUR_OF_DAY), effectiveCal.get(Calendar.MINUTE), AlarmCascadeMode.X1.code)
                    val armed = (curExisting ?: SmartAlarmEntity(
                        alarmId = newAlarmId,
                        taskTitle = curTitle,
                        targetTimeMillis = effectiveCal.timeInMillis,
                        targetDateLabel = savedLabel,
                        status = SmartAlarmStatus.ACTIVE
                    )).copy(
                        alarmId = newAlarmId,
                        targetTimeMillis = effectiveCal.timeInMillis,
                        targetDateLabel = savedLabel,
                        cascadeMode = AlarmCascadeMode.X1.code,
                        intervalMinutes = 15,
                        status = SmartAlarmStatus.ACTIVE,
                        updatedAt = System.currentTimeMillis()
                    )
                    holder.boundAlarmId = newAlarmId
                    holder.boundAlarm = armed
                    holder.boundIsAlarmActive = true
                    alarmDbMap = alarmDbMap + (newAlarmId to armed) + (curAlarmId to armed) + (generatedAlarmId to armed)
                    alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(curTitle) to armed)
                    updateAlarmPillVisuals(holder)
                    if (isRolledOver) {
                        Toast.makeText(
                            context,
                            "🔔 Giờ cũ đã qua, đã hẹn ${String.format(Locale.getDefault(), "%02d:%02d", effectiveCal.get(Calendar.HOUR_OF_DAY), effectiveCal.get(Calendar.MINUTE))} ngày mai: ${curTitle.take(24)}...",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(context, "🔔 Đã đặt chuông báo $proposedTime: ${curTitle.take(24)}...", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "Không thể đặt báo thức: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Initial binding
        bindTaskRow(holder, task, isPlanned, cardLayout, isPinned)

        // checkCircle click listener
        checkCircle.setOnClickListener {
            val curTask = holder.boundTask ?: task
            val cleanTitle = SystemAlarmHelper.cleanTaskTitle(curTask.title)
            val parsedDt = SystemAlarmHelper.parseDateTimeFromText(curTask.deadline)
            val targetCal = parsedDt?.calendar ?: Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
            val generatedAlarmId = SystemAlarmHelper.generateAlarmId(cleanTitle, targetCal)
            val curAlarmId = holder.boundAlarmId ?: generatedAlarmId
            val curExisting = holder.boundAlarm ?: alarmDbMap[curAlarmId] ?: SystemAlarmHelper.findMatchingAlarmFast(cleanTitle, alarmNormalizedTitleMap)
            val isCancelled = curExisting?.status == SmartAlarmStatus.CANCELLED
            val isCompleted = SystemAlarmHelper.isTaskEffectivelyCompleted(curTask.status, curExisting?.status)
            val proposedTime = parsedDt?.timeLabel ?: "Hẹn giờ"

            if (isCancelled) {
                dismissedTaskTitles.remove(cleanTitle)
                SystemAlarmHelper.restoreCancelledTask(context, cleanTitle, curAlarmId)
                val restoredAlarm = (curExisting ?: SmartAlarmEntity(
                    alarmId = curAlarmId,
                    taskTitle = cleanTitle,
                    targetTimeMillis = System.currentTimeMillis(),
                    targetDateLabel = "",
                    status = SmartAlarmStatus.PROPOSED
                )).copy(status = SmartAlarmStatus.PROPOSED, targetDateLabel = "", updatedAt = System.currentTimeMillis())
                alarmDbMap = alarmDbMap + (curAlarmId to restoredAlarm) + (generatedAlarmId to restoredAlarm)
                alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(cleanTitle) to restoredAlarm)
                Toast.makeText(context, "✓ Đã khôi phục: ${cleanTitle.take(24)}...", Toast.LENGTH_SHORT).show()
                currentTasksBoardLayout?.post { refreshTasksBoardOnly() }
            } else if (isCompleted) {
                dialogRenderer?.showFloatingConfirmationDialog(
                    title = "Đưa về chưa hoàn thành?",
                    message = "Bạn có muốn đưa nhiệm vụ \"$cleanTitle\" về lại danh sách việc cần làm (chưa hoàn thành) để tiếp tục theo dõi không?",
                    confirmText = "Xác nhận",
                    confirmColor = resolveBubbleThemeColors(context).primary
                ) {
                    dismissedTaskTitles.remove(cleanTitle)
                    SystemAlarmHelper.uncompleteTask(context, cleanTitle, curAlarmId)
                    val uncompletedAlarm = (curExisting ?: SmartAlarmEntity(
                        alarmId = curAlarmId,
                        taskTitle = cleanTitle,
                        targetTimeMillis = System.currentTimeMillis(),
                        targetDateLabel = "",
                        status = SmartAlarmStatus.PROPOSED
                    )).copy(status = SmartAlarmStatus.PROPOSED, targetDateLabel = "", updatedAt = System.currentTimeMillis())
                    alarmDbMap = alarmDbMap + (curAlarmId to uncompletedAlarm) + (generatedAlarmId to uncompletedAlarm)
                    alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(cleanTitle) to uncompletedAlarm)
                    Toast.makeText(context, "Đã đưa về trạng thái chưa hoàn thành!", Toast.LENGTH_SHORT).show()
                    currentTasksBoardLayout?.post { refreshTasksBoardOnly() }
                }
            } else {
                if (isSwipeAnimating || container.visibility != View.VISIBLE) return@setOnClickListener
                dismissedTaskTitles.add(cleanTitle)
                SystemAlarmHelper.markTaskCompleted(context, cleanTitle, curAlarmId)
                val completedAlarm = (curExisting ?: SmartAlarmEntity(
                    alarmId = curAlarmId,
                    taskTitle = cleanTitle,
                    targetTimeMillis = System.currentTimeMillis(),
                    targetDateLabel = "Đã xong",
                    status = SmartAlarmStatus.COMPLETED
                )).copy(status = SmartAlarmStatus.COMPLETED, updatedAt = System.currentTimeMillis())
                alarmDbMap = alarmDbMap + (curAlarmId to completedAlarm) + (generatedAlarmId to completedAlarm)
                alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(cleanTitle) to completedAlarm)
                Toast.makeText(context, "✓ Đã hoàn thành: ${cleanTitle.take(24)}...", Toast.LENGTH_SHORT).show()
                val completeKind = if (resolveBubbleThemeColors(context).isPixelNature) {
                    TaskDissolveKind.PIXEL_SMOKE
                } else {
                    TaskDissolveKind.DUST_COMPLETE
                }
                playDustDissolveAndRemove(completeKind, cleanTitle)
            }
        }

        // Swipe handling uses playDustDissolveAndRemove trực tiếp để tan bụi thay vì trượt hẳn khỏi màn hình

        // Gesture handling with isUserInteractingWithTask protection
        var startX = 0f
        var startY = 0f
        var lastRawX = 0f
        var lastRawY = 0f
        var isSwiping = false
        var wasSwipeArmed = false
        var isPillActive = false
        var hasCancelledHold = false
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        val swipeThreshold = maxOf(dpToPx(104), (cardWidth * 0.36f).toInt())
        val taskHandler = Handler(Looper.getMainLooper())

        val cardRect = Rect()
        var dragPillView: LinearLayout? = null
        var dragPillBg: Drawable? = null
        var pillIcon: TextView? = null
        var pillTv: TextView? = null
        var wasOutside = false
        var lastStyledPillOutside: Boolean? = null
        var cachedPillW = 0
        var cachedPillH = 0

        val removePillSafely: () -> Unit = {
            if (dragPillView != null) {
                getBubbleRootView()?.removeView(dragPillView)
                dragPillView = null
                dragPillBg = null
                pillIcon = null
                pillTv = null
                lastStyledPillOutside = null
                cachedPillW = 0
                cachedPillH = 0
            }
        }

        val updatePillState: (Float, Float) -> Unit = { rawX, rawY ->
            val pill = dragPillView
            if (pill != null) {
                cardLayout.getGlobalVisibleRect(cardRect)
                val isOutside = !cardRect.contains(rawX.toInt(), rawY.toInt())

                if (isOutside != wasOutside) {
                    wasOutside = isOutside
                    if (isOutside) {
                        try {
                            pill.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        } catch (_: Exception) {}
                    }
                }

                if (lastStyledPillOutside != isOutside) {
                    lastStyledPillOutside = isOutside
                    val curTask = holder.boundTask ?: task
                    val cleanTitle = SystemAlarmHelper.cleanTaskTitle(curTask.title)
                    val dragTheme = resolveBubbleThemeColors(context)
                    if (isOutside) {
                        val targetPackage = ChatIntentManager.resolveTargetPackage(curTask.source, cleanTitle, curTask.chatRefId)
                        val appDisplayName = ChatIntentManager.getAppDisplayName(targetPackage)
                        pillIcon?.text = "🚀"
                        pillTv?.text = "Thả để mở $appDisplayName"
                        pillTv?.setTextColor(Color.WHITE)
                        BubblePixelStyleHelper.setThemedFillAndStroke(dragPillBg, dragTheme.dragPillOutsideBg, px1, dragTheme.dragPillOutsideStroke)
                    } else {
                        pillIcon?.text = "⚙️"
                        pillTv?.text = "Thả để đặt báo thức / ghi chú"
                        pillTv?.setTextColor(dragTheme.textPrimary)
                        BubblePixelStyleHelper.setThemedFillAndStroke(dragPillBg, dragTheme.dragPillInsideBg, px1, dragTheme.dragPillInsideStroke)
                    }
                    pill.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
                    cachedPillW = pill.measuredWidth
                    cachedPillH = pill.measuredHeight
                }

                val dm = context.resources.displayMetrics
                val targetX = (rawX - cachedPillW / 2).coerceIn(px8.toFloat(), (dm.widthPixels - cachedPillW - px8).toFloat())
                val targetY = (rawY - cachedPillH - px38).coerceAtLeast(px24.toFloat())
                pill.x = targetX
                pill.y = targetY
            }
        }

        val longPressRunnable = Runnable {
            if (!isSwiping && !hasCancelledHold) {
                isPillActive = true
                wasOutside = false
                lastStyledPillOutside = null

                val root = getBubbleRootView()
                if (root != null) {
                    val dragStartTheme = resolveBubbleThemeColors(context)
                    val pillBg = BubblePixelStyleHelper.createThemedBackground(
                        context, dragStartTheme, dragStartTheme.dragPillInsideBg, dragStartTheme.dragPillInsideStroke, cornerDp = 20, strokeDp = 1, subtle = false
                    )
                    val pill = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = pillBg
                        elevation = dpToPx(60).toFloat()
                        translationZ = dpToPx(60).toFloat()
                        setPadding(px14, px7, px14, px7)
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    }
                    val icon = TextView(context).apply {
                        textSize = 13f
                    }
                    val tv = TextView(context).apply {
                        textSize = 11.5f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.WHITE)
                        setPadding(px6, 0, 0, 0)
                    }
                    pill.addView(icon)
                    pill.addView(tv)
                    BubblePixelStyleHelper.applyBubbleTypography(pill, context, dragStartTheme.isPixelNature)
                    dragPillView = pill
                    dragPillBg = pillBg
                    pillIcon = icon
                    pillTv = tv

                    root.addView(pill)
                    pill.bringToFront()
                    updatePillState(lastRawX, lastRawY)

                    pill.scaleX = 0.8f
                    pill.scaleY = 0.8f
                    pill.alpha = 0f
                    pill.animate().scaleX(1.0f).scaleY(1.0f).alpha(1.0f).setDuration(150).start()
                }
            }
        }

        taskRow.setOnTouchListener { v, event ->
            val curTask = holder.boundTask ?: task
            val cleanTitle = SystemAlarmHelper.cleanTaskTitle(curTask.title)
            val parsedDt = SystemAlarmHelper.parseDateTimeFromText(curTask.deadline)
            val targetCal = parsedDt?.calendar ?: Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
            val generatedAlarmId = SystemAlarmHelper.generateAlarmId(cleanTitle, targetCal)
            val curAlarmId = holder.boundAlarmId ?: generatedAlarmId
            val curExisting = holder.boundAlarm ?: alarmDbMap[curAlarmId] ?: SystemAlarmHelper.findMatchingAlarmFast(cleanTitle, alarmNormalizedTitleMap)
            val isCancelled = curExisting?.status == SmartAlarmStatus.CANCELLED
            val isCompleted = SystemAlarmHelper.isTaskEffectivelyCompleted(curTask.status, curExisting?.status)
            val proposedTime = parsedDt?.timeLabel ?: "Hẹn giờ"

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (isSwipeAnimating || holder.collapseAnimator != null || container.visibility != View.VISIBLE) {
                        return@setOnTouchListener false
                    }
                    v.animate().cancel()
                    if (v.translationX != 0f) v.translationX = 0f
                    if (leftSwipeAction.visibility != View.GONE) leftSwipeAction.visibility = View.GONE
                    if (rightSwipeAction.visibility != View.GONE) rightSwipeAction.visibility = View.GONE
                    isUserInteractingWithTask = true
                    startX = event.rawX
                    startY = event.rawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    isSwiping = false
                    wasSwipeArmed = false
                    isPillActive = false
                    hasCancelledHold = false
                    taskHandler.removeCallbacks(longPressRunnable)
                    taskHandler.postDelayed(longPressRunnable, 550L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY

                    if (!isPillActive) {
                        if (Math.hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                            hasCancelledHold = true
                            taskHandler.removeCallbacks(longPressRunnable)
                        }

                        if (!isSwiping && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                            val allowRight = !isCompleted && !isCancelled
                            val allowLeft = !isCompleted && !isCancelled
                            if ((dx > 0 && allowRight) || (dx < 0 && allowLeft)) {
                                isSwiping = true
                                hasCancelledHold = true
                                taskHandler.removeCallbacks(longPressRunnable)
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            }
                        }

                        if (isSwiping) {
                            val clampedDx = when {
                                dx > 0 && (isCompleted || isCancelled) -> 0f
                                dx < 0 && (isCompleted || isCancelled) -> 0f
                                else -> dx
                            }
                            v.translationX = clampedDx
                            val isArmed = Math.abs(clampedDx) >= swipeThreshold
                            if (isArmed && !wasSwipeArmed) {
                                wasSwipeArmed = true
                                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            } else if (!isArmed) {
                                wasSwipeArmed = false
                            }
                            if (clampedDx > 0) {
                                leftSwipeAction.visibility = View.VISIBLE
                                leftSwipeAction.alpha = if (isArmed) 1.0f else 0.22f
                                rightSwipeAction.visibility = View.GONE
                            } else if (clampedDx < 0) {
                                leftSwipeAction.visibility = View.GONE
                                rightSwipeAction.visibility = View.VISIBLE
                                rightSwipeAction.alpha = if (isArmed) 1.0f else 0.22f
                            }
                            true
                        } else {
                            false
                        }
                    } else {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        updatePillState(event.rawX, event.rawY)
                        true
                    }
                }
                MotionEvent.ACTION_UP -> {
                    taskHandler.removeCallbacks(longPressRunnable)
                    isUserInteractingWithTask = false

                    if (isPillActive) {
                        isPillActive = false
                        cardLayout.getGlobalVisibleRect(cardRect)
                        val isOutside = !cardRect.contains(event.rawX.toInt(), event.rawY.toInt())
                        removePillSafely()

                        if (isOutside) {
                            val jumpResult = ChatIntentManager.jumpToChat(
                                context = context,
                                chatRefId = curTask.chatRefId,
                                sourceText = curTask.source,
                                taskTitle = cleanTitle
                            )
                            val root = getBubbleRootView()
                            if (root != null && jumpResult != ChatIntentManager.JumpResult.FAILED) {
                                onCollapseRequested(root)
                            }
                        } else {
                            if (isCancelled) {
                                dialogRenderer?.showFloatingConfirmationDialog(
                                    title = "Khôi phục nhiệm vụ?",
                                    message = "Bạn có muốn khôi phục lại nhiệm vụ \"$cleanTitle\" về danh sách việc cần làm không?",
                                    confirmText = "Khôi phục",
                                    confirmColor = resolveBubbleThemeColors(context).emerald
                                ) {
                                    dismissedTaskTitles.remove(cleanTitle)
                                    SystemAlarmHelper.restoreCancelledTask(context, cleanTitle, curAlarmId)
                                    val restoredAlarm = (curExisting ?: SmartAlarmEntity(
                                        alarmId = curAlarmId,
                                        taskTitle = cleanTitle,
                                        targetTimeMillis = System.currentTimeMillis(),
                                        targetDateLabel = "",
                                        status = SmartAlarmStatus.PROPOSED
                                    )).copy(status = SmartAlarmStatus.PROPOSED, targetDateLabel = "", updatedAt = System.currentTimeMillis())
                                    alarmDbMap = alarmDbMap + (curAlarmId to restoredAlarm) + (generatedAlarmId to restoredAlarm)
                                    alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(cleanTitle) to restoredAlarm)
                                    Toast.makeText(context, "Đã khôi phục nhiệm vụ thành công!", Toast.LENGTH_SHORT).show()
                                    currentTasksBoardLayout?.post { refreshTasksBoardOnly() }
                                }
                            } else if (isCompleted) {
                                dialogRenderer?.showFloatingConfirmationDialog(
                                    title = "Đưa về chưa hoàn thành?",
                                    message = "Bạn có muốn đưa nhiệm vụ \"$cleanTitle\" về lại danh sách việc cần làm (chưa hoàn thành) để tiếp tục theo dõi không?",
                                    confirmText = "Xác nhận",
                                    confirmColor = resolveBubbleThemeColors(context).primary
                                ) {
                                    dismissedTaskTitles.remove(cleanTitle)
                                    SystemAlarmHelper.uncompleteTask(context, cleanTitle, curAlarmId)
                                    val uncompletedAlarm = (curExisting ?: SmartAlarmEntity(
                                        alarmId = curAlarmId,
                                        taskTitle = cleanTitle,
                                        targetTimeMillis = System.currentTimeMillis(),
                                        targetDateLabel = "",
                                        status = SmartAlarmStatus.PROPOSED
                                    )).copy(status = SmartAlarmStatus.PROPOSED, targetDateLabel = "", updatedAt = System.currentTimeMillis())
                                    alarmDbMap = alarmDbMap + (curAlarmId to uncompletedAlarm) + (generatedAlarmId to uncompletedAlarm)
                                    alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(cleanTitle) to uncompletedAlarm)
                                    Toast.makeText(context, "Đã đưa về trạng thái chưa hoàn thành!", Toast.LENGTH_SHORT).show()
                                    currentTasksBoardLayout?.post { refreshTasksBoardOnly() }
                                }
                            } else {
                                dialogRenderer?.showFloatingTaskConfigDialog(curTask, curAlarmId, curExisting)
                            }
                        }
                        if (!isSwipeAnimating && hasPendingTaskBoardUpdate) {
                            hasPendingTaskBoardUpdate = false
                            refreshTasksBoardOnly()
                        }
                        return@setOnTouchListener true
                    }

                    if (isSwiping) {
                        isSwiping = false
                        val dx = event.rawX - startX

                        if (dx > swipeThreshold && !isCompleted && !isCancelled) {
                            isSwipeAnimating = true
                            dismissedTaskTitles.add(cleanTitle)
                            UserPreferences.getInstance(context).setTaskPinned(cleanTitle, false)
                            SystemAlarmHelper.markTaskCompleted(context, cleanTitle, curAlarmId)
                            val completedAlarm = (curExisting ?: SmartAlarmEntity(
                                alarmId = curAlarmId,
                                taskTitle = cleanTitle,
                                targetTimeMillis = System.currentTimeMillis(),
                                targetDateLabel = "Đã xong",
                                status = SmartAlarmStatus.COMPLETED
                            )).copy(status = SmartAlarmStatus.COMPLETED, updatedAt = System.currentTimeMillis())
                            alarmDbMap = alarmDbMap + (curAlarmId to completedAlarm) + (generatedAlarmId to completedAlarm)
                            alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(cleanTitle) to completedAlarm)
                            Toast.makeText(context, "✓ Đã hoàn thành: ${cleanTitle.take(24)}...", Toast.LENGTH_SHORT).show()
                            val completeKind = if (resolveBubbleThemeColors(context).isPixelNature) {
                                TaskDissolveKind.PIXEL_SMOKE
                            } else {
                                TaskDissolveKind.DUST_COMPLETE
                            }
                            playDustDissolveAndRemove(completeKind, cleanTitle)
                        } else if (dx < -swipeThreshold && !isCompleted && !isCancelled) {
                            wasSwipeArmed = false
                            val executeCancel = {
                                dismissedTaskTitles.add(cleanTitle)
                                UserPreferences.getInstance(context).setTaskPinned(cleanTitle, false)
                                SystemAlarmHelper.markTaskCancelled(context, cleanTitle, curAlarmId)
                                val cancelledAlarm = (curExisting ?: SmartAlarmEntity(
                                    alarmId = curAlarmId,
                                    taskTitle = cleanTitle,
                                    targetTimeMillis = System.currentTimeMillis(),
                                    targetDateLabel = "Đã hủy",
                                    status = SmartAlarmStatus.CANCELLED
                                )).copy(status = SmartAlarmStatus.CANCELLED, targetDateLabel = "Đã hủy", updatedAt = System.currentTimeMillis())
                                alarmDbMap = alarmDbMap + (curAlarmId to cancelledAlarm) + (generatedAlarmId to cancelledAlarm)
                                alarmNormalizedTitleMap = alarmNormalizedTitleMap + (SystemAlarmHelper.normalizeTitle(cleanTitle) to cancelledAlarm)
                                Toast.makeText(context, "✕ Đã hủy: ${cleanTitle.take(24)}...", Toast.LENGTH_SHORT).show()
                                val cancelKind = if (resolveBubbleThemeColors(context).isPixelNature) {
                                    TaskDissolveKind.PIXEL_BURN
                                } else {
                                    TaskDissolveKind.DUST_CANCEL
                                }
                                if (!isSwipeAnimating && container.isAttachedToWindow && container.visibility == View.VISIBLE && holder.boundTask?.title == curTask.title) {
                                    isSwipeAnimating = true
                                    playDustDissolveAndRemove(cancelKind, cleanTitle)
                                } else {
                                    currentTasksBoardLayout?.post { refreshTasksBoardOnly() }
                                }
                            }
                            v.animate().translationX(0f).setDuration(180).withEndAction {
                                leftSwipeAction.visibility = View.GONE
                                rightSwipeAction.visibility = View.GONE
                                isUserInteractingWithTask = false
                                if (!isSwipeAnimating && hasPendingTaskBoardUpdate) {
                                    hasPendingTaskBoardUpdate = false
                                    refreshTasksBoardOnly()
                                }
                            }.start()
                            val renderer = dialogRenderer
                            if (renderer != null) {
                                renderer.showFloatingConfirmationDialog(
                                    title = "Hủy nhiệm vụ này?",
                                    message = "Nhiệm vụ \"$cleanTitle\" sẽ được hủy và AI sẽ ghi nhớ để không đưa lại vào các ca sau.",
                                    confirmText = "Xác nhận hủy",
                                    confirmColor = resolveBubbleThemeColors(context).rose
                                ) {
                                    executeCancel()
                                }
                            } else {
                                executeCancel()
                            }
                        } else {
                            wasSwipeArmed = false
                            v.animate().translationX(0f).setDuration(180).withEndAction {
                                leftSwipeAction.visibility = View.GONE
                                rightSwipeAction.visibility = View.GONE
                                isUserInteractingWithTask = false
                                if (!isSwipeAnimating && hasPendingTaskBoardUpdate) {
                                    hasPendingTaskBoardUpdate = false
                                    refreshTasksBoardOnly()
                                }
                            }.start()
                        }
                        true
                    } else {
                        val dx = Math.abs(event.rawX - startX)
                        val dy = Math.abs(event.rawY - startY)
                        if (dx < touchSlop && dy < touchSlop) {
                            if (isCancelled) {
                                Toast.makeText(context, "Nhấn giữ để khôi phục nhiệm vụ đã hủy", Toast.LENGTH_SHORT).show()
                            } else if (isCompleted) {
                                Toast.makeText(context, "Nhấn giữ để đưa về trạng thái chưa hoàn thành", Toast.LENGTH_SHORT).show()
                            } else {
                                holder.alarmPill.performClick()
                            }
                        }
                        if (!isSwipeAnimating && hasPendingTaskBoardUpdate) {
                            hasPendingTaskBoardUpdate = false
                            refreshTasksBoardOnly()
                        }
                        true
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    taskHandler.removeCallbacks(longPressRunnable)
                    isUserInteractingWithTask = false
                    wasSwipeArmed = false
                    if (isPillActive) {
                        isPillActive = false
                        removePillSafely()
                    }
                    if (isSwiping) {
                        isSwiping = false
                        v.animate().translationX(0f).setDuration(180).withEndAction {
                            leftSwipeAction.visibility = View.GONE
                            rightSwipeAction.visibility = View.GONE
                        }.start()
                    }
                    if (!isSwipeAnimating && hasPendingTaskBoardUpdate) {
                        hasPendingTaskBoardUpdate = false
                        refreshTasksBoardOnly()
                    }
                    false
                }
                else -> false
            }
        }

        return container
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private class FlowWrapLayout(
        context: Context,
        private val hGapPx: Int,
        private val vGapPx: Int
    ) : ViewGroup(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val widthMode = MeasureSpec.getMode(widthMeasureSpec)
            val availWidth = if (widthMode == MeasureSpec.UNSPECIFIED) {
                Int.MAX_VALUE
            } else {
                (MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight).coerceAtLeast(0)
            }
            val childWSpec = MeasureSpec.makeMeasureSpec(availWidth, MeasureSpec.AT_MOST)
            val childHSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)

            var lineW = 0
            var lineH = 0
            var totalW = 0
            var totalH = 0
            var hasVisible = false

            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child.visibility == View.GONE) continue
                child.measure(childWSpec, childHSpec)
                val cw = child.measuredWidth
                val ch = child.measuredHeight
                hasVisible = true
                if (lineW > 0 && lineW + hGapPx + cw > availWidth) {
                    totalW = maxOf(totalW, lineW)
                    totalH += lineH + vGapPx
                    lineW = cw
                    lineH = ch
                } else {
                    if (lineW > 0) lineW += hGapPx
                    lineW += cw
                    lineH = maxOf(lineH, ch)
                }
            }
            if (hasVisible) {
                totalW = maxOf(totalW, lineW)
                totalH += lineH
            }
            setMeasuredDimension(
                resolveSize(totalW + paddingLeft + paddingRight, widthMeasureSpec),
                resolveSize(totalH + paddingTop + paddingBottom, heightMeasureSpec)
            )
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val availWidth = (r - l) - paddingLeft - paddingRight
            var x = paddingLeft
            var y = paddingTop
            var lineH = 0
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child.visibility == View.GONE) continue
                val cw = child.measuredWidth
                val ch = child.measuredHeight
                if (x > paddingLeft && (x - paddingLeft) + cw > availWidth) {
                    x = paddingLeft
                    y += lineH + vGapPx
                    lineH = 0
                }
                child.layout(x, y, x + cw, y + ch)
                x += cw + hGapPx
                lineH = maxOf(lineH, ch)
            }
        }
    }
}
