# Quy tắc Kỹ thuật & Vận hành — OrcaAuto

> Nguyên tắc làm việc chung nằm tại Global `~/.gemini/GEMINI.md`. File này chỉ quy định kỷ luật riêng cho `OrcaAuto` (và proxy `d:\du an\orca-api-proxy`).

## 1. Trung thực tuyệt đối & Kỷ luật 1 Nguyên nhân gốc
- **Kiểm chứng trên `HEAD` thật:** Trước khi kết luận "đã sửa" hay "chưa sửa", bắt buộc kiểm bằng `git log`/`git show`/`read_file` — không dựa trí nhớ hay tóm tắt cũ. Mọi commit hash, số dòng, số test phải từ output thật; chưa kiểm thì nói `"chưa kiểm tra"`.
- **Đúng 1 nguyên nhân gốc, cấm chữa mù máy thật:** Lỗi phụ thuộc OEM/OS (Android 14/15 FGS, Google STT, Accessibility) tuyệt đối không suy đoán tĩnh để sửa hàng loạt. Vì máy PC không có `adb`, ưu tiên đọc/gắn trace qua **Cài đặt → Bảng Debug** (`ORCA_VOICE_TRACE`, `ORCA_AGENT`) trước khi đổi logic.
- **Giữ chặt phạm vi:** Yêu cầu điều tra/chẩn đoán → chỉ đọc và báo cáo, không tự sửa. Chỉ sửa phân hệ được yêu cầu; thay đổi kiến trúc lớn cần chốt kế hoạch trước.

## 2. Bất biến Kỹ thuật Bắt buộc
- **Coroutine & Concurrency:** Không bao giờ nuốt `CancellationException`. Mọi buffer/state dùng chung giữa luồng phải có `synchronized`, `@Volatile` hoặc `Atomic*`. Mọi `ValueAnimator.INFINITE` khởi tạo qua `post`/`postDelayed` phải giữ `Runnable` + cờ trạng thái để hủy sạch.
- **Comment tối giản:** Chỉ giữ comment ngắn giải thích lý do đặc biệt (OEM/OS, TOCTOU, binder recycle, vòng đời); tuyệt đối không thêm KDoc/comment thừa giải thích code hiển nhiên.
- **Mạng & Streaming:** Mọi failover đa key phải có trần thời gian toàn cục cố định (không reset khi nhảy key). Watchdog stream tách 2 pha (chờ TTFB vs. nghẽn giữa dòng). Chỉ báo "mất mạng" khi `NET_CAPABILITY_VALIDATED` thất bại hoặc `UnknownHostException`. Không cấp phát `Drawable`/`Paint` mới trong `TextWatcher`.
- **Overlay OEM & Compose:** Trên `TYPE_APPLICATION_OVERLAY`, không ép `setOnLongClickListener` dán đè lên ô đã có chữ — phân biệt ô trống (dán nhanh) và ô có chữ (giữ native selection + toolbar cắt/chép/dán/chọn tất cả, tắt `ActionMode.TYPE_FLOATING` chống crash OEM). Trong Compose, dọn vùng chọn khi thu gọn `SelectionContainer`.
- **Skydive Screen Agent & Voice:**
  - Giữ lắng nghe nền im lặng — tuyệt đối không bật lại popup thu âm (`showWakeListening`, `showSkydiveListening`).
  - SafeGate chỉ hỏi xác nhận với **mật khẩu/PIN/OTP** và **ngân hàng/ví điện tử** (kể cả `tap_point` phải fail-closed khi `root == null` và quét node mật khẩu sống).
  - Accessibility DFS gom nhãn con phải giữ nguyên `text`/`contentDesc` gốc trong `NodeLocator`, đánh dấu `truncated` để không bỏ sót node con, và `safeRecycle` mọi node trong `try/finally` trên API < 34.
  - STT dùng sliding watchdog có trần an toàn, gộp `UNSTABLE_TEXT`, giải cứu câu đã nghe khi timeout/lỗi, và reset cờ đang nói trong `onEndOfSpeech`.

## 3. Cổng Kiểm chứng & Giao hàng (Delivery Gate)
- **Mọi thay đổi logic:** `.\gradlew.bat testDebugUnitTest --no-daemon` bắt buộc pass 100%.
- **Review chéo B1 & B2 (Tier 1 cho patch nhỏ; Tier 2 full swarm cho refactor lớn / đổi Room schema):**
  - **B1 (State, Concurrency, Security/TOCTOU, Binder Leak)** và **B2 (UI, Lifecycle, STT/Touch, Rollback)** đọc 100% `git diff` — **cấm B1/B2 chạy Gradle**.
  - **Luật Chứng minh phản bác:** Muốn cấp `PASS`, mỗi reviewer phải nêu ít nhất 2 kịch bản phá hoại thực tế và trích dòng code chứng minh đã chặn được. Nếu `FAIL`, sửa nhanh tối đa 1 lượt rồi thẩm định lại.
- **Build & Phát hành:** Chỉ chạy `assembleDebug`/`assembleRelease` khi cần bản cài máy thật sau khi unit test + B1 + B2 đạt 100%. Pass xong tự động `git commit` & `git push origin main` (và cập nhật APK lên Drive `putin91210@gmail.com` nếu plugin đã kết nối).

## 4. Phân hệ sở hữu (Domain Map)
1. **Notification & Chat-Jump:** `NotificationMonitorService`, `NotificationFilter`, `ChatIntentManager`.
2. **AI Pipeline & Proxy:** `LiveAiChatHelper`, `SequentialAiQueue`, `StreamingAiClient`, `ManagedProxyClient`, `Round1Router`, `GeminiPromptBuilder`, `DataLifecycleWorker`, `d:\du an\orca-api-proxy`.
3. **Scheduler & Preferences:** `WorkScheduler`, `SummaryWorker`, `UserPreferences`.
4. **Bubble, Voice & Skydive:** `FloatingBubbleService`, `BubbleWakeActivity`, `BubbleTaskBoardController`, `FloatingBubbleVoiceHelper`, `SkydiveOverlayController`, `AituScreenAccessibilityService`, `domain/screenagent/*`, `VoiceBriefingManager`.
5. **In-App UI & Notes:** `MainActivity`, `*Screen.kt`, `AssistantChatSheet`, `SharedNoteRepository*`.
6. **Storage, Alarm & Backup:** `AppDatabase`, `*Dao.kt`, `*Entity.kt`, `SystemAlarmHelper`, `BackupManager`.

## 5. Chuẩn báo cáo bàn giao (3 điểm ngắn gọn)
1. **Ngữ cảnh đã kiểm chứng:** File/hàm thực sự đã đọc/sửa.
2. **Đánh đổi & biên lỗi đã chặn:** Lý do chọn cách làm và lỗi đã bịt.
3. **Bằng chứng kiểm chứng:** Output test/build/review thật + phần nào chưa test được trên máy vật lý.
