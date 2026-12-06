package com.csorca.orcaaitu.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.voice.VoiceBriefingManager
import com.csorca.orcaaitu.service.FloatingBubbleService
import com.csorca.orcaaitu.service.NotificationMonitorService
import com.csorca.orcaaitu.service.OemSurvivalHelper
import com.csorca.orcaaitu.ui.components.AppWallpaperBackground
import com.csorca.orcaaitu.ui.components.FluidBottomDock
import com.csorca.orcaaitu.ui.components.LocalPixelVfxController
import com.csorca.orcaaitu.ui.components.OnboardingGuideDialog
import com.csorca.orcaaitu.ui.components.PixelVfxController
import com.csorca.orcaaitu.ui.components.PixelVfxOverlayHost
import com.csorca.orcaaitu.ui.locale.AppStringsProvider
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import com.csorca.orcaaitu.ui.navigation.Screen
import com.csorca.orcaaitu.ui.screens.HistoryScreen
import com.csorca.orcaaitu.ui.screens.NotesScreen
import com.csorca.orcaaitu.ui.screens.SettingsScreen
import com.csorca.orcaaitu.ui.theme.AituTheme
import com.csorca.orcaaitu.ui.wallpaper.WallpaperColorExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class PendingNavEvent(
    val target: String,
    val nonce: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {

    private val navEventState = mutableStateOf<PendingNavEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNavigationIntent(intent)

        try {
            setContent {
                MainAppNavHost(
                    navEvent = navEventState.value,
                    onNavEventConsumed = { navEventState.value = null }
                )
            }
        } catch (e: Throwable) {
            android.util.Log.e("MainActivity", "Lỗi render giao diện: ${e.message}", e)
            showEmergencyErrorUi(e)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: Intent?) {
        val target = intent?.getStringExtra("navigate_to")
        if (!target.isNullOrBlank()) {
            navEventState.value = PendingNavEvent(target)
        }
        val targetSessionId = intent?.getStringExtra("target_session_id")
        if (!targetSessionId.isNullOrBlank()) {
            UserPreferences.getInstance(this).setSelectedSessionId(targetSessionId)
        }
    }

    private fun showEmergencyErrorUi(throwable: Throwable) {
        val scrollView = android.widget.ScrollView(this)
        val textView = android.widget.TextView(this).apply {
            text = "⚠️ AItu Khởi Động Gặp Lỗi:\n\n${throwable.message}\n\n${throwable.stackTraceToString()}"
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(android.graphics.Color.parseColor("#0F172A"))
            setPadding(40, 60, 40, 60)
            textSize = 13f
        }
        scrollView.addView(textView)
        setContentView(scrollView)
    }
}

private val SnappyPageEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainAppNavHost(
    navEvent: PendingNavEvent? = null,
    onNavEventConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val preferences = remember { UserPreferences.getInstance(context) }
    val scope = rememberCoroutineScope()

    val selectedTheme by preferences.selectedThemeFlow.collectAsState()
    val useCustomWallpaper by preferences.useCustomWallpaperFlow.collectAsState()
    val wallpaperPath by preferences.wallpaperPathFlow.collectAsState()
    val wallpaperMode by preferences.wallpaperModeFlow.collectAsState()
    val wallpaperAvgColor by preferences.wallpaperAvgColorFlow.collectAsState()
    val appLanguage by preferences.appLanguageFlow.collectAsState()
    val strings = remember(appLanguage) { AppStringsProvider.get(appLanguage) }

    val navItems = remember { listOf(Screen.History, Screen.Notes, Screen.Settings) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { navItems.size })
    var activeTabScrollJob by remember { mutableStateOf<Job?>(null) }
    var targetDockTab by remember { mutableStateOf(0) }
    var pendingSettingsCategory by remember { mutableStateOf<Int?>(null) }
    var pendingSummarySelectionTrigger by remember { mutableStateOf(0) }

    val navigateToPage: (Int) -> Unit = { targetIndex ->
        val safeIdx = targetIndex.coerceIn(0, navItems.lastIndex)
        targetDockTab = safeIdx
        val alreadySettled = activeTabScrollJob?.isActive != true &&
            pagerState.currentPage == safeIdx &&
            abs(pagerState.currentPageOffsetFraction) < 0.001f
        if (!alreadySettled) {
            activeTabScrollJob?.cancel()
            activeTabScrollJob = scope.launch {
                pagerState.animateScrollToPage(
                    page = safeIdx,
                    animationSpec = tween(durationMillis = 200, easing = SnappyPageEasing)
                )
            }
        }
    }

    LaunchedEffect(wallpaperPath, wallpaperAvgColor) {
        if (!wallpaperPath.isNullOrBlank() && wallpaperAvgColor == 0) {
            val extracted = withContext(Dispatchers.IO) {
                WallpaperColorExtractor.extractAverageColorFromFile(wallpaperPath)
            }
            if (extracted != 0) {
                preferences.setWallpaperAvgColor(extracted)
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress) {
            targetDockTab = pagerState.currentPage
        }
    }

    val focusManager = LocalFocusManager.current
    LaunchedEffect(pagerState.currentPage) {
        focusManager.clearFocus()
        if (pagerState.currentPage != 0) {
            VoiceBriefingManager.getInstance(context).stop()
        }
    }

    LaunchedEffect(navEvent) {
        val event = navEvent ?: return@LaunchedEffect
        when (event.target) {
            "advanced_sessions" -> {
                navigateToPage(2)
                pendingSettingsCategory = 99
            }
            "settings" -> navigateToPage(2)
            "history", "dashboard" -> navigateToPage(0)
            "assistant", "notes" -> navigateToPage(1)
        }
        onNavEventConsumed()
    }

    var isMissingPermissions by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                try {
                    com.csorca.orcaaitu.receiver.AlarmRingtonePlayer.stop()
                    preferences.setHasUnreadSummary(false)

                    val notifGranted = OemSurvivalHelper.isNotificationAccessGranted(context)
                    val batteryIgnored = OemSurvivalHelper.isBatteryOptimizationIgnored(context)
                    val overlayGranted = FloatingBubbleService.isOverlayPermissionGranted(context)
                    val exactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        (context.getSystemService(android.content.Context.ALARM_SERVICE) as? android.app.AlarmManager)
                            ?.canScheduleExactAlarms() ?: true
                    } else {
                        true
                    }
                    isMissingPermissions = !notifGranted || !batteryIgnored || !overlayGranted || !exactAlarmGranted
                    if (notifGranted && !NotificationMonitorService.isListenerBound) {
                        NotificationMonitorService.requestRebindSafely(context)
                    }
                    if (overlayGranted && preferences.isFloatingBubbleEnabled() && !FloatingBubbleService.isOverlayAttached) {
                        FloatingBubbleService.restoreIfEnabled(context)
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("MainActivity", "Lỗi kiểm tra quyền: ${e.message}")
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var showFirstTimeIntro by remember { mutableStateOf(!preferences.isIntroDismissedPermanently()) }
    val openApiKeySettings: () -> Unit = {
        navigateToPage(2)
        pendingSettingsCategory = 2
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val pixelVfxController = remember { PixelVfxController() }

    AituTheme(
        preset = selectedTheme,
        useCustomWallpaper = useCustomWallpaper
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            CompositionLocalProvider(
                LocalAppStrings provides strings,
                LocalPixelVfxController provides pixelVfxController
            ) {
                AppWallpaperBackground(
                    wallpaperPath = wallpaperPath,
                    mode = wallpaperMode,
                    useCustomWallpaper = useCustomWallpaper,
                    wallpaperAvgColor = wallpaperAvgColor
                ) {
                    val isDraggingPager = pagerState.isScrollInProgress && activeTabScrollJob?.isActive != true
                    val fractionalPagerPos = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)

                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            FluidBottomDock(
                                selectedTabIndex = targetDockTab,
                                pagerPosition = fractionalPagerPos,
                                isUserDraggingPager = isDraggingPager,
                                showSettingsBadge = isMissingPermissions,
                                onTabSelected = navigateToPage
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                beyondBoundsPageCount = 2,
                                modifier = Modifier.fillMaxSize()
                            ) { page ->
                                when (page) {
                                    0 -> HistoryScreen(
                                        onOpenApiKeySettings = openApiKeySettings,
                                        summarySelectionTrigger = pendingSummarySelectionTrigger,
                                        onSummarySelectionTriggerConsumed = { pendingSummarySelectionTrigger = 0 }
                                    )
                                    1 -> NotesScreen()
                                    else -> SettingsScreen(
                                        initialExpandedCategory = pendingSettingsCategory,
                                        onInitialCategoryConsumed = { pendingSettingsCategory = null },
                                        onOpenSummaryDeleteMode = {
                                            navigateToPage(0)
                                            pendingSummarySelectionTrigger++
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (showFirstTimeIntro) {
                        OnboardingGuideDialog(
                            initialDontShowAgain = preferences.isIntroDismissedPermanently(),
                            onOpenApiKeySettings = openApiKeySettings,
                            onDismiss = { dontShowAgain ->
                                if (dontShowAgain) {
                                    preferences.setIntroDismissedPermanently(true)
                                }
                                showFirstTimeIntro = false
                            }
                        )
                    }

                    // Full-screen unclipped, touch-transparent VFX overlay for Pixel Nature smoke & burn
                    PixelVfxOverlayHost(controller = pixelVfxController)
                }
            }
        }
    }
}
