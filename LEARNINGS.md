# Engineering Learnings & Post-Mortems (OrcaAuto)

Tóm tắt các sự cố thực tế đã trả giá để tuyệt đối không lặp lại.

## #001 — Bẫy "Test Xanh" & Watchdog 15s Tự Cắt Stream (16/11/2026 · P0)
- **Sự cố:** 259/259 unit test pass nhưng 100% câu hỏi trên máy thật báo "Mất kết nối mạng" ở giây 15.
- **Nguyên nhân gốc:** Watchdog bấm giờ từ $t=0$ trong khi Round 1 + TTFB Round 2 tốn 15–22s; unit test mock `delay(40)` che lấp độ trễ thật.
- **Quy tắc rút ra:**
  1. Unit test xanh trên JVM không chứng minh chạy ổn ngoài đời — luôn tính ngân sách độ trễ thực ($P_{99}$).
  2. Watchdog stream bắt buộc **2 pha**: pha chờ TTFB (45–60s) tách biệt pha canh nghẽn giữa dòng (25s, chỉ chạy sau token đầu).
  3. Không gom mọi lỗi thành "Mất mạng" — tách rõ mất mạng thật, 401/403, 429, 5xx và timeout.

## #002 — Kẹt Failover Stream Trên Key Hỏng (16/11/2026 · P1)
- **Sự cố:** Key lỗi 401/404/500/503/Timeout không tự nhảy sang key dự phòng; lỗi timeout server bị báo nhầm là mất mạng.
- **Nguyên nhân gốc:** `exhaustedKeyIds` chỉ đánh dấu HTTP 429; `isNetworkException` bắt nhầm chuỗi `"timeout"`.
- **Quy tắc rút ra:** Mọi lỗi key trong phiên stream đều phải loại key đó khỏi lượt chọn kế tiếp; chỉ báo mất mạng khi `ConnectivityManager` (`NET_CAPABILITY_VALIDATED`) hoặc `UnknownHostException` xác nhận.

## #003 — 7 Lỗ Hổng Vòng Đời, Concurrency & OEM Overlay (16/11/2026 · P1)
- **Sự cố:** Rò rỉ shimmer animator chạy ngầm, nuốt `CancellationException`, data race buffer stream, reset timeout 90s mỗi lần nhảy key, `alarmDbMap` thiếu `@Volatile`, giật phím do cấp phát `Drawable` trong `TextWatcher`, và lỗi selection/ghost handles trên OEM Overlay & Compose.
- **Quy tắc rút ra:**
  1. Hủy `Runnable` + cờ trạng thái cho mọi `ValueAnimator.INFINITE` chạy qua `post`.
  2. Không nuốt `CancellationException` (trừ nhánh watchdog có chủ đích).
  3. Đồng bộ hóa buffer đa luồng (`synchronized`) và gắn `@Volatile`/`Atomic*` cho biến chia sẻ giữa luồng.
  4. Chặn trần thời gian toàn cục cố định cho chuỗi failover (không reset khi đổi key).
  5. Cache `Drawable` trong `TextWatcher`; xác thực Internet bằng `NET_CAPABILITY_VALIDATED`.
  6. Overlay `EditText`: phân biệt ô trống (nhấn giữ dán nhanh) vs. ô có chữ (giữ native drag handles + toolbar nội bộ, tắt `ActionMode.TYPE_FLOATING`); dọn vùng chọn khi thu gọn Compose `SelectionContainer`.

## #004 — Chữa Mù STT (`e7afd01`) & 4 Lỗi Thiết Kế Skydive V1 (01–02/01/2027 · P1)
- **Sự cố:**
  - `e7afd01`: 4 agent suy đoán tĩnh không có log máy thật, thêm AudioFocus / `EXTRA_BIASING_STRINGS` / vòng retry → gọi `"Orca"` vẫn xịt, phải revert về `f386698` và gắn trace `ORCA_VOICE_TRACE` vào Bảng Debug.
  - Skydive V1: giới hạn cứng 8 bước/90s; timer STT 9,5s cứng không reset khi đang nói làm cắt ngang câu & restart mic kêu bíp; duyệt UI BFS phẳng tách rời nút với chữ; `open_app` chờ cứng `450ms` chụp trúng splash; `SkydiveSessionMemory` chỉ lưu `#ID` chết.
- **Quy tắc rút ra (đã chốt ở `1113325`):**
  1. **Không sửa mù lỗi thiết bị/STT:** Chưa có `ORCA_VOICE_TRACE` / `ORCA_AGENT` thật thì không đoán mò đổi AudioFocus hay extras nhạy cảm.
  2. **STT không cắt giữa câu:** Sliding watchdog gia hạn khi đang nói (trần 45s), reset cờ nói ở `onEndOfSpeech`, gộp `UNSTABLE_TEXT` (chống nhân đôi prefix), luôn giải cứu `activeCapturedCommand` trước khi tắt mic.
  3. **Accessibility thông minh & an toàn:** DFS gom nhãn con vào container clickable nhưng giữ `text`/`contentDesc` gốc trong `NodeLocator`, kiểm cờ `truncated` chống ẩn ô mật khẩu con, `tap_point` fail-closed + quét mật khẩu sống, và `safeRecycle` trong `try/finally`.
  4. **Vòng lặp không giới hạn bước đi kèm chống kẹt:** Dùng `fingerprint()` lấy mẫu đều toàn màn hình để ngắt cả lặp `A→A` lẫn luân phiên `A→B→A→B` khi UI không đổi 4 lần, thay vì chặt cứng 8 bước.
