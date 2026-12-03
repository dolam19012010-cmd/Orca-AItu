# Project: OrcaAuto Unified Active Session Engine & Zero Task Loss

## Architecture
OrcaAuto is an Android automation and smart assistant app. The assistant stack consists of:
- **Presentation Layer**: `FloatingBubbleService.kt` (floating overlay, bubble card, task rows, streaming text display).
- **Domain Pipeline**: `AssistantPipeline.kt` (multi-stage assistant pipeline, session context retrieval, intent routing, tool actions).
- **Retrieval Engine**: `LocalRetriever.kt` (Round 1 & Round 2 prompt construction, Room DB context aggregation: active alarms, previous shift summaries, notes catalog, 24h messages).
- **Remote AI Client**: `StreamingAiClient.kt` (Gemini, OpenAI, OpenRouter SSE streaming client).
- **Data Layer**: Room DB (`AppDatabase`) with `SmartAlarmDao`, `SummaryDao`, `SharedNoteDao`, `NotificationDao`.

## Feature Inventory
| # | Feature | Description | Milestone | Source |
|---|---------|-------------|-----------|--------|
| 1 | R1: Unified Active Session Engine | Prompt Vòng 2 in LocalRetriever nạp đầy đủ: tin nhắn 24h của phiên, activeAlarms từ smart_alarms, previousSummary từ summary_history, chỉ dẫn người dùng, mục lục smart_notes. AssistantPipeline nạp sessionId và smart_alarms. | M1 | ORIGINAL_REQUEST §R1 |
| 2 | R3: Task vs Note Disambiguation | Prompt trong LocalRetriever phân định rõ Nhiệm Vụ (Bảng Nhiệm Vụ) vs Kho Ghi Chú. Khi sửa/xóa nhiệm vụ, AI không tìm trong ghi chú, không đòi ID ghi chú, hướng dẫn thao tác nhanh. | M1 | ORIGINAL_REQUEST §R3 |
| 3 | R2: Zero Task Loss in Floating Bubble | Khi AI trả lời câu chat thông thường (AssistantStep.COMPLETED), Bảng Nhiệm Vụ không bị xóa. expandFloatingCard luôn bảo toàn và hiển thị danh sách nhiệm vụ từ Room DB smart_alarms khi mở lại bóng chat. | M2 | ORIGINAL_REQUEST §R2 |
| 4 | R4: System Prompt Prepending & AI Connection Status | StreamingAiClient tự động gộp System Prompt vào đầu User Prompt cho OpenAI/OpenRouter. FloatingBubbleService hiển thị `⏳ Đang kết nối máy chủ AI...` khi chờ token đầu từ OpenRouter. | M2 | ORIGINAL_REQUEST §R4 |
| 5 | R5: Unit Tests, Verification, APK Build & Git Push | Bổ sung unit tests (LocalRetrieverTest, FloatingBubbleServiceEmpiricalChallengeTest, StreamingAiClientTest). Chạy gradlew testDebugUnitTest đạt 100% PASS. Đóng gói assembleDebug ra app-debug.apk. Tự động commit và push git lên main. | M3 | ORIGINAL_REQUEST §R5 |

## Milestones
| # | Name | Scope | Dependencies | Status |
|---|------|-------|-------------|--------|
| 1 | M1: Backend Engine & Prompt Disambiguation | `LocalRetriever.kt`, `AssistantPipeline.kt`, `LocalRetrieverTest.kt` | Survey | DONE |
| 2 | M2: UI Preservation & Streaming Enhancements | `FloatingBubbleService.kt`, `StreamingAiClient.kt`, `FloatingBubbleServiceEmpiricalChallengeTest.kt`, `StreamingAiClientTest.kt` | M1 | PLANNED |
| 3 | M3: Full Verification, APK Build & Git Push | Full `testDebugUnitTest` (100% pass), `assembleDebug` (`app-debug.apk`), git commit & push | M1, M2 | PLANNED |

## Interface Contracts
### `LocalRetriever.kt`
- Signature:
  ```kotlin
  suspend fun retrieve(
      userPrompt: String,
      decision: Round1Decision,
      excludedNotificationIds: Set<Long> = emptySet(),
      persona: PromptPersona = PromptPersona.GENTLE_ASSISTANT,
      activeAlarms: List<SmartAlarmEntity> = emptyList(),
      previousSummary: String? = null,
      sessionInfo: String? = null,
      notesCatalog: List<SharedNoteEntity> = emptyList()
  ): RetrievedContext
  ```
- Defaults ensure backward compatibility with all existing tests.
- System instruction contains explicit rules:
  1. Distinguish between Tasks in Shift Task Table and Notes in Notes Catalog.
  2. For task reschedule/cancel: guide user "nhấn giữ thẻ để chỉnh sửa, vuốt phải hoàn thành, vuốt trái hủy", never ask for Note ID.
  3. Include Active Alarms, Previous Summary, Session Info, and Notes Catalog in Round 2 prompt.

### `FloatingBubbleService.kt`
- In `AssistantStep.COMPLETED`:
  - If `allTasks.isNotEmpty()`: update `latestSummaryText` and render new tasks.
  - If `allTasks.isEmpty()`: do NOT overwrite `latestSummaryText` with casual chat. Keep active tasks displayed from `alarmDbMap` in `targetTasksContainer`.
- In `expandFloatingCard`:
  - Synthesize and render active alarms from Room DB `alarmDbMap` if parsed tasks from `latestSummaryText` are empty.
- In `AssistantStep.STAGE_4_STREAMING_ANSWER`:
  - If `uiState.streamedContentClean.isBlank()`: show `"⏳ Đang kết nối máy chủ AI..."`.

