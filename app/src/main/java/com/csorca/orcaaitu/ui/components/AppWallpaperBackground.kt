package com.csorca.orcaaitu.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import com.csorca.orcaaitu.ui.wallpaper.WallpaperColorExtractor
import com.csorca.orcaaitu.ui.wallpaper.WallpaperMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.exp

@Composable
fun AppWallpaperBackground(
    wallpaperPath: String?,
    mode: WallpaperMode,
    useCustomWallpaper: Boolean = true,
    wallpaperAvgColor: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalAituColors.current
    var loadedBitmap by remember(wallpaperPath, useCustomWallpaper) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(wallpaperPath, useCustomWallpaper) {
        if (useCustomWallpaper && !wallpaperPath.isNullOrBlank()) {
            val file = File(wallpaperPath)
            if (file.exists()) {
                withContext(Dispatchers.IO) {
                    try {
                        val opts = BitmapFactory.Options().apply {
                            inJustDecodeBounds = true
                        }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
                        // Downsample high-res camera photos to prevent GPU upload stall on first draw
                        var sample = 1
                        while (opts.outWidth / sample > 1080 || opts.outHeight / sample > 1920) {
                            sample *= 2
                        }
                        val decodeOpts = BitmapFactory.Options().apply {
                            inSampleSize = sample
                        }
                        val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                        loadedBitmap = bmp
                    } catch (e: Throwable) {
                        android.util.Log.e("Wallpaper", "Lỗi tải ảnh nền: ${e.message}")
                        loadedBitmap = null
                    }
                }
            } else {
                loadedBitmap = null
            }
        } else {
            loadedBitmap = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        if (!useCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE) {
            PixelNatureBackdrop()
        } else if (loadedBitmap != null) {
            val imageBitmap = remember(loadedBitmap) { loadedBitmap!!.asImageBitmap() }
            val (topScrimAlpha, bottomScrimAlpha) = remember(wallpaperAvgColor, mode) {
                WallpaperColorExtractor.computeAdaptiveScrimAlphas(wallpaperAvgColor, mode)
            }

            // Render Wallpaper according to selected Mode
            when (mode) {
                WallpaperMode.CLEAR -> {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Adaptive translucent scrim (Liquid Glass clear on normal photos, legible on bright ones)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = topScrimAlpha),
                                        Color(0xFF09090B).copy(alpha = bottomScrimAlpha)
                                    )
                                )
                            )
                    )
                }

                WallpaperMode.BLURRED -> {
                    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(22.dp)
                    } else {
                        Modifier
                    }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(blurModifier)
                    )
                    // Frosted glass adaptive overlay
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = topScrimAlpha),
                                        Color(0xFF09090B).copy(alpha = bottomScrimAlpha)
                                    )
                                )
                            )
                    )
                }

                WallpaperMode.DYNAMIC -> {
                    // Isolated in separate sub-composable: only dynamic wallpaper redraws, child content() never recomposes
                    DynamicWallpaperLayer(
                        imageBitmap = imageBitmap,
                        topScrimAlpha = topScrimAlpha,
                        bottomScrimAlpha = bottomScrimAlpha
                    )
                }
            }
        }

        // Child App UI on top (Zero unnecessary recompositions during gyro motion)
        content()
    }
}

@Composable
private fun DynamicWallpaperLayer(
    imageBitmap: ImageBitmap,
    topScrimAlpha: Float,
    bottomScrimAlpha: Float
) {
    val (tiltXState, tiltYState) = rememberGyroscopeTiltStates(enabled = true)

    Image(
        bitmap = imageBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                // Deferred state read inside graphicsLayer phase -> 0 recompositions during gyro motion
                val smoothTiltX = tiltXState.floatValue
                val smoothTiltY = tiltYState.floatValue

                // Subtle baseline zoom (1.10x) - fixed scale, zero sudden zoom pop on launch
                scaleX = 1.10f
                scaleY = 1.10f

                // Generous 2D translation amplitude (18dp horizontal & vertical) comfortably inside 1.10x margin
                translationX = smoothTiltX * 18.dp.toPx()
                translationY = smoothTiltY * 18.dp.toPx()

                // Lively 3D perspective rotation on both axes
                rotationY = smoothTiltX * 4.2f
                rotationX = -smoothTiltY * 4.2f
                cameraDistance = 16f * density
            }
    )
    // Adaptive translucent gradient scrim
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = topScrimAlpha),
                        Color(0xFF09090B).copy(alpha = bottomScrimAlpha)
                    )
                )
            )
    )
}

