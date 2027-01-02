package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkydiveFastPathTest {

    private val resolver: (String) -> ResolvedAppTarget? = { q ->
        when (q) {
            "zalo" -> ResolvedAppTarget("com.zing.zalo", "Zalo")
            "youtube" -> ResolvedAppTarget("com.google.android.youtube", "YouTube")
            "facebook" -> ResolvedAppTarget("com.facebook.katana", "Facebook")
            "momo" -> ResolvedAppTarget("com.mservice.momotransfer", "MoMo")
            "google maps" -> ResolvedAppTarget("com.google.android.apps.maps", "Google Maps")
            "messenger" -> ResolvedAppTarget("com.facebook.orca", "Messenger")
            else -> null
        }
    }

    @Test
    fun matchesClearSingleStepCommandsAndSttAliases() {
        assertTrue(SkydiveFastPath.match("Quay lại đi", resolver) is FastPathAction.PressBack)
        assertTrue(SkydiveFastPath.match("trở lại giúp mình nhé", resolver) is FastPathAction.PressBack)
        assertTrue(SkydiveFastPath.match("về màn hình chính", resolver) is FastPathAction.PressHome)
        assertTrue(SkydiveFastPath.match("Tắt Orca đi nhé", resolver) is FastPathAction.StopSkydive)
        assertTrue(SkydiveFastPath.match("thôi nghỉ đi cảm ơn Orca", resolver) is FastPathAction.StopSkydive)
        assertTrue(SkydiveFastPath.match("tắt ỏ ca", resolver) is FastPathAction.StopSkydive)

        val wifi = SkydiveFastPath.match("Mở cài đặt Wi-Fi giúp mình", resolver)
        assertTrue(wifi is FastPathAction.OpenSettings)
        assertEquals("wi fi", (wifi as FastPathAction.OpenSettings).section)

        val notif = SkydiveFastPath.match("mở cài đặt thông báo", resolver)
        assertTrue(notif is FastPathAction.OpenSettings)
        assertEquals("thong bao", (notif as FastPathAction.OpenSettings).section)

        val sec = SkydiveFastPath.match("mở cài đặt bảo mật", resolver)
        assertTrue(sec is FastPathAction.OpenSettings)
        assertEquals("bao mat", (sec as FastPathAction.OpenSettings).section)

        val zalo = SkydiveFastPath.match("mở da lô", resolver)
        assertTrue(zalo is FastPathAction.OpenApp)
        assertEquals("com.zing.zalo", (zalo as FastPathAction.OpenApp).target.packageName)

        val yt = SkydiveFastPath.match("mở du túp nhé", resolver)
        assertTrue(yt is FastPathAction.OpenApp)
        assertEquals("com.google.android.youtube", (yt as FastPathAction.OpenApp).target.packageName)

        val maps = SkydiveFastPath.match("mở gu gồ map", resolver)
        assertTrue(maps is FastPathAction.OpenApp)
        assertEquals("com.google.android.apps.maps", (maps as FastPathAction.OpenApp).target.packageName)

        val mess = SkydiveFastPath.match("mở me sen gờ", resolver)
        assertTrue(mess is FastPathAction.OpenApp)
        assertEquals("com.facebook.orca", (mess as FastPathAction.OpenApp).target.packageName)
    }

    @Test
    fun rejectsMultiStepDeviceToggleAndAmbiguousCommands() {
        val mustBeNull = listOf(
            "mở Zalo nhắn cho Mẹ",
            "mở cài đặt wifi rồi tắt đi",
            "bật wifi lên",
            "tắt wifi đi",
            "tắt bluetooth",
            "tắt thông báo Zalo đi",
            "tắt đi",
            "thôi tắt đi",
            "vào cài đặt pin xem còn bao nhiêu phần trăm",
            "mở YouTube tìm bài Sơn Tùng",
            "mở ứng dụng không tồn tại",
            "dừng video này lại"
        )
        for (cmd in mustBeNull) {
            assertNull("Expected null for '$cmd'", SkydiveFastPath.match(cmd, resolver))
        }
    }
}
