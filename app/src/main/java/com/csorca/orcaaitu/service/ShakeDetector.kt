package com.csorca.orcaaitu.service

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.util.Log

/**
 * ShakeDetector: Bộ nhận diện cử chỉ lắc cổ tay chuẩn công nghiệp.
 *
 * Thuật toán dựa trên nguyên lý dao động lưỡng cực (Bipolar Oscillation) tương tự Moto Gestures / iOS Shake to Undo:
 * 1. Bóc tách vector gia tốc tuyến tính (loại bỏ vector trọng lực g = 9.80665 m/s²).
 * 2. Đếm số lần đảo chiều cực tính gia tốc (Direction Reversals) bằng tích vô hướng 3D (3D Dot Product):
 *    Chỉ kích hoạt khi cổ tay lắc qua - lắc lại liên tiếp ít nhất 3 nhịp (reversalCount >= 3)
 *    trong khung thời gian 750ms, bất kể góc nghiêng hay xoay cổ tay 45 độ.
 * 3. Chống kích hoạt nhầm (False Positives):
 *    - Đi bộ / chạy bộ / xoay điện thoại: Chỉ có 1 nhịp gia tốc đơn hướng, không đủ số lần đảo chiều -> Bỏ qua.
 *    - Đi xe máy / đường dằn xóc: Tần số rung quá cao (thời gian giữa 2 đỉnh < 70ms) -> Bị lọc bởi MIN_INTERVAL_NS.
 *    - Đặt máy xuống bàn / rơi nệm: Gia tốc một chiều tắt dần -> Bỏ qua.
 * 4. Zero-allocation trong runtime loop để tránh tạo rác và giật khung hình (GC pauses).
 */
class ShakeDetector(
    private val onShakeListener: () -> Unit = {}
) : SensorEventListener {

    companion object {
        private const val TAG = "ShakeDetector"

        // Tham số vàng (Golden Parameters) được chuẩn hóa cho cử chỉ lắc cổ tay tự nhiên
        internal const val SAMPLING_DELAY = SensorManager.SENSOR_DELAY_GAME // BẮT BUỘC 50Hz (20ms): không hạ xuống SENSOR_DELAY_UI (~66.7ms) vì bị aliasing + đụng ngưỡng MIN_INTERVAL_NS=70ms (đã từng gây lỗi ở 44b9310 và e41cf7a)
        internal const val MAX_REPORT_LATENCY_US = 0
        private const val SHAKE_THRESHOLD = 12.0f        // m/s² gia tốc tuyến tính (khoảng 1.25g)
        private const val SHAKE_THRESHOLD_SQ = 144.0f    // (12.0f)^2 để tránh sqrt trong runtime loop
        private const val MIN_REVERSALS = 3              // Tối thiểu 3 lần đổi cực tính (+ -> - -> +)
        private const val TIME_WINDOW_NS = 750_000_000L  // Cửa sổ quan sát 750ms
        private const val MIN_INTERVAL_NS = 70_000_000L  // Lọc nhiễu cơ học tần số cao (> 14Hz)
        private const val MAX_INTERVAL_NS = 420_000_000L // Giới hạn thời gian tối đa giữa 2 nhịp lắc (420ms)
        private const val COOLDOWN_NS = 1_200_000_000L   // 1.2s hồi chiêu chống kích hoạt lặp
    }

    private val lifecycleLock = Any()
    private val stateLock = Any()

    @Volatile
    private var isRunning = false
    private var lastShakeTimestampNs = 0L
    private var lastPeakTimestampNs = 0L
    private var reversalCount = 0
    private var lastSign = 0 // -1: cực âm, 1: cực dương, 0: trạng thái tĩnh
    private var refAxisX = 0f
    private var refAxisY = 0f
    private var refAxisZ = 0f

    // Low-Pass Filter lưu trữ trọng lực cho trường hợp Fallback
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f
    private var isLinearSensor = false

    fun start(sensorManager: SensorManager, handler: Handler): Boolean = synchronized(lifecycleLock) {
        val linearType: Boolean
        // Ưu tiên cảm biến TYPE_LINEAR_ACCELERATION (HAL loại bỏ g bằng phần cứng)
        var sensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        if (sensor != null) {
            linearType = true
        } else {
            // Fallback sang Accelerometer thông thường kết hợp High-Pass Filter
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
            // Publish trạng thái sạch trước khi đăng ký listener để AituShakeSensorThread luôn thấy đầy đủ happens-before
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
                // Tách trọng lực g = 9.81 bằng bộ lọc High-Pass với alpha = 0.8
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
        if (lastShakeTimestampNs > 0L && timestampNs - lastShakeTimestampNs < COOLDOWN_NS) return false // Đang trong thời gian hồi chiêu 1.2s

        // Tính bình phương độ lớn vector gia tốc tuyến tính 3 chiều (triệt tiêu sqrt mỗi chu kỳ 20ms)
        val magSq = linearX * linearX + linearY * linearY + linearZ * linearZ

        if (magSq > SHAKE_THRESHOLD_SQ) {
            if (lastSign == 0) {
                // Nhịp đỉnh đầu tiên: lưu vector gia tốc chuẩn 3 chiều làm trục đối chiếu
                refAxisX = linearX
                refAxisY = linearY
                refAxisZ = linearZ
                lastSign = 1
                lastPeakTimestampNs = timestampNs
                reversalCount = 1
            } else {
                // Dùng tích vô hướng 3D (dot product) để bắt đảo chiều chính xác bất kể góc nghiêng cổ tay
                val dot = linearX * refAxisX + linearY * refAxisY + linearZ * refAxisZ
                val currentSign = if (dot >= 0f) 1 else -1

                if (currentSign != lastSign) {
                    val timeDiff = timestampNs - lastPeakTimestampNs

                    // Kiểm tra khoảng cách thời gian giữa 2 nhịp đảo chiều (70ms <= dt <= 420ms)
                    if (timeDiff in MIN_INTERVAL_NS..MAX_INTERVAL_NS) {
                        reversalCount++
                        lastSign = currentSign
                        lastPeakTimestampNs = timestampNs

                        // Kích hoạt khi thỏa mãn đủ số lần đảo chiều trong cửa sổ quan sát
                        if (reversalCount >= MIN_REVERSALS) {
                            lastShakeTimestampNs = timestampNs
                            resetStateLocked()
                            return true
                        }
                    } else if (timeDiff > MAX_INTERVAL_NS) {
                        // Khoảng cách nhịp quá dài (nhịp đi bộ chậm) -> Reset bắt đầu nhịp mới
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
            // Quá thời gian TIME_WINDOW_NS mà không có dao động mới -> Reset trạng thái tĩnh
            if (lastSign != 0 && timestampNs - lastPeakTimestampNs > TIME_WINDOW_NS) {
                resetStateLocked()
            }
        }
        return false
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Không cần xử lý khi độ chính xác cảm biến thay đổi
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
