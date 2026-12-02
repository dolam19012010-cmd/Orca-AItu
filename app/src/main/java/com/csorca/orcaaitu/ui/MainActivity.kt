package com.csorca.orcaaitu.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.csorca.orcaaitu.ui.locale.AppStringsProvider
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.voice.VoiceBriefingManager
import com.csorca.orcaaitu.service.FloatingBubbleService
import com.csorca.orcaaitu.service.NotificationMonitorService
import com.csorca.orcaaitu.service.OemSurvivalHelper
import com.csorca.orcaaitu.ui.components.AppWallpaperBackground
import com.csorca.orcaaitu.ui.components.OnboardingGuideDialog
import com.csorca.orcaaitu.ui.navigation.Screen
import com.csorca.orcaaitu.ui.screens.HistoryScreen
import com.csorca.orcaaitu.ui.screens.NotesScreen
import com.csorca.orcaaitu.ui.screens.SettingsScreen
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.GlassBorderSubtle
import com.csorca.orcaaitu.ui.theme.GlassSurfaceDark
import com.csorca.orcaaitu.ui.theme.AituTheme
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark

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
                AituTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MainAppNavHost(
                            navEvent = navEventState.value,
                            onNavEventConsumed = { navEventState.value = null }
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            android.util.Log.e("MainActivity", "Lỗi render giao diện: ${e.message}", e)
            showEmergencyErrorUi(e)
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: android.content.Intent?) {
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

@Composable
fun MainAppNavHost(
    navEvent: PendingNavEvent? = null,
    onNavEventConsumed: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val preferences = remember { UserPreferences.getInstance(context) }

    // Screen.History is the default landing / home screen
    var currentScreenRoute by rememberSaveable { mutableStateOf(Screen.History.route) }
    val currentScreen = remember(currentScreenRoute) {
        when (currentScreenRoute) {
            Screen.Notes.route -> Screen.Notes
            Screen.Settings.route -> Screen.Settings
            else -> Screen.History
        }
    }
    var pendingSettingsCategory by remember { mutableStateOf<Int?>(null) }
    var pendingOpenNotesAssistant by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(navEvent) {
        val event = navEvent ?: return@LaunchedEffect
        when (event.target) {
            "advanced_sessions" -> {
                currentScreenRoute = Screen.Settings.route
                pendingSettingsCategory = 99
            }
            "settings" -> currentScreenRoute = Screen.Settings.route
            "history", "dashboard" -> currentScreenRoute = Screen.History.route
            "assistant" -> {
                currentScreenRoute = Screen.Notes.route
                pendingOpenNotesAssistant = true
            }
            "notes" -> currentScreenRoute = Screen.Notes.route
        }
        onNavEventConsumed()
    }

    // System Permissions missing check for the Settings badge indicator
    var isMissingPermissions by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                try {
                    // Tắt chuông báo thức nếu người dùng mở ứng dụng xem
                    com.csorca.orcaaitu.receiver.AlarmRingtonePlayer.stop()

                    // Tự động xóa chấm đỏ thông báo khi người dùng mở ứng dụng xem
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

    // Onboarding Guide Dialog on first launch
    var showFirstTimeIntro by remember { mutableStateOf(!preferences.isIntroDismissedPermanently()) }
    val openApiKeySettings: () -> Unit = {
        currentScreenRoute = Screen.Settings.route
        pendingSettingsCategory = 2
    }

    // Request POST_NOTIFICATIONS permission safely in Compose after first frame
    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val wallpaperPath by preferences.wallpaperPathFlow.collectAsState()
    val wallpaperMode by preferences.wallpaperModeFlow.collectAsState()
    val appLanguage by preferences.appLanguageFlow.collectAsState()
    val strings = remember(appLanguage) { AppStringsProvider.get(appLanguage) }

    // Primary Tab Order: Lịch sử AI first, then Ghi chú, then Cấu hình (3 tabs)
    val navItems = remember { listOf(Screen.History, Screen.Notes, Screen.Settings) }

    CompositionLocalProvider(LocalAppStrings provides strings) {
        AppWallpaperBackground(
            wallpaperPath = wallpaperPath,
            mode = wallpaperMode
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(
                        containerColor = if (wallpaperPath != null) GlassSurfaceDark else SurfaceDark,
                        contentColor = TextPrimaryDark,
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = if (wallpaperPath != null) GlassBorderSubtle else Color.Transparent
                        )
                    ) {
                        navItems.forEach { screen ->
                            val selected = currentScreen == screen
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentScreenRoute = screen.route },
                                icon = {
                                    if (screen == Screen.Settings && isMissingPermissions) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    containerColor = AccentRose,
                                                    modifier = Modifier.size(7.dp)
                                                )
                                            }
                                        ) {
                                            Icon(
                                                imageVector = screen.icon,
                                                contentDescription = screen.getTitle(strings),
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = screen.icon,
                                            contentDescription = screen.getTitle(strings),
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AccentCyan,
                                    unselectedIconColor = TextSecondaryDark,
                                    indicatorColor = AccentCyan.copy(alpha = 0.2f)
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    color = Color.Transparent
                ) {
                    val focusManager = LocalFocusManager.current
                    var visitedRoutes by rememberSaveable { mutableStateOf(setOf(Screen.History.route)) }

                    LaunchedEffect(currentScreen) {
                        visitedRoutes = visitedRoutes + currentScreen.route
                        focusManager.clearFocus()
                        if (currentScreen != Screen.History) {
                            VoiceBriefingManager.getInstance(context).stop()
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        navItems.forEach { tabScreen ->
                            key(tabScreen.route) {
                                if (tabScreen.route in visitedRoutes || tabScreen == currentScreen) {
                                    val isActive = tabScreen == currentScreen
                                    val tabAlpha by animateFloatAsState(
                                        targetValue = if (isActive) 1f else 0f,
                                        animationSpec = tween(durationMillis = 150),
                                        label = "TabAlpha_${tabScreen.route}"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(if (isActive) 1f else 0f)
                                            .graphicsLayer { alpha = tabAlpha }
                                            .focusProperties { canFocus = isActive }
                                            .pointerInput(isActive) {
                                                if (!isActive) {
                                                    awaitPointerEventScope {
                                                        while (true) {
                                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                                            event.changes.forEach { it.consume() }
                                                        }
                                                    }
                                                }
                                            }
                                    ) {
                                        when (tabScreen) {
                                            is Screen.History -> HistoryScreen(
                                                onOpenApiKeySettings = openApiKeySettings
                                            )
                                            is Screen.Notes -> NotesScreen(
                                                initialOpenAssistant = pendingOpenNotesAssistant,
                                                onInitialAssistantConsumed = { pendingOpenNotesAssistant = false },
                                                onOpenApiKeySettings = openApiKeySettings
                                            )
                                            is Screen.Settings -> SettingsScreen(
                                                initialExpandedCategory = pendingSettingsCategory,
                                                onInitialCategoryConsumed = { pendingSettingsCategory = null }
                                            )
                                            is Screen.Dashboard -> HistoryScreen(
                                                onOpenApiKeySettings = openApiKeySettings
                                            )
                                        }
                                    }
                                }
                            }
                        }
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
    }
}