### `StreamingAiClient.kt`
- In `buildOpenAiCompatibleRequest`:
  - Prepend `systemInstruction` to `prompt` into a single `user` message: `"$sysPrompt\n\n$prompt"`.

## Code Layout
- `app/src/main/java/com/orca/orcaauto/domain/assistant/LocalRetriever.kt`
- `app/src/main/java/com/orca/orcaauto/domain/assistant/AssistantPipeline.kt`
- `app/src/main/java/com/orca/orcaauto/service/FloatingBubbleService.kt`
- `app/src/main/java/com/orca/orcaauto/data/remote/StreamingAiClient.kt`
- `app/src/test/java/com/orca/orcaauto/domain/assistant/LocalRetrieverTest.kt`
- `app/src/test/java/com/orca/orcaauto/domain/assistant/AssistantPipelineTest.kt`
- `app/src/test/java/com/orca/orcaauto/service/FloatingBubbleServiceEmpiricalChallengeTest.kt`
- `app/src/test/java/com/orca/orcaauto/data/remote/StreamingAiClientTest.kt`

## Theme, UI Dock & Unlock Wake Architecture
- **Palette Themes (`ui/theme/AppThemePreset.kt`, `BubbleThemeColors.kt`, `Theme.kt`, `Color.kt`, `WallpaperColorExtractor.kt`):**
  - Supports 4 built-in presets (`OBSIDIAN`, Monochrome White-Black `SWISS_PAPER`, `SAKURA_BLUSH`, and `PIXEL_NATURE`) plus translucent `PHOTO_LIQUID_GLASS` (`useCustomWallpaper = true`) with luminance-adaptive scrims.
  - **`PIXEL_NATURE` Theme (`ui/components/PixelNatureBackdrop.kt`, `PixelArtIcons.kt`, `PixelNatureDockEngine.kt`, `PixelNatureDockView.kt`, `PixelTaskCardFrame.kt`, `PixelVfxOverlayHost.kt`):**
    - Stationary 16-bit alpine wildflower meadow (`res/drawable-nodpi/bg_pixel_nature_meadow.jpg`) with gentle lifecycle-aware drifting cel-shaded cumulus clouds across upper sky (zero gyroscope listener/tilt), frosted translucent surfaces (`~45%` white frost) and deep slate ink typography (`#0F172A`), plus 100% pixel-art `AituVectorIcon` matrices across all `AituIconKind` glyphs.
    - Bottom dock renders 3 planted wooden pixel signposts above the waterline, curved organic azure metaball pond & suction stream, and a flexible-spine Model C1 Pixel Orca (`34x17` grid) with leap cooldown (`1.65s` -> `FAST_SWIM` fallback), low adjacent short-hop probability, smooth 3D `bankScale` turns, and coupled ODE `solveFutureWaterLanding` mid-air intercept.
    - Task cards hug the exact rounded perimeter (`roundedRectBorderPoint`, 0px gap) with deterministic seed-varied layouts across 4 states (`UPCOMING` spring sprouts, `IMMINENT` brown woody vines + leaves + wildflowers, `COMPLETED` curved moss + mushrooms, `CANCELLED` beveled cracked stone slab + inner cracks + stone chips).
    - Completion (`PIXEL_SMOKE`) and cancellation (`PIXEL_BURN`) dispatch to root full-screen touch-transparent `PixelVfxOverlayHost` with unique per-trigger entropy so smoke clouds float past the top screen edge and jagged burn ash flakes fall past the bottom screen edge without clipping or repetition.
  - `BubbleThemeColors` maps `AituPalette` (including `isPixelNature`) into Android View tokens so `FloatingBubbleService`, `BubbleWallpaperManager` (frosted meadow drawable), `BubbleTaskBoardController` (`PIXEL_SMOKE`/`PIXEL_BURN`), `FloatingBubbleService` collapsed sky-ocean pixel Orca orb, and `BubbleDialogRenderer` share the exact active theme with automatic shell & orb rebuilds.
  - `Settings -> Hình nền` renders a compact square palette strip (`[+]`, extracted dominant RGB photo square when available, `OBSIDIAN`, Monochrome White-Black, `SAKURA_BLUSH`, and sky/meadow split swatch `PIXEL_NATURE`) and reveals the 3 `WallpaperMode` selectors only when custom wallpaper mode is active.
- **Interruptible Motion, Day/Night Icons, Dust Dissolve & Dock (`ui/components/FluidBottomDock.kt`, `AituIcons.kt`, `TaskDissolveEffect.kt`, `MainActivity.kt`, `HistorySummaryCard.kt`):**
  - `HorizontalPager` (`beyondBoundsPageCount = 2`, 200ms eased page slide) paired with an unrounded borderless `FluidBottomDock` driven by Dual-Spring viscous suction (`headPos`, `tailPos`, `slotFill[0..2]`).
  - Summary cards show `SUN_CLOUD` (`06:00–17:59`) or `MOON_CLOUD` (`18:00–05:59`) via `resolveSummaryHour`, the defer-queue toggle sits adjacent to the prompt Send button, and task completion/cancellation plays a deterministic dust-dissolve effect across both in-app cards and floating bubble rows.
- **Background Unlock Bubble Wake (`service/FloatingBubbleService.kt`, `service/NotificationMonitorService.kt`):**
  - Wakes `FloatingBubbleService` to `BubbleState.STATE_1_ACTIVE` via `shouldWakeBubbleOnUnlockEvent` on `ACTION_USER_PRESENT` or unlocked `ACTION_SCREEN_ON` whenever `hasUnreadSummary()` and overlay permission are active, independent of Shake-to-Wake.

