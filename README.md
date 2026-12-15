# AItu — Trợ Lý AI Tóm Tắt Thông Báo & Điều Phối Công Việc

AItu là ứng dụng Android viết bằng **Kotlin** và **Jetpack Compose** (Material 3, `minSdk = 26`, `targetSdk = 34`), thu thập thông báo từ **Zalo**, **Telegram**, **Facebook Messenger**, lọc nhiễu cục bộ và tóm tắt công việc theo từng phiên cấu hình độc lập qua **SSE Streaming** đa nhà cung cấp AI.

---

## Kiến Trúc & Tính Năng Cốt Lõi

### 1. Thu Thập & Bảo Vệ Dữ Liệu (`NotificationMonitorService`, `NotificationFilter`, `PiiSanitizer`)
- **Lắng nghe thời gian thực:** `NotificationMonitorService` (`NotificationListenerService`) tiếp nhận thông báo từ Zalo (`com.zing.zalo`), Telegram (`org.telegram.messenger`) và Facebook Messenger (`com.facebook.orca`), kèm `BootReceiver` tự phục hồi sau khi khởi động lại.
- **Khử trùng lặp & Lọc nhiễu cục bộ:**
  - Khử trùng lặp tin nhắn đến với bộ nhớ đệm **O(1) LRU**.
  - **Lọc OTP 3 tầng** và loại trừ tin nhắn rác, quảng cáo, thông báo hệ thống / `FLAG_FOREGROUND_SERVICE`.
  - **Chặn Prompt Injection**, che mờ thông tin nhạy cảm (**PII** — số thẻ, số tài khoản, số điện thoại) trước khi lưu hoặc gửi tới AI.
- **Vòng đời dữ liệu:** `DataLifecycleWorker` tự động dọn thông báo cũ quá 24 giờ và giữ kho dữ liệu gọn nhẹ.

### 2. Pipeline AI 2 Vòng & Đa Nhà Cung Cấp (`AssistantPipeline`, `StreamingAiClient`, `UniversalAiClient`)
- **Vòng 1 — Định tuyến 0-byte egress (`Round1Router`, `LocalRetriever`):** Phân loại và truy xuất ngữ cảnh cục bộ cho `SharedNoteVault` (**Room v9**) mà không đẩy toàn bộ kho ghi chú ra ngoài.
- **Vòng 2 — SSE Streaming thời gian thực (`StreamingAiClient`, `StreamingSseParser`):**
  - Tách riêng **TTFB watchdog** và **stall watchdog** để phát hiện treo luồng chính xác.
  - **Tự động Failover xoay vòng Key Pool:** Hỗ trợ nhiều nhà cung cấp (**Gemini, Groq, DeepSeek, OpenRouter**, tương thích OpenAI) kèm `RateLimitDetector`.
  - **Điều chỉnh mức suy nghĩ (`AssistantThinkingLevel`):** Chọn linh hoạt giữa `Flash`, `Medium` và `Deep`.

### 3. Bong Bóng Nổi 3 Trạng Thái (`FloatingBubbleService` & các module tách rời)
- **Hiệu năng & Trải nghiệm:** Độ trễ mở thẻ `< 25ms`, animation mượt `120 FPS`, `BubbleWallpaperManager` tối ưu nền mờ không block frame cuối.
- **Tương tác thông minh:**
  - `FloatingBubbleImeLayoutHelper`: Tự co giãn thẻ gọn phía trên bàn phím ảo.
  - `FloatingBubbleTextSelectionHelper`: Hỗ trợ chọn/sao chép văn bản gốc mượt mà ngay trong overlay (`TYPE_APPLICATION_OVERLAY`).
  - `FloatingBubbleVoiceHelper` & `VoiceBriefingManager`: Nhập liệu giọng nói dạng nhấn-giữ (kèm `SoundWaveVisualizerView`) và đọc tóm tắt bằng giọng nói.
  - `BubbleWakeActivity`: Trampoline trong suốt giúp đánh thức bong bóng ổn định từ nền trên Android 8+.
  - `ShakeDetector`: Cảm biến lắc **50Hz (`SENSOR_DELAY_GAME`)** kết hợp **3D Dot Product** (bắt chính xác mọi góc nghiêng cổ tay) và tự động tắt khi tắt màn hình hoặc ở màn hình khóa.

