package com.csorca.orcaaitu.service

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast

/**
 * Translucent foreground trampoline used by notification actions to open or wake
 * [FloatingBubbleService] cleanly on Android 8+ without bringing MainActivity in front
 * of the user's active messaging app or throwing background start exceptions.
 *
 * Also serves as a zero-flash, non-touchable trampoline on Android 14/15 so
 * [FloatingBubbleService] can promote `FOREGROUND_SERVICE_TYPE_MICROPHONE` while the
 * process is momentarily in `PROCESS_STATE_TOP`.
 */
class BubbleWakeActivity : Activity() {

    private var handledMicIntent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.action == ACTION_PROMOTE_MIC_FOR_ORCA) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            }
            window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            window?.setDimAmount(0f)
            window?.setBackgroundDrawableResource(android.R.color.transparent)
            return
        }

        handleShowBubbleIntent(intent)
        finish()
        disableCloseTransition()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handledMicIntent = false
        if (intent?.action == ACTION_PROMOTE_MIC_FOR_ORCA) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            window?.setDimAmount(0f)
            window?.setBackgroundDrawableResource(android.R.color.transparent)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            handleShowBubbleIntent(intent)
            finish()
            disableCloseTransition()
        }
    }

    private fun handleShowBubbleIntent(targetIntent: Intent?) {
        val summary = targetIntent?.getStringExtra(FloatingBubbleService.EXTRA_SUMMARY_CONTENT).orEmpty()
        val model = targetIntent?.getStringExtra(FloatingBubbleService.EXTRA_MODEL_INFO).orEmpty()
        val sessionId = targetIntent?.getStringExtra(FloatingBubbleService.EXTRA_SESSION_ID).orEmpty()

        val shown = FloatingBubbleService.show(
            context = applicationContext,
            summaryContent = summary,
            modelInfo = model,
            sessionId = sessionId,
            wakeToState1 = true
        )
        if (!shown) {
            Toast.makeText(
                this,
                "Không thể mở bong bóng nổi. Hãy kiểm tra quyền Hiển thị trên ứng dụng khác.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (intent?.action == ACTION_PROMOTE_MIC_FOR_ORCA && !handledMicIntent) {
            handledMicIntent = true
            val gen = intent.getLongExtra(EXTRA_SKYDIVE_SESSION_GEN, -1L)
            val forCommand = intent.getBooleanExtra(EXTRA_FOR_COMMAND_MODE, false)
            FloatingBubbleService.onMicTrampolineResumed(gen, forCommand)
            finish()
            disableCloseTransition()
        }
    }

    private fun disableCloseTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val ACTION_PROMOTE_MIC_FOR_ORCA = "com.csorca.orcaaitu.action.PROMOTE_MIC_FOR_ORCA"
        const val EXTRA_SKYDIVE_SESSION_GEN = "extra_skydive_session_gen"
        const val EXTRA_FOR_COMMAND_MODE = "extra_for_command_mode"
    }
}
