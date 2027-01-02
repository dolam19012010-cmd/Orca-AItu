package com.csorca.orcaaitu.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.ui.components.SoundWaveVisualizerView

class SkydiveOverlayController(
    private val context: Context,
    private val windowManager: WindowManager
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: FrameLayout? = null
    private var soundWaveView: SoundWaveVisualizerView? = null
    private var autoDismissRunnable: Runnable? = null
    @Volatile
    private var isTemporarilyHidden: Boolean = false

    private fun statusBarHeightPx(): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else dpToPx(28)
    }

    private fun dpToPx(dp: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp.toFloat(),
        context.resources.displayMetrics
    ).toInt()

    private fun ensureWindow(): FrameLayout {
        rootView?.let { existing ->
            if (existing.isAttachedToWindow) return existing
            try { windowManager.removeView(existing) } catch (_: Exception) {}
            rootView = null
        }

        val container = FrameLayout(context).apply {
            contentDescription = AituScreenAccessibilityService.SKYDIVE_OVERLAY_TAG
            clipChildren = false
            clipToPadding = false
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = statusBarHeightPx() + dpToPx(10)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        try {
            windowManager.addView(container, params)
            rootView = container
        } catch (e: Exception) {
            Log.w(TAG, "Không thể hiển thị Skydive pill: ${e.message}")
        }
        return container
    }

    private fun cancelAutoDismiss() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
    }

    private fun buildPillBackground(strokeColor: Int, bgColor: Int = Color.parseColor("#EE0F172A")): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(24).toFloat()
            setColor(bgColor)
            setStroke(dpToPx(1), strokeColor)
        }
    }

    private fun buildActionButton(label: String, bgHex: String, textColor: Int = Color.WHITE, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
            setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(14).toFloat()
                setColor(Color.parseColor(bgHex))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun maxPillWidthPx(): Int {
        return (context.resources.displayMetrics.widthPixels - dpToPx(28)).coerceAtLeast(dpToPx(220))
    }

    private fun replaceContent(pill: View) {
        val root = ensureWindow()
        // Clear listener BEFORE cancel() so a pending dismissWithFade() never detaches the new pill
        root.animate().setListener(null).cancel()
        soundWaveView?.stopVisualizer()
        soundWaveView = null
        root.removeAllViews()
        root.addView(
            pill,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        root.alpha = 1f
        // Preserve temporary hidden state if showActing() fires while a screenshot is in flight
        root.visibility = if (isTemporarilyHidden) View.INVISIBLE else View.VISIBLE
        if (root.isAttachedToWindow) {
            try {
                val lp = root.layoutParams as WindowManager.LayoutParams
                lp.width = WindowManager.LayoutParams.WRAP_CONTENT
                lp.y = statusBarHeightPx() + dpToPx(10)
                windowManager.updateViewLayout(root, lp)
            } catch (_: Exception) {}
        }
    }

    fun onConfigurationChanged() {
        val root = rootView ?: return
        if (!root.isAttachedToWindow) return
        val maxW = maxPillWidthPx()
        val firstChild = root.getChildAt(0)
        if (firstChild is FrameLayout && firstChild.childCount > 0) {
            val inner = firstChild.getChildAt(0)
            val ilp = inner.layoutParams
            if (ilp != null && ilp.width > 0 && ilp.width != maxW) {
                ilp.width = maxW
                inner.layoutParams = ilp
            }
        }
        try {
            val lp = root.layoutParams as WindowManager.LayoutParams
            lp.y = statusBarHeightPx() + dpToPx(10)
            windowManager.updateViewLayout(root, lp)
        } catch (_: Exception) {}
    }

    private fun buildLogoView(): ImageView = ImageView(context).apply {
        setImageResource(R.drawable.ic_aitu_logo)
        scaleType = ImageView.ScaleType.FIT_CENTER
        val s = dpToPx(20)
        layoutParams = LinearLayout.LayoutParams(s, s).apply {
            marginEnd = dpToPx(8)
        }
    }

    fun showWakeListening(wakeWord: String, onCancel: () -> Unit) {
        cancelAutoDismiss()
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(12), dpToPx(8), dpToPx(10), dpToPx(8))
            background = buildPillBackground(Color.parseColor("#6638BDF8"))
        }

        row.addView(buildLogoView())

        val wave = SoundWaveVisualizerView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(64), dpToPx(22)).apply {
                marginEnd = dpToPx(8)
            }
            startVisualizer()
        }
        row.addView(wave)

        val title = TextView(context).apply {
            text = "Nghe \"$wakeWord\"..."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E2E8F0"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpToPx(8)
            }
        }
        row.addView(title)

        row.addView(buildActionButton("✕", "#334155") { onCancel() })

        replaceContent(row)
        soundWaveView = wave
    }

    fun showSkydiveListening(partialText: String, onStop: () -> Unit) {
        cancelAutoDismiss()
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(12), dpToPx(9), dpToPx(10), dpToPx(9))
            background = buildPillBackground(Color.parseColor("#FF38BDF8"))
        }

        outer.addView(buildLogoView())

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginEnd = dpToPx(8)
            }
        }
        val waveRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val wave = SoundWaveVisualizerView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(58), dpToPx(20)).apply {
                marginEnd = dpToPx(6)
            }
            startVisualizer()
        }
        waveRow.addView(wave)
        waveRow.addView(TextView(context).apply {
            text = "Orca đang nghe · Nói 'Tắt đi' / chạm bóng để tắt"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        textCol.addView(waveRow)

        if (partialText.isNotBlank()) {
            textCol.addView(TextView(context).apply {
                text = partialText
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.WHITE)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.START
                setPadding(0, dpToPx(2), 0, 0)
            })
        }

        outer.addView(textCol)
        outer.addView(buildActionButton("Dừng", "#DC2626") { onStop() })

        val wrapper = FrameLayout(context).apply {
            addView(
                outer,
                FrameLayout.LayoutParams(maxPillWidthPx(), FrameLayout.LayoutParams.WRAP_CONTENT)
            )
        }
        replaceContent(wrapper)
        soundWaveView = wave
    }

    fun showActing(stepText: String, onStop: () -> Unit) {
        cancelAutoDismiss()
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(12), dpToPx(9), dpToPx(10), dpToPx(9))
            background = buildPillBackground(Color.parseColor("#CC818CF8"))
        }

        outer.addView(buildLogoView())

        val label = TextView(context).apply {
            text = stepText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(10)
            }
        }
        outer.addView(label)
        outer.addView(buildActionButton("Dừng", "#DC2626") { onStop() })

        val wrapper = FrameLayout(context).apply {
            addView(
                outer,
                FrameLayout.LayoutParams(maxPillWidthPx(), FrameLayout.LayoutParams.WRAP_CONTENT)
            )
        }
        replaceContent(wrapper)
    }

    fun showSafetyConfirmation(reason: String, onAllow: () -> Unit, onDeny: () -> Unit) {
        cancelAutoDismiss()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12))
            background = buildPillBackground(Color.parseColor("#FFF59E0B"), Color.parseColor("#F51E1B18"))
        }

        card.addView(TextView(context).apply {
            text = "Xác nhận bảo mật"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#FBBF24"))
        })

        card.addView(TextView(context).apply {
            text = reason
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.WHITE)
            setPadding(0, dpToPx(4), 0, dpToPx(10))
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val denyBtn = buildActionButton("Hủy", "#334155") { onDeny() }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpToPx(8)
            }
        }
        val allowBtn = buildActionButton("Cho phép", "#D97706") { onAllow() }
        btnRow.addView(denyBtn)
        btnRow.addView(allowBtn)
        card.addView(btnRow)

        val wrapper = FrameLayout(context).apply {
            addView(
                card,
                FrameLayout.LayoutParams(maxPillWidthPx(), FrameLayout.LayoutParams.WRAP_CONTENT)
            )
        }
        replaceContent(wrapper)
    }

    fun showResult(
        message: String,
        isError: Boolean,
        primaryActionLabel: String? = null,
        onPrimaryAction: (() -> Unit)? = null,
        onDismiss: () -> Unit,
        autoDismissMs: Long = 7000L
    ) {
        cancelAutoDismiss()
        val stroke = if (isError) Color.parseColor("#CCF87171") else Color.parseColor("#CC34D399")
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(14), dpToPx(10), dpToPx(12), dpToPx(10))
            background = buildPillBackground(stroke)
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(buildLogoView())
        topRow.addView(TextView(context).apply {
            text = message
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.WHITE)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpToPx(8)
            }
        })
        topRow.addView(buildActionButton("✕", "#334155") {
            dismissImmediate()
            onDismiss()
        })
        card.addView(topRow)

        if (primaryActionLabel != null && onPrimaryAction != null) {
            val actionRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dpToPx(8), 0, 0)
            }
            actionRow.addView(buildActionButton(primaryActionLabel, if (isError) "#0284C7" else "#059669") {
                onPrimaryAction()
            })
            card.addView(actionRow)
        }

        val wrapper = FrameLayout(context).apply {
            addView(
                card,
                FrameLayout.LayoutParams(maxPillWidthPx(), FrameLayout.LayoutParams.WRAP_CONTENT)
            )
        }
        replaceContent(wrapper)

        if (autoDismissMs > 0L) {
            val r = Runnable {
                dismissWithFade()
                onDismiss()
            }
            autoDismissRunnable = r
            mainHandler.postDelayed(r, autoDismissMs)
        }
    }

    fun updateRmsDb(rmsdB: Float) {
        soundWaveView?.setRmsDb(rmsdB)
    }

    fun dismissWithFade() {
        cancelAutoDismiss()
        val view = rootView ?: return
        soundWaveView?.stopVisualizer()
        soundWaveView = null
        view.animate().setListener(null).cancel()
        view.animate()
            .alpha(0f)
            .setDuration(180L)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (rootView === view) {
                        dismissImmediate()
                    }
                }
            })
            .start()
    }

    fun setTemporarilyHidden(hidden: Boolean) {
        isTemporarilyHidden = hidden
        rootView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    fun dismissImmediate() {
        cancelAutoDismiss()
        isTemporarilyHidden = false
        soundWaveView?.stopVisualizer()
        soundWaveView = null
        val view = rootView
        rootView = null
        if (view != null) {
            view.animate().setListener(null).cancel()
            try {
                if (view.isAttachedToWindow) {
                    windowManager.removeView(view)
                }
            } catch (_: Exception) {}
        }
    }

    companion object {
        private const val TAG = "SkydiveOverlay"
    }
}
