package com.csorca.orcaaitu.service

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.util.Log

class ShakeDetector(
    private val onShakeListener: () -> Unit = {}
) : SensorEventListener {

    companion object {
        private const val TAG = "ShakeDetector"

        internal const val SAMPLING_DELAY = SensorManager.SENSOR_DELAY_GAME // BẮT BUỘC 50Hz (20ms): không hạ xuống SENSOR_DELAY_UI (~66.7ms) vì bị aliasing + đụng ngưỡng MIN_INTERVAL_NS=70ms (đã từng gây lỗi ở 44b9310 và e41cf7a)
        internal const val MAX_REPORT_LATENCY_US = 0
        private const val SHAKE_THRESHOLD = 12.0f
        private const val SHAKE_THRESHOLD_SQ = 144.0f
        private const val MIN_REVERSALS = 3
        private const val TIME_WINDOW_NS = 750_000_000L
        private const val MIN_INTERVAL_NS = 70_000_000L
        private const val MAX_INTERVAL_NS = 420_000_000L
        private const val COOLDOWN_NS = 1_200_000_000L
    }

    private val lifecycleLock = Any()
    private val stateLock = Any()

    @Volatile
    private var isRunning = false
    private var lastShakeTimestampNs = 0L
    private var lastPeakTimestampNs = 0L
    private var reversalCount = 0
    private var lastSign = 0
    private var refAxisX = 0f
    private var refAxisY = 0f
    private var refAxisZ = 0f

    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f
    private var isLinearSensor = false

    fun start(sensorManager: SensorManager, handler: Handler): Boolean = synchronized(lifecycleLock) {
        val linearType: Boolean
        var sensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        if (sensor != null) {
            linearType = true
        } else {
            sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            linearType = false
        }

        if (sensor == null) {
            Log.w(TAG, "Thiết bị không hỗ trợ cảm biến gia tốc!")
            return false
        }

        synchronized(stateLock) {
            if (isRunning) return true
            isLinearSensor = linearType
            resetStateLocked()
            gravityX = 0f
            gravityY = 0f
            gravityZ = 0f
            isRunning = true
        }

        val registered = sensorManager.registerListener(
            this,
            sensor,
            SAMPLING_DELAY,
            MAX_REPORT_LATENCY_US,
            handler
        )
        if (registered) {
            Log.d(TAG, "Đã khởi động ShakeDetector (Linear=$linearType, Delay=GAME/50Hz)")
        } else {
            synchronized(stateLock) {
                isRunning = false
            }
            Log.e(TAG, "Không thể đăng ký SensorEventListener với SensorManager")
        }
        return registered
    }

    fun stop(sensorManager: SensorManager) {
        synchronized(lifecycleLock) {
            synchronized(stateLock) {
                if (!isRunning) return
                isRunning = false
                resetStateLocked()
                gravityX = 0f
                gravityY = 0f
                gravityZ = 0f
            }
            try {
                sensorManager.unregisterListener(this)
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi unregister SensorEventListener: ${e.message}")
            }
            Log.d(TAG, "Đã dừng ShakeDetector và đưa vào chế độ ngủ đông")
        }
    }

    fun isStarted(): Boolean = synchronized(stateLock) { isRunning }

    fun restart(sensorManager: SensorManager, handler: Handler): Boolean = synchronized(lifecycleLock) {
        stop(sensorManager)
        return start(sensorManager, handler)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val triggered = synchronized(stateLock) {
            if (!isRunning) return
            val now = event.timestamp
            if (lastShakeTimestampNs > 0L && now - lastShakeTimestampNs < COOLDOWN_NS) return

            val linearX: Float
            val linearY: Float
            val linearZ: Float

            if (isLinearSensor) {
                linearX = event.values[0]
                linearY = event.values[1]
                linearZ = event.values[2]
            } else {
                val alpha = 0.8f
                gravityX = alpha * gravityX + (1 - alpha) * event.values[0]
                gravityY = alpha * gravityY + (1 - alpha) * event.values[1]
                gravityZ = alpha * gravityZ + (1 - alpha) * event.values[2]
                linearX = event.values[0] - gravityX
                linearY = event.values[1] - gravityY
                linearZ = event.values[2] - gravityZ
            }

            evaluateAccelerationLocked(linearX, linearY, linearZ, now)
        }
        if (triggered) {
            Log.i(TAG, "⚡ Phát hiện cử chỉ lắc tay hợp lệ! Kích hoạt callback.")
            onShakeListener.invoke()
        }
    }

    internal fun processAcceleration(linearX: Float, linearY: Float, linearZ: Float, timestampNs: Long): Boolean {
        val triggered = synchronized(stateLock) {
            evaluateAccelerationLocked(linearX, linearY, linearZ, timestampNs)
        }
        if (triggered) {
            Log.i(TAG, "⚡ Phát hiện cử chỉ lắc tay hợp lệ! Kích hoạt callback.")
            onShakeListener.invoke()
        }
        return triggered
    }

    private fun evaluateAccelerationLocked(linearX: Float, linearY: Float, linearZ: Float, timestampNs: Long): Boolean {
        if (lastShakeTimestampNs > 0L && timestampNs - lastShakeTimestampNs < COOLDOWN_NS) return false

        val magSq = linearX * linearX + linearY * linearY + linearZ * linearZ

        if (magSq > SHAKE_THRESHOLD_SQ) {
            if (lastSign == 0) {
                refAxisX = linearX
                refAxisY = linearY
                refAxisZ = linearZ
                lastSign = 1
                lastPeakTimestampNs = timestampNs
                reversalCount = 1
            } else {
                val dot = linearX * refAxisX + linearY * refAxisY + linearZ * refAxisZ
                val currentSign = if (dot >= 0f) 1 else -1

                if (currentSign != lastSign) {
                    val timeDiff = timestampNs - lastPeakTimestampNs

                    if (timeDiff in MIN_INTERVAL_NS..MAX_INTERVAL_NS) {
                        reversalCount++
                        lastSign = currentSign
                        lastPeakTimestampNs = timestampNs

                        if (reversalCount >= MIN_REVERSALS) {
                            lastShakeTimestampNs = timestampNs
                            resetStateLocked()
                            return true
                        }
                    } else if (timeDiff > MAX_INTERVAL_NS) {
                        refAxisX = linearX
                        refAxisY = linearY
                        refAxisZ = linearZ
                        lastSign = 1
                        lastPeakTimestampNs = timestampNs
                        reversalCount = 1
                    }
                }
            }
        } else {
            if (lastSign != 0 && timestampNs - lastPeakTimestampNs > TIME_WINDOW_NS) {
                resetStateLocked()
            }
        }
        return false
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    private fun resetStateLocked() {
        reversalCount = 0
        lastSign = 0
        lastPeakTimestampNs = 0L
        refAxisX = 0f
        refAxisY = 0f
        refAxisZ = 0f
    }
}