@Composable
private fun rememberGyroscopeTiltStates(enabled: Boolean): Pair<FloatState, FloatState> {
    val context = LocalContext.current
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var isAppResumed by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                isAppResumed = true
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                isAppResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val tiltXState = remember { mutableFloatStateOf(0f) }
    val tiltYState = remember { mutableFloatStateOf(0f) }
    val targetTiltRef = remember {
        object {
            @Volatile var x: Float = 0f
            @Volatile var y: Float = 0f
        }
    }

    val shouldListen = enabled && isAppResumed

    DisposableEffect(shouldListen) {
        if (!shouldListen) return@DisposableEffect onDispose {}

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val listener = object : SensorEventListener {
            private val rotationMatrix = FloatArray(9)
            private val orientation = FloatArray(3)

            // Dynamic Continuous Auto-Centering (Quy hồi góc tham chiếu)
            private var hasInit = false
            private var refX = 0f
            private var refY = 0f

            // Sensitivity threshold (~0.22 rad or ~12.6 degrees tilt for full deflection)
            private val maxSpan = 0.22f
            // Regression rate: continuously pulls reference center towards current holding posture
            private val regressionRate = 0.012f

            private fun angleDiff(target: Float, current: Float): Float {
                var diff = target - current
                while (diff < -Math.PI.toFloat()) diff += (2 * Math.PI).toFloat()
                while (diff > Math.PI.toFloat()) diff -= (2 * Math.PI).toFloat()
                return diff
            }

            override fun onSensorChanged(event: SensorEvent?) {
                if (event == null) return
                val rawX: Float
                val rawY: Float

                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    rawX = orientation[2] // roll (radians)
                    rawY = orientation[1] // pitch (radians)
                } else {
                    val ax = event.values[0] / 9.81f
                    val ay = event.values[1] / 9.81f
                    rawX = -ax
                    rawY = ay
                }

                if (!hasInit) {
                    hasInit = true
                    refX = rawX
                    refY = rawY
                    targetTiltRef.x = 0f
                    targetTiltRef.y = 0f
                    return
                }

                val deltaX = angleDiff(rawX, refX)
                val deltaY = angleDiff(rawY, refY)

                refX += deltaX * regressionRate
                refY += deltaY * regressionRate

                targetTiltRef.x = (deltaX / maxSpan).coerceIn(-1f, 1f)
                targetTiltRef.y = (deltaY / maxSpan).coerceIn(-1f, 1f)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        if (sensorManager == null || rotationSensor == null) {
            return@DisposableEffect onDispose {}
        }

        val sensorThread = HandlerThread("AituWallpaperSensor").apply { start() }
        val sensorHandler = Handler(sensorThread.looper)
        sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_GAME, sensorHandler)

        onDispose {
            sensorManager.unregisterListener(listener)
            sensorThread.quitSafely()
        }
    }

    // Frame-synced 60/120fps Main-thread smoothing eliminates sensor-cadence stair-stepping
    LaunchedEffect(shouldListen) {
        if (!shouldListen) return@LaunchedEffect
        var lastFrameNanos = 0L
        var smoothX = tiltXState.floatValue
        var smoothY = tiltYState.floatValue
        while (isActive) {
            withFrameNanos { frameNanos ->
                val dtSec = if (lastFrameNanos == 0L) {
                    1f / 60f
                } else {
                    ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastFrameNanos = frameNanos

                val alpha = 1f - exp(-14f * dtSec)
                smoothX += (targetTiltRef.x - smoothX) * alpha
                smoothY += (targetTiltRef.y - smoothY) * alpha

                if (abs(smoothX - tiltXState.floatValue) > 0.0004f ||
                    abs(smoothY - tiltYState.floatValue) > 0.0004f
                ) {
                    tiltXState.floatValue = smoothX
                    tiltYState.floatValue = smoothY
                }
            }
        }
    }

    return Pair(tiltXState, tiltYState)
}
