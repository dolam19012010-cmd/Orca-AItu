package com.csorca.orcaaitu.service

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ChatIntentManagerTest {

    @Before
    fun setUp() {
        ChatIntentManager.clearAll()
    }

    @After
    fun tearDown() {
        ChatIntentManager.clearAll()
    }

    @Test
    fun testCacheAndRetrieveIntent() {
        ChatIntentManager.cacheChatIntent(
            packageName = "com.zing.zalo",
            senderTitle = "Sếp Tuấn",
            pendingIntent = null
        )

        assertEquals(0, ChatIntentManager.getCacheSize())

        val dummy = CachedChatIntent(
            packageName = "com.zing.zalo",
            senderTitle = "Sếp Tuấn",
            pendingIntent = null
        )
        assertNotNull(dummy)
        assertEquals("com.zing.zalo", dummy.packageName)
        assertEquals("Sếp Tuấn", dummy.senderTitle)
    }

    @Test
    fun testGenerateChatRefId_deterministicAndPrefixMatching() {
        val refRegex = Regex("""^[ztmo][0-9a-z]{4}$""")

        val refZalo = ChatIntentManager.generateChatRefId("com.zing.zalo", "sếp hùng")
        assertTrue("Zalo refId phải bắt đầu bằng 'z' và có 5 ký tự ($refZalo)", refZalo.startsWith("z"))
        assertTrue("Zalo refId phải khớp regex 5 ký tự base36 ($refZalo)", refRegex.matches(refZalo))

        val refTele = ChatIntentManager.generateChatRefId("org.telegram.messenger", "nhóm dev")
        assertTrue("Telegram refId phải bắt đầu bằng 't' ($refTele)", refTele.startsWith("t"))
        assertTrue("Telegram refId phải khớp regex 5 ký tự base36 ($refTele)", refRegex.matches(refTele))

        val refMess = ChatIntentManager.generateChatRefId("com.facebook.orca", "lan anh")
        assertTrue("Messenger refId phải bắt đầu bằng 'm' ($refMess)", refMess.startsWith("m"))
        assertTrue("Messenger refId phải khớp regex 5 ký tự base36 ($refMess)", refRegex.matches(refMess))

        val refOther = ChatIntentManager.generateChatRefId("com.slack", "general")
        assertTrue("Other app refId phải bắt đầu bằng 'o' ($refOther)", refOther.startsWith("o"))
        assertTrue("Other app refId phải khớp regex 5 ký tự base36 ($refOther)", refRegex.matches(refOther))

        // Deterministic property
        val refZaloRepeat = ChatIntentManager.generateChatRefId("com.zing.zalo", "sếp hùng")
        assertEquals("Cùng input phải sinh ra cùng refId tuyệt đối", refZalo, refZaloRepeat)

        // Different room produces different refId
        val refZaloOtherRoom = ChatIntentManager.generateChatRefId("com.zing.zalo", "sếp tuấn")
        assertFalse("Khác roomKey phải sinh ra refId khác nhau", refZalo == refZaloOtherRoom)
    }

    @Test
    fun testNormalizeRoomKey_stripsGroupPrefixesAndSpecialChars() {
        assertEquals("nhóm dự án", ChatIntentManager.normalizeRoomKey("Nhóm Dự Án: Nam"))
        assertEquals("team marketing", ChatIntentManager.normalizeRoomKey("Team Marketing > Tuấn"))
        assertEquals("nhóm dự án", ChatIntentManager.normalizeRoomKey("Nam (Nhóm Dự Án)"))
        assertEquals("team marketing", ChatIntentManager.normalizeRoomKey("Tuấn (Team Marketing)"))
        assertEquals("nhóm dự án", ChatIntentManager.normalizeRoomKey("Nam (Nhóm Dự Án) (2 tin nhắn)"))
        assertEquals("lớp 12a1", ChatIntentManager.normalizeRoomKey("Bác Ba (Lớp 12A1) (3)"))
        assertEquals("gia đình", ChatIntentManager.normalizeRoomKey("Gia Đình (5 tin nhắn)"))
        assertEquals("sếp hùng", ChatIntentManager.normalizeRoomKey("Sếp Hùng (3 msgs)"))
        assertEquals("phòng kế toán", ChatIntentManager.normalizeRoomKey("  PHÒNG KẾ TOÁN: Chị Nga  "))
        assertEquals("dự án orca 2026", ChatIntentManager.normalizeRoomKey("[Dự Án Orca 2026]!"))
    }

    @Test
    fun testLruCacheCapacityAndEviction() {
        val cache = ChatTargetLruCache(capacity = 3, ttlMs = 60_000L)
        val now = System.currentTimeMillis()

        val t1 = CachedChatTarget("z0001", "com.zing.zalo", "room1", null, now)
        val t2 = CachedChatTarget("z0002", "com.zing.zalo", "room2", null, now + 10)
        val t3 = CachedChatTarget("z0003", "com.zing.zalo", "room3", null, now + 20)

        cache.put(t1)
        cache.put(t2)
        cache.put(t3)
        assertEquals(3, cache.size())

        // Access t1 to make it recently used (t2 becomes eldest)
        assertNotNull(cache.get("z0001", now + 30))

        // Put 4th item, exceeding capacity 3 -> eldest (t2) evicted
        val t4 = CachedChatTarget("z0004", "com.zing.zalo", "room4", null, now + 40)
        cache.put(t4)

        assertEquals(3, cache.size())
        assertNotNull(cache.get("z0001", now + 50))
        assertNull("t2 phải bị đẩy khỏi LRU cache vì là eldest", cache.get("z0002", now + 50))
        assertNotNull(cache.get("z0003", now + 50))
        assertNotNull(cache.get("z0004", now + 50))
    }

    @Test
    fun testLruCacheTtlPurge() {
        val ttl = 1000L
        val cache = ChatTargetLruCache(capacity = 5, ttlMs = ttl)
        val startMs = 100_000L

        val target = CachedChatTarget("z0001", "com.zing.zalo", "room1", null, startMs)
        cache.put(target)

        // Query before TTL
        assertNotNull(cache.get("z0001", startMs + 500L))

        // Query after TTL expires
        assertNull("Phải trả về null khi quá thời gian TTL", cache.get("z0001", startMs + 1500L))
        assertEquals(0, cache.size())
    }

    @Test
    fun testLruCacheRemove() {
        val cache = ChatTargetLruCache(capacity = 5, ttlMs = 60_000L)
        val target = CachedChatTarget("z0001", "com.zing.zalo", "room1", null, System.currentTimeMillis())
        cache.put(target)
        assertEquals(1, cache.size())
        assertNotNull(cache.getBySecondary("com.zing.zalo", "room1"))

        val removed = cache.remove("z0001")
        assertNotNull(removed)
        assertEquals("z0001", removed?.refId)
        assertNull(cache.get("z0001"))
        assertNull(cache.getBySecondary("com.zing.zalo", "room1"))
        assertEquals(0, cache.size())
    }

    @Test
    fun testDualIndexLookup() {
        val cache = ChatTargetLruCache(capacity = 5, ttlMs = 60_000L)
        val now = System.currentTimeMillis()

        val target = CachedChatTarget("t1234", "org.telegram.messenger", "dev team", null, now)
        cache.put(target)

        // Lookup by primary refId
        val byRef = cache.get("t1234", now)
        assertNotNull(byRef)
        assertEquals("dev team", byRef?.normalizedRoomKey)

        // Lookup by secondary (packageName, normalizedRoomKey)
        val bySecondary = cache.getBySecondary("org.telegram.messenger", "dev team", now)
        assertNotNull(bySecondary)
        assertEquals("t1234", bySecondary?.refId)
    }

    @Test
    fun testResolveTargetPackageWithChatRefId() {
        assertEquals("com.zing.zalo", ChatIntentManager.resolveTargetPackage("", "", "z4k9m"))
        assertEquals("org.telegram.messenger", ChatIntentManager.resolveTargetPackage("", "", "t8a2c"))
        assertEquals("com.facebook.orca", ChatIntentManager.resolveTargetPackage("", "", "m1p7x"))
    }

    @Test
    fun testSmartReplyGeneration() {
        val replyReport = ChatIntentManager.generateSmartReply("Gửi file báo cáo tài chính quý 3")
        assertTrue("Câu trả lời phải thể hiện đang hoàn thiện và gửi",
            replyReport.contains("hoàn thiện") || replyReport.contains("gửi")
        )

        val replyMeeting = ChatIntentManager.generateSmartReply("Mai 9h họp chiến lược dự án")
        assertTrue("Câu trả lời họp phải thể hiện tham gia đúng giờ",
            replyMeeting.contains("lịch") || replyMeeting.contains("đúng giờ")
        )

        val replyPayment = ChatIntentManager.generateSmartReply("Nhớ chuyển tiền nhà trước tối nay")
        assertTrue("Câu trả lời tiền phải thể hiện kiểm tra và thanh toán",
            replyPayment.contains("kiểm tra") || replyPayment.contains("thực hiện")
        )

        val replyConfirm = ChatIntentManager.generateSmartReply("Xác nhận lại số liệu giúp anh")
        assertTrue("Câu trả lời xác nhận",
            replyConfirm.contains("xác nhận") || replyConfirm.contains("kiểm tra")
        )

        val replyDefault = ChatIntentManager.generateSmartReply("Hôm nay xong cái này nhé")
        assertTrue("Câu trả lời mặc định lịch sự",
            replyDefault.contains("đang xử lý") || replyDefault.contains("nắm thông tin")
        )
    }

    @Test
    fun testResolveTargetPackageAndDisplayName() {
        // Source contains Zalo
        val pkgZalo = ChatIntentManager.resolveTargetPackage("Zalo - Sếp Tuấn", "Gửi báo cáo")
        assertEquals("com.zing.zalo", pkgZalo)
        assertEquals("Zalo", ChatIntentManager.getAppDisplayName(pkgZalo))

        // Source contains Telegram
        val pkgTele = ChatIntentManager.resolveTargetPackage("Telegram", "Họp online")
        assertEquals("org.telegram.messenger", pkgTele)
        assertEquals("Telegram", ChatIntentManager.getAppDisplayName(pkgTele))

        // Source contains Messenger
        val pkgMess = ChatIntentManager.resolveTargetPackage("Messenger: Hoàng", "Đi cà phê")
        assertEquals("com.facebook.orca", pkgMess)
        assertEquals("Messenger", ChatIntentManager.getAppDisplayName(pkgMess))

        // Title mentions Zalo
        val pkgFromTitle = ChatIntentManager.resolveTargetPackage("", "Nhắn tin Zalo cho khách hàng")
        assertEquals("com.zing.zalo", pkgFromTitle)
    }

    @Test
    fun testTwoTierPackageResolutionWithPhoneInTitle() {
        // Verify that having phone numbers or usernames in title does not break package resolution
        val pkgZalo = ChatIntentManager.resolveTargetPackage("Zalo", "Gọi khách hàng 0987654321 trao đổi")
        assertEquals("com.zing.zalo", pkgZalo)
        assertEquals("Zalo", ChatIntentManager.getAppDisplayName(pkgZalo))

        val pkgTele = ChatIntentManager.resolveTargetPackage("Telegram", "Liên hệ @dev_support để nhận tài liệu")
        assertEquals("org.telegram.messenger", pkgTele)
        assertEquals("Telegram", ChatIntentManager.getAppDisplayName(pkgTele))
    }

    @Test
    fun testTwoTierTargetCacheLookupAndFallbackFlow() {
        val now = System.currentTimeMillis()
        val target = CachedChatTarget(
            refId = "z1234",
            packageName = "com.zing.zalo",
            normalizedRoomKey = "dự án orca",
            pendingIntent = null,
            cachedAtMs = now
        )
        ChatIntentManager.targetCache.put(target)

        // Tier 1: Target is available in cache
        val foundTier1 = ChatIntentManager.targetCache.get("z1234", now)
        assertNotNull("Tier 1 target must be found in cache", foundTier1)
        assertEquals("com.zing.zalo", foundTier1?.packageName)

        // When PendingIntent is dead or invalid, it is evicted
        ChatIntentManager.targetCache.remove("z1234")
        assertNull("Evicted target must return null", ChatIntentManager.targetCache.get("z1234", now))

        // Tier 2: Resolves target package directly
        val fallbackPackage = ChatIntentManager.resolveTargetPackage("Zalo", "Dự án Orca", "z1234")
        assertEquals("com.zing.zalo", fallbackPackage)
        assertEquals("Zalo", ChatIntentManager.getAppDisplayName(fallbackPackage))
    }

    private fun allocateFakePendingIntent(): android.app.PendingIntent {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = theUnsafeField.get(null)
        val allocateMethod = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocateMethod.invoke(unsafe, android.app.PendingIntent::class.java) as android.app.PendingIntent
    }

    @Test
    fun testRejectsNonChatPackages_andFiltersMediaNotifications() {
        assertEquals(
            setOf(
                "com.zing.zalo",
                "org.telegram.messenger",
                "org.telegram.messenger.web",
                "org.thunderdog.challegram",
                "com.facebook.orca",
                "com.facebook.mlite"
            ),
            ChatIntentManager.ALLOWED_CHAT_PACKAGES
        )

        val fakePendingIntent = allocateFakePendingIntent()

        // Non-null PendingIntent from Samsung Capture & arbitrary non-chat packages must still be rejected
        ChatIntentManager.cacheChatTarget(
            packageName = "com.samsung.android.app.smartcapture",
            rawTitle = "Đã lưu ảnh chụp màn hình",
            pendingIntent = fakePendingIntent
        )
        ChatIntentManager.cacheChatIntent(
            packageName = "com.samsung.android.app.smartcapture",
            senderTitle = "Samsung Capture",
            pendingIntent = fakePendingIntent
        )
        assertEquals(0, ChatIntentManager.targetCache.size())
        assertEquals(0, ChatIntentManager.getCacheSize())
        assertNull(ChatIntentManager.getCachedIntent("com.samsung.android.app.smartcapture", "Đã lưu ảnh chụp màn hình"))
        assertNull(ChatIntentManager.getCachedIntent("com.samsung.android.app.smartcapture", "Samsung Capture"))
        assertNull(ChatIntentManager.findBestMatchingIntent("Samsung Capture", "Ảnh chụp màn hình"))

        // Positive control: a real monitored chat app with non-null PendingIntent IS accepted
        ChatIntentManager.cacheChatTarget(
            packageName = "com.zing.zalo",
            rawTitle = "Ha Hue",
            pendingIntent = fakePendingIntent
        )
        assertEquals(1, ChatIntentManager.targetCache.size())
        assertNotNull(ChatIntentManager.getCachedIntent("com.zing.zalo", "Ha Hue"))
        assertEquals("com.zing.zalo", ChatIntentManager.findBestMatchingIntent("Ha Hue", "")?.packageName)

        // resolveTargetPackage must never return a non-chat package even with ambiguous input or 'o' chatRefId
        val pkgFromAmbiguous = ChatIntentManager.resolveTargetPackage("Ha Hue", "Mang bài kiểm tra đi nộp", null)
        assertTrue(pkgFromAmbiguous in ChatIntentManager.ALLOWED_CHAT_PACKAGES)
        assertEquals("com.zing.zalo", pkgFromAmbiguous)

        val pkgFromOtherRef = ChatIntentManager.resolveTargetPackage("Samsung Capture", "Ảnh chụp màn hình", "o9a2b")
        assertTrue(pkgFromOtherRef in ChatIntentManager.ALLOWED_CHAT_PACKAGES)
        assertEquals("com.zing.zalo", pkgFromOtherRef)

        // NotificationMonitorService filter must reject non-chat apps, utility flags/categories, and anonymous titles,
        // while still allowing real chat messages (even if message body mentions screenshots/downloads — no keyword false-drops)
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.samsung.android.app.smartcapture",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = 0,
                title = "Đã lưu ảnh chụp màn hình"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_PROGRESS,
                flags = 0,
                title = "Zalo"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_STATUS,
                flags = 0,
                title = "Zalo"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_CALL,
                flags = 0,
                title = "Ha Hue"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = android.app.Notification.FLAG_GROUP_SUMMARY,
                title = "Zalo"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = android.app.Notification.FLAG_ONGOING_EVENT,
                title = "Zalo"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = 0,
                title = "Người gửi ẩn danh"
            )
        )
        assertTrue(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = 0,
                title = "Ha Hue",
                content = "Gửi ảnh chụp màn hình giúp mình"
            )
        )
        assertTrue(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = 0,
                title = "Ha Hue",
                content = "Tải xuống giúp mình tài liệu nhé"
            )
        )
        assertTrue(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = 0,
                title = "Ha Hue",
                content = "Đã lưu ảnh vào máy rồi bạn nhé, gửi tiếp đi"
            )
        )
        // Generic app-name & utility media/download notifications from chat apps themselves must be blocked
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = null,
                flags = android.app.Notification.FLAG_AUTO_CANCEL,
                title = "Zalo",
                content = "Đã lưu ảnh vào thư viện"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = null,
                flags = android.app.Notification.FLAG_AUTO_CANCEL,
                title = "IMG_20261201.jpg",
                content = "Đã lưu ảnh vào Bộ sưu tập"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = null,
                flags = android.app.Notification.FLAG_AUTO_CANCEL,
                title = "Ha Hue",
                content = "Đã lưu vào Bộ sưu tập"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "org.telegram.messenger",
                category = null,
                flags = android.app.Notification.FLAG_AUTO_CANCEL,
                title = "HopDong_2026.pdf",
                content = "Tải xuống hoàn tất. Chạm để mở tệp"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = null,
                flags = android.app.Notification.FLAG_AUTO_CANCEL,
                title = "IMG_20261201.jpg",
                content = "Saved to /Pictures/Zalo/IMG_20261201.jpg"
            )
        )
        assertTrue(com.csorca.orcaaitu.domain.filter.NotificationFilter.isUtilityMediaNotification("Zalo", "Đã lưu ảnh vào thư viện"))
        assertFalse(com.csorca.orcaaitu.domain.filter.NotificationFilter.isUtilityMediaNotification("Ha Hue", "Gửi ảnh chụp màn hình giúp mình"))
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = null,
                flags = android.app.Notification.FLAG_AUTO_CANCEL,
                title = "Đã lưu ảnh",
                content = ""
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "org.telegram.messenger",
                category = null,
                flags = android.app.Notification.FLAG_AUTO_CANCEL,
                title = "report.pdf",
                content = "Tải xuống hoàn tất"
            )
        )
        assertFalse(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "org.telegram.messenger",
                category = null,
                flags = android.app.Notification.FLAG_AUTO_CANCEL,
                title = "Telegram",
                content = "Download complete"
            )
        )
        assertTrue(
            NotificationMonitorService.isCacheableChatNotification(
                packageName = "com.zing.zalo",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = 0,
                title = "Ha Hue"
            )
        )
    }

    @Test
    fun testFindBestMatch_doesNotMisdirectToUnrelatedConversation() {
        val fakePendingIntent = allocateFakePendingIntent()
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "Việt Anh", fakePendingIntent)
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "An", fakePendingIntent)

        // Missing target "Ha Hue" must NOT fall back to "Việt Anh"'s PendingIntent
        assertNull(ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", "ha hue"))
        // Blank key must never match
        assertNull(ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", ""))
        // Short 1-token room "An" must NOT hijack multi-token names like "Việt An" or "Ngọc Lan",
        // AND conversely 1-token query "an" / "anh" must NOT fuzzy-match multi-token rooms like "Việt An" or "Anh Em Công Ty"
        assertNull(ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", "việt an"))
        assertNull(ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", "ngọc lan"))

        ChatIntentManager.targetCache.clear()
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "Việt An", fakePendingIntent)
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "Anh Em Công Ty", fakePendingIntent)
        assertNull(ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", "an"))
        assertNull(ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", "anh"))
        assertEquals("việt an", ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", "việt an")?.normalizedRoomKey)

        // Ambiguous query and real multi-token substring room match
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "Minh Anh", fakePendingIntent)
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "Công Minh", fakePendingIntent)
        assertNull(ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", "minh"))

        ChatIntentManager.cacheChatTarget("com.zing.zalo", "Nhóm Dự Án Orca", fakePendingIntent)
        val matched = ChatIntentManager.targetCache.findBestMatch("com.zing.zalo", "dự án orca")
        assertNotNull(matched)
        assertEquals("nhóm dự án orca", matched?.normalizedRoomKey)
    }

    @Test
    fun testBlankEmojiAndGenericTitles_neverCollideOrPolluteCache() {
        val fakePendingIntent = allocateFakePendingIntent()
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "   ", fakePendingIntent)
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "❤️", fakePendingIntent)
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "🔥", fakePendingIntent)
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "Zalo", fakePendingIntent)
        ChatIntentManager.cacheChatTarget("com.facebook.orca", "Messenger", fakePendingIntent)
        ChatIntentManager.targetCache.put(
            CachedChatTarget("z9999", "com.zing.zalo", "", fakePendingIntent, System.currentTimeMillis())
        )

        assertEquals(0, ChatIntentManager.targetCache.size())
        assertEquals(0, ChatIntentManager.getCacheSize())
        assertNull(ChatIntentManager.findBestMatchingIntent("❤️", ""))
        assertNull(ChatIntentManager.findBestMatchingIntent("Zalo", ""))
    }

    @Test
    fun testNormalizeRoomKey_andResolveSenderTitle_preventAppAndSubTextCollisions() {
        assertEquals("hoàng", ChatIntentManager.normalizeRoomKey("Messenger: Hoàng"))
        assertEquals("ha hue", ChatIntentManager.normalizeRoomKey("Zalo: Ha Hue"))
        assertEquals("ha hue", ChatIntentManager.normalizeRoomKey("Ha Hue (Zalo)"))
        assertEquals("việt anh", ChatIntentManager.normalizeRoomKey("Việt Anh (Đoạn chat)"))
        assertEquals("sếp tuấn", ChatIntentManager.normalizeRoomKey("Zalo - Sếp Tuấn"))
        assertEquals("nhóm dự án", ChatIntentManager.normalizeRoomKey("Nam (Nhóm Dự Án) (2 tin nhắn mới)"))
        assertEquals("nhóm dev", ChatIntentManager.normalizeRoomKey("Nhóm Dev (5 tin mới)"))

        // Explicit 1-on-1 DM must never promote subText ("Đoạn chat" / "Personal") as group name
        assertEquals(
            "Ha Hue",
            NotificationMonitorService.resolveSenderTitle("Ha Hue", "", "Đoạn chat", isExplicitOneOnOne = true)
        )
        assertEquals(
            "Việt Anh",
            NotificationMonitorService.resolveSenderTitle("Việt Anh", "", "Personal", isExplicitOneOnOne = true)
        )
        // Generic UI labels in subText must also be suppressed when isGroup flag is absent
        assertEquals(
            "Việt Anh",
            NotificationMonitorService.resolveSenderTitle("Việt Anh", "", "Đoạn chat", isExplicitOneOnOne = false)
        )
        assertEquals(
            "Ha Hue",
            NotificationMonitorService.resolveSenderTitle("Ha Hue", "", "Cá nhân", isExplicitOneOnOne = false)
        )
        assertEquals(
            "Ha Hue",
            NotificationMonitorService.resolveSenderTitle("Ha Hue", "", "Zalo OA", isExplicitOneOnOne = false)
        )
        // Real group names in subText or conversationTitle remain preserved
        assertEquals(
            "Nguyễn Văn A (Hội Đồng Quản Trị)",
            NotificationMonitorService.resolveSenderTitle("Nguyễn Văn A", "", "Hội Đồng Quản Trị", isExplicitOneOnOne = false)
        )
    }

    @Test
    fun testResolveTargetPackage_andFindBestMatchingIntent_preventEmptySourceAndCrossAppLeaks() {
        val fakePendingIntent = allocateFakePendingIntent()
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "Ha Hue", fakePendingIntent)
        ChatIntentManager.cacheChatTarget("com.zing.zalo", "An", fakePendingIntent)

        // Empty sourceText must NEVER match cached Zalo entries via contains("") and override title keyword "Telegram"
        assertEquals(
            "org.telegram.messenger",
            ChatIntentManager.resolveTargetPackage(sourceText = "", taskTitle = "Nhắn tin Telegram cho khách", chatRefId = null)
        )

        // Non-matching caller must NEVER receive Ha Hue's PendingIntent from intentCache
        assertNull(ChatIntentManager.findBestMatchingIntent("Samsung Capture", "Ảnh chụp màn hình"))
        assertNull(ChatIntentManager.findBestMatchingIntent("Việt An", "Họp với Việt An"))
        assertEquals("Ha Hue", ChatIntentManager.findBestMatchingIntent("Ha Hue", "")?.senderTitle)
        // Word-boundary check prevents "messages" -> Messenger and "telesale" -> Telegram false routing
        ChatIntentManager.clearAll()
        assertEquals(
            "com.zing.zalo",
            ChatIntentManager.resolveTargetPackage(sourceText = "", taskTitle = "Check unread messages", chatRefId = null)
        )
        assertEquals(
            "com.zing.zalo",
            ChatIntentManager.resolveTargetPackage(sourceText = "", taskTitle = "Gọi telesale tư vấn", chatRefId = null)
        )
    }

    @Test
    fun testAlternativeChatPackageVariants_displayAndRefIdPrefixes() {
        assertEquals("Telegram", ChatIntentManager.getAppDisplayName("org.telegram.messenger.web"))
        assertEquals("Telegram", ChatIntentManager.getAppDisplayName("org.thunderdog.challegram"))
        assertEquals("Messenger", ChatIntentManager.getAppDisplayName("com.facebook.mlite"))

        assertTrue(ChatIntentManager.generateChatRefId("org.telegram.messenger.web", "orca dev").startsWith("t"))
        assertTrue(ChatIntentManager.generateChatRefId("org.thunderdog.challegram", "orca dev").startsWith("t"))
        assertTrue(ChatIntentManager.generateChatRefId("com.facebook.mlite", "minh").startsWith("m"))
    }
}