### 4. Nhảy Hội Thoại 2 Tầng, Đa Phiên & Báo Thức Thông Minh
- **Nhảy hội thoại 2 tầng (`ChatIntentManager`):** Gắn mã phòng chat 5 ký tự **`ChatRefId`** và mở đúng hội thoại bằng `PendingIntent` tương thích chính sách Background Activity Launch (**BAL**) trên **Android 14/15**.
- **Đa phiên cấu hình (`MultiSessionConfigSection`, `SummarySessionConfig`):** Tách luồng tóm tắt, bộ lọc ứng dụng, khung giờ và phong cách trợ lý độc lập cho từng ngữ cảnh (công việc / cá nhân...).
- **Báo thức thông minh (`SystemAlarmHelper`, `SmartAlarmReceiver`):** Lập lịch báo thức đa tầng với cơ chế fallback `setAndAllowWhileIdle` (không sử dụng quyền `USE_EXACT_ALARM`).
- **Tiện ích bổ sung:** Sao lưu & khôi phục dữ liệu qua Storage Access Framework (**SAF** — `BackupManager`; loại trừ `aitu_secure_prefs.xml` khỏi Google Cloud Backup nhưng vẫn hỗ trợ chuyển máy qua Device Transfer), hỗ trợ song ngữ **Việt – Anh**, tối ưu R8 cho bản Release và bộ **unit test JVM**.

---

## Cấu Trúc Dự Án

```text
AItu/
├── app/
│   ├── build.gradle.kts                  # Cấu hình Compose, KSP, R8 Release, minSdk 26 / targetSdk 34
│   ├── proguard-rules.pro                # Quy tắc giữ mã cho R8
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── res/xml/data_extraction_rules.xml
│       │   └── java/com/csorca/orcaaitu/
│       │       ├── AituApplication.kt
│       │       ├── data/
│       │       │   ├── backup/           # BackupManager (SAF JSON export/import)
│       │       │   ├── local/            # Room v9 (AppDatabase, DAOs, Entities)
│       │       │   ├── preferences/      # EncryptedSharedPreferences, Sessions, Filter Rules
│       │       │   └── remote/           # StreamingAiClient, UniversalAiClient, RateLimitDetector
│       │       ├── domain/
│       │       │   ├── ai/               # SequentialAiQueue
│       │       │   ├── alarm/            # SystemAlarmHelper
│       │       │   ├── assistant/        # AssistantPipeline, Round1Router, ContextPacker, LocalRetriever
│       │       │   ├── filter/           # NotificationFilter, PiiSanitizer, SummaryParser
│       │       │   ├── notes/            # SharedNoteRepository
│       │       │   ├── prompt/           # GeminiPromptBuilder, PromptPersona, AiLanguage
│       │       │   └── voice/            # VoiceBriefingManager
│       │       ├── receiver/             # SmartAlarmReceiver
│       │       ├── service/              # NotificationMonitorService, FloatingBubbleService + helpers, ChatIntentManager, ShakeDetector
│       │       ├── ui/                   # Screens (History, Notes, Settings), Components, Theme, Locale
│       │       └── worker/               # SummaryWorker, DataLifecycleWorker, WorkScheduler
│       └── test/                         # Bộ Unit Test JVM
└── gradle/libs.versions.toml
```

---

## Biên Dịch & Kiểm Thử

**Yêu cầu:** JDK 17+ và Android SDK (API 34).

```powershell
# Chạy toàn bộ Unit Test JVM
.\gradlew.bat testDebugUnitTest --no-daemon

# Biên dịch APK Debug
.\gradlew.bat assembleDebug --no-daemon

# Biên dịch APK Release (R8 minify + shrinkResources)
.\gradlew.bat assembleRelease --no-daemon
```

- APK Debug: `app/build/outputs/apk/debug/app-debug.apk`
- APK Release: `app/build/outputs/apk/release/app-release.apk`

---

## Thiết Lập Lần Đầu & Giới Hạn Thực Tế

1. **Cấp quyền hệ thống bắt buộc:**
   - **Notification Access (`BIND_NOTIFICATION_LISTENER_SERVICE`):** Cho phép đọc thông báo Zalo, Telegram, Messenger.
   - **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`):** Cần thiết để hiển thị bong bóng nổi 3 trạng thái.
   - **Bỏ qua tối ưu hóa pin & Autostart (Xiaomi/Oppo/Vivo):** Giúp `NotificationMonitorService` và `WorkManager` hoạt động ổn định trong nền.
2. **Thêm API Key:** Vào tab **Cài đặt** -> thêm ít nhất 1 API Key (Gemini, Groq, DeepSeek hoặc OpenRouter) và kiểm tra kết nối.
3. **Giới hạn thực tế của nền tảng Android:**
   - Ứng dụng **chỉ đọc được nội dung hiển thị trên thanh thông báo hệ thống**; nếu tin nhắn bị ẩn nội dung ngoài màn hình khóa/thông báo hoặc người dùng tắt thông báo của ứng dụng chat thì không thể thu thập.
   - Trên một số ROM OEM tùy biến sâu (MIUI/HyperOS, ColorOS), hệ thống vẫn có thể tạm đóng băng tiến trình nền nếu người dùng chưa bật **Tự khởi chạy (Autostart)** hoặc chưa tắt tiết kiệm pin cho ứng dụng.
