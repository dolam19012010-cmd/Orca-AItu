package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenSafetyGateTest {

    private fun node(
        id: Int,
        text: String = "",
        desc: String = "",
        hint: String = "",
        resId: String = "",
        isPassword: Boolean = false
    ) = ScreenUiNode(
        id = id,
        className = "android.widget.EditText",
        text = text,
        contentDescription = desc,
        hintText = hint,
        viewIdResourceName = resId,
        bounds = ScreenBounds(0, 0, 500, 100),
        isClickable = true,
        isEditable = true,
        isPassword = isPassword
    )

    @Test
    fun blocksPasswordFlagAndSensitiveFieldLabels() {
        val snapshot = ScreenSnapshot(
            packageName = "com.example.chat",
            nodes = listOf(
                node(1, text = "secret", isPassword = true),
                node(2, text = "Nhập mã OTP xác thực"),
                node(3, resId = "com.example.chat:id/et_pin_code"),
                node(4, text = "Tìm kiếm bạn bè"),
                node(5, hint = "Nhập mã xác thực OTP"),
                node(6, resId = "com.example.app:id/etPassword"),
                node(7, resId = "com.example.app:id/userPin"),
                node(8, text = "Đặt bàn ăn hotpot tối nay"),
                node(9, resId = "com.example.chat:id/btn_pin_message")
            )
        )

        assertTrue(ScreenSafetyGate.evaluate("type_text", mapOf("id" to 1, "text" to "1234"), snapshot).requiresConfirmation)
        assertTrue(ScreenSafetyGate.evaluate("click_node", mapOf("id" to 2), snapshot).requiresConfirmation)
        assertTrue(ScreenSafetyGate.evaluate("type_text", mapOf("id" to 3, "text" to "9999"), snapshot).requiresConfirmation)
        assertFalse(ScreenSafetyGate.evaluate("type_text", mapOf("id" to 4, "text" to "Minh"), snapshot).requiresConfirmation)
        assertTrue(ScreenSafetyGate.evaluate("type_text", mapOf("id" to 5, "text" to "123456"), snapshot).requiresConfirmation)
        assertTrue(ScreenSafetyGate.evaluate("type_text", mapOf("id" to 6, "text" to "pw"), snapshot).requiresConfirmation)
        assertTrue(ScreenSafetyGate.evaluate("type_text", mapOf("id" to 7, "text" to "1234"), snapshot).requiresConfirmation)
        assertFalse("hotpot must NOT false-positive on otp", ScreenSafetyGate.evaluate("click_node", mapOf("id" to 8), snapshot).requiresConfirmation)
        assertFalse("btn_pin_message must NOT false-positive on pin", ScreenSafetyGate.evaluate("click_node", mapOf("id" to 9), snapshot).requiresConfirmation)
    }

    @Test
    fun doesNotFalsePositiveOnEnglishLearningCakeApp() {
        val snap = ScreenSnapshot(packageName = "me.mycake", nodes = listOf(node(1, text = "Học từ vựng")))
        assertFalse(ScreenSafetyGate.evaluate("click_node", mapOf("id" to 1), snap).requiresConfirmation)
        assertFalse(ScreenSafetyGate.evaluate("open_app", mapOf("app_name" to "me.mycake", "resolved_label" to "Cake"), snap).requiresConfirmation)
    }

    @Test
    fun blocksBankingAndVietnameseEWalletAppsInForeground() {
        val bankPackages = listOf(
            "com.mservice.momotransfer",
            "vn.com.vng.zalopay",
            "com.VCB",
            "com.mbmobile",
            "com.vnpay.bidv",
            "com.techcombank.mobile",
            "com.vietinbank.ipay",
            "com.tpb.mb.gprsandroid",
            "com.shopee.pay",
            "com.bplus.vtpay"
        )
        for (pkg in bankPackages) {
            val snap = ScreenSnapshot(packageName = pkg, nodes = listOf(node(1, text = "Xác nhận")))
            assertTrue("Expected block on foreground pkg=$pkg", ScreenSafetyGate.evaluate("click_node", mapOf("id" to 1), snap).requiresConfirmation)
            assertTrue("Expected block on scroll pkg=$pkg", ScreenSafetyGate.evaluate("scroll", mapOf("direction" to "DOWN"), snap).requiresConfirmation)
            assertFalse("press_back should stay allowed on $pkg", ScreenSafetyGate.evaluate("press_back", emptyMap(), snap).requiresConfirmation)
            assertFalse("press_home should stay allowed on $pkg", ScreenSafetyGate.evaluate("press_home", emptyMap(), snap).requiresConfirmation)
        }
    }

    @Test
    fun blocksOpenAppForBanksAndEWallets() {
        val snap = ScreenSnapshot(packageName = "com.android.launcher3", nodes = emptyList())
        for (name in listOf("MoMo", "ZaloPay", "Vietcombank", "Techcombank", "MB Bank", "ShopeePay", "Ví điện tử VNPay")) {
            assertTrue("Expected confirm when opening '$name'", ScreenSafetyGate.evaluate("open_app", mapOf("app_name" to name), snap).requiresConfirmation)
        }
    }

    @Test
    fun allowsNormalEverydayAppsWithoutFriction() {
        val normalApps = listOf(
            "com.zing.zalo" to "Zalo",
            "com.facebook.orca" to "Messenger",
            "org.telegram.messenger" to "Telegram",
            "com.android.settings" to "Cài đặt",
            "com.android.chrome" to "Chrome",
            "com.google.android.youtube" to "YouTube"
        )
        for ((pkg, label) in normalApps) {
            val snap = ScreenSnapshot(packageName = pkg, nodes = listOf(node(1, text = "Tin nhắn")))
            assertFalse("Should allow click in $pkg", ScreenSafetyGate.evaluate("click_node", mapOf("id" to 1), snap).requiresConfirmation)
            assertFalse("Should allow open_app($label)", ScreenSafetyGate.evaluate("open_app", mapOf("app_name" to label), snap).requiresConfirmation)
        }
    }

    @Test
    fun blocksTapPointOnBankingAppAndInsidePasswordBounds() {
        val bankSnap = ScreenSnapshot(packageName = "com.mservice.momotransfer", nodes = emptyList())
        assertTrue(ScreenSafetyGate.evaluate("tap_point", mapOf("x" to 100, "y" to 200), bankSnap).requiresConfirmation)

        val pwdSnap = ScreenSnapshot(
            packageName = "com.example.auth",
            nodes = listOf(
                ScreenUiNode(
                    id = 1,
                    className = "android.widget.EditText",
                    bounds = ScreenBounds(100, 300, 600, 420),
                    isEditable = true,
                    isPassword = true
                )
            )
        )
        assertTrue(ScreenSafetyGate.evaluate("tap_point", mapOf("x" to 350, "y" to 360), pwdSnap).requiresConfirmation)
        assertFalse(ScreenSafetyGate.evaluate("tap_point", mapOf("x" to 50, "y" to 50), pwdSnap).requiresConfirmation)
    }

    @Test
    fun guardsSensitiveOpenUrlAndAllowsNormalUrlAndSettings() {
        val snap = ScreenSnapshot(packageName = "com.android.launcher3", nodes = emptyList())
        assertTrue(
            ScreenSafetyGate.evaluate("open_url", mapOf("url" to "https://vietcombank.com.vn/ibanking"), snap).requiresConfirmation
        )
        assertTrue(
            ScreenSafetyGate.evaluate("open_url", mapOf("url" to "https://momo.vn/chuyen-tien"), snap).requiresConfirmation
        )
        assertFalse(
            ScreenSafetyGate.evaluate("open_url", mapOf("url" to "https://www.youtube.com"), snap).requiresConfirmation
        )
        assertFalse(
            ScreenSafetyGate.evaluate("open_settings", mapOf("section" to "wifi"), snap).requiresConfirmation
        )
    }

    @Test
    fun guardsNormalizedCoordinatesForTapLongPressAndDragAcrossPasswordField() {
        val snap = ScreenSnapshot(
            packageName = "com.example.auth",
            screenWidth = 1080,
            screenHeight = 2400,
            nodes = listOf(
                ScreenUiNode(
                    id = 1,
                    className = "android.widget.EditText",
                    bounds = ScreenBounds(100, 1000, 980, 1400),
                    isEditable = true,
                    isPassword = true
                )
            )
        )
        assertTrue(ScreenSafetyGate.evaluate("tap_point", mapOf("x" to 500, "y" to 500), snap).requiresConfirmation)
        assertFalse(ScreenSafetyGate.evaluate("tap_point", mapOf("x" to 500, "y" to 100), snap).requiresConfirmation)
        assertTrue(ScreenSafetyGate.evaluate("long_press", mapOf("x" to 500, "y" to 500), snap).requiresConfirmation)
        assertTrue(
            ScreenSafetyGate.evaluate("drag", mapOf("x1" to 500, "y1" to 100, "x2" to 500, "y2" to 900), snap).requiresConfirmation
        )
        val narrowPwdSnap = ScreenSnapshot(
            packageName = "com.example.auth",
            screenWidth = 1080,
            screenHeight = 2400,
            nodes = listOf(
                ScreenUiNode(
                    id = 1,
                    className = "android.widget.EditText",
                    bounds = ScreenBounds(100, 660, 980, 780),
                    isEditable = true,
                    isPassword = true
                )
            )
        )
        assertTrue(
            "Drag crossing narrow password box between start/mid/end must be blocked",
            ScreenSafetyGate.evaluate("drag", mapOf("x1" to 500, "y1" to 100, "x2" to 500, "y2" to 900), narrowPwdSnap).requiresConfirmation
        )
        assertFalse(
            ScreenSafetyGate.evaluate("drag", mapOf("x1" to 100, "y1" to 100, "x2" to 900, "y2" to 100), snap).requiresConfirmation
        )
        val bankSnap = ScreenSnapshot(packageName = "com.mservice.momotransfer", screenWidth = 1080, screenHeight = 2400, nodes = emptyList())
        assertTrue(
            ScreenSafetyGate.evaluate("drag", mapOf("x1" to 100, "y1" to 100, "x2" to 900, "y2" to 100), bankSnap).requiresConfirmation
        )
        assertTrue(
            ScreenSafetyGate.evaluate("long_press", mapOf("x" to 200, "y" to 200), bankSnap).requiresConfirmation
        )
    }
}
