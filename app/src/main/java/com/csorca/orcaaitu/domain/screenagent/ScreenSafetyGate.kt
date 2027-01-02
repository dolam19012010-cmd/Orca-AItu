package com.csorca.orcaaitu.domain.screenagent

import java.util.Locale

data class SafetyDecision(
    val requiresConfirmation: Boolean,
    val reason: String? = null
) {
    companion object {
        val ALLOW = SafetyDecision(requiresConfirmation = false)
        fun confirm(reason: String) = SafetyDecision(requiresConfirmation = true, reason = reason)
    }
}

object ScreenSafetyGate {

    private val MUTATING_SCREEN_TOOLS = setOf("click_node", "type_text", "scroll", "tap_point", "drag", "long_press")

    private val SENSITIVE_PACKAGES = setOf(
        "com.mservice.momotransfer",
        "vn.com.vng.zalopay",
        "com.vnpay.ewallet",
        "com.bplus.vtpay",
        "com.shopee.pay",
        "com.vnpt.vnptpay",
        "com.be.cake",
        "io.lifestyle.plus",
        "vn.com.airpay",
        "vn.tnex.consumer",
        "com.VCB",
        "com.vcb",
        "com.techcombank.bb.app",
        "vn.com.techcombank.bb.app",
        "com.techcombank.mobile",
        "com.mbmobile",
        "com.vnpay.bidv",
        "com.vietinbank.ipay",
        "mobile.acb.com.vn",
        "com.tpb.mb.gprsandroid",
        "com.vnpay.vpbankonline",
        "com.vnpay.agribank3g",
        "com.sacombank.ewallet",
        "com.vn.sacombank.mpay",
        "com.vib.myvib2",
        "com.vnpay.hdbank",
        "com.shb.saigon",
        "com.vnpay.ocb",
        "vn.com.msb.smartbanking",
        "vn.com.seabank.mb1",
        "com.vnpay.eximbank",
        "com.vnpay.namabank",
        "com.lpbank.digi",
        "vn.com.lpb.lienviet24h",
        "com.shinhan.global.vn.bank",
        "uk.co.hsbc.hsbcvietnam",
        "com.pvcombank.mobile",
        "com.ncb.mobile",
        "vn.bvbank.digimi",
        "vn.com.abbank.mobile",
        "com.vietbank.digital",
        "vn.com.bacabank.mobile",
        "com.kienlongbank.plus"
    )

    private val SENSITIVE_PACKAGE_KEYWORDS = listOf(
        "mservice", "momo", "zalopay", "vnpay", "viettelpay", "viettelmoney", "shopeepay", "vnptpay",
        "vietcombank", "techcombank", "mbmobile", "bidv", "vietinbank", "tpbank", "vpbank",
        "agribank", "sacombank", "hdbank", "seabank", "eximbank", "namabank", "lpbank", "lienviet",
        "shinhan", "hsbc", "tnex", "pvcombank", "bvbank", "abbank", "vietbank", "bacabank",
        "kienlongbank", "mbanking", "smartbanking", "ebanking", "mobilebanking", "ewallet", "paypal", "payoo"
    )

    private val SENSITIVE_PACKAGE_SEGMENTS = setOf(
        "bank", "banking", "wallet", "vcb", "acb", "vib", "shb", "ocb", "msb", "tpb", "ncb"
    )

    private val SENSITIVE_APP_NAME_KEYWORDS = listOf(
        "momo", "zalopay", "zalo pay", "vnpay", "viettel money", "viettelpay", "shopeepay", "shopee pay",
        "vnpt money", "vietcombank", "vcb", "techcombank", "tcb", "mb bank", "mbbank", "bidv",
        "vietinbank", "ipay", "acb", "tpbank", "tpb", "vpbank", "agribank", "sacombank", "myvib", "vib",
        "hdbank", "shb", "ocb", "msb", "seabank", "eximbank", "nam a bank", "lpbank", "lienviet",
        "timo", "tnex", "shinhan", "hsbc", "pvcombank", "ncb", "bvbank", "abbank", "vietbank",
        "bac a bank", "kienlongbank", "ngân hàng", "ngan hang", "ví điện tử", "vi dien tu", "paypal"
    )

    private val PASSWORD_TEXT_KEYWORDS = listOf(
        "mật khẩu", "mat khau", "password", "passcode", "mã pin", "ma pin", "pin code",
        "mã otp", "ma otp", "smart otp", "smartotp", "soft otp", "cvv", "cvc",
        "mã bảo mật", "ma bao mat", "mã xác thực", "ma xac thuc",
        "mã xác nhận", "ma xac nhan", "mã giao dịch", "ma giao dich"
    )

    private val OTP_WORD_REGEX = Regex("(?<![\\p{L}\\p{N}])otp(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

    private val PASSWORD_ID_REGEX = Regex(
        "(?:password|passwd|passcode|pwd|smartotp|softotp|cvv|cvc)" +
            "|(?:(?:^|[_\\-/])(?:et|input|edit|txt|tv|field|box)?otp(?:$|[_\\-/]|input|field|box|code|edit|view))" +
            "|(?:(?:et|input|edit|user|login|enter|auth)[_\\-]?pin(?:$|[_\\-/A-Z0-9]))" +
            "|(?:(?:^|[_\\-/])pin[_\\-]?(?:code|input|field|box|edit|entry)(?:$|[_\\-/]))",
        RegexOption.IGNORE_CASE
    )

    fun evaluate(
        toolName: String,
        args: Map<String, Any?>,
        snapshot: ScreenSnapshot?
    ): SafetyDecision {
        if (toolName == "open_app") {
            val targetApp = args["app_name"]?.toString().orEmpty().trim()
            val resolvedLabel = args["resolved_label"]?.toString().orEmpty().trim()
            if (isSensitiveAppNameOrPackage(targetApp) || (resolvedLabel.isNotBlank() && isSensitiveAppNameOrPackage(resolvedLabel))) {
                val display = resolvedLabel.ifBlank { targetApp }
                return SafetyDecision.confirm("Mở ứng dụng ngân hàng/ví \"$display\" cần bạn xác nhận.")
            }
            return SafetyDecision.ALLOW
        }

        if (toolName == "open_url") {
            val url = args["url"]?.toString().orEmpty().trim()
            if (ScreenIntentHelper.isSensitiveUrl(url)) {
                return SafetyDecision.confirm("Mở liên kết ngân hàng/ví cần bạn xác nhận.")
            }
            return SafetyDecision.ALLOW
        }

        if (toolName == "open_settings") {
            return SafetyDecision.ALLOW
        }

        if (toolName !in MUTATING_SCREEN_TOOLS) {
            return SafetyDecision.ALLOW
        }

        val pkg = snapshot?.packageName.orEmpty().trim()
        if (isSensitivePackage(pkg)) {
            return SafetyDecision.confirm("Đang ở trong ứng dụng ngân hàng/ví ($pkg). Xác nhận cho phép thao tác?")
        }

        if (toolName == "click_node" || toolName == "type_text") {
            val nodeId = parseNodeId(args["id"])
            val node = if (nodeId != null) snapshot?.findNodeById(nodeId) else null
            if (node != null && isPasswordNode(node)) {
                return SafetyDecision.confirm("Thao tác chạm vào ô mật khẩu/PIN/OTP. Bạn có chắc muốn tiếp tục?")
            }
        } else if (toolName == "tap_point" || toolName == "long_press") {
            val rawX = parseNodeId(args["x"])
            val rawY = parseNodeId(args["y"])
            if (rawX != null && rawY != null && snapshot != null) {
                val pt = toCheckPoint(rawX, rawY, snapshot)
                if (pt != null && hitsPasswordPoint(pt.first, pt.second, snapshot)) {
                    return SafetyDecision.confirm("Thao tác chạm vào tọa độ ô mật khẩu/PIN/OTP. Bạn có chắc muốn tiếp tục?")
                }
            }
        } else if (toolName == "drag") {
            val rawX1 = parseNodeId(args["x1"])
            val rawY1 = parseNodeId(args["y1"])
            val rawX2 = parseNodeId(args["x2"])
            val rawY2 = parseNodeId(args["y2"])
            if (rawX1 != null && rawY1 != null && rawX2 != null && rawY2 != null && snapshot != null) {
                val p1 = toCheckPoint(rawX1, rawY1, snapshot)
                val p2 = toCheckPoint(rawX2, rawY2, snapshot)
                val hits = if (p1 != null && p2 != null) {
                    snapshot.nodes.any { node ->
                        isPasswordNode(node) &&
                            ScreenCaptureHelper.segmentIntersectsBounds(p1.first, p1.second, p2.first, p2.second, node.bounds)
                    }
                } else {
                    false
                }
                if (hits) {
                    return SafetyDecision.confirm("Thao tác kéo thả đi qua ô mật khẩu/PIN/OTP. Bạn có chắc muốn tiếp tục?")
                }
            }
        }

        return SafetyDecision.ALLOW
    }

    private fun toCheckPoint(rawX: Int, rawY: Int, snapshot: ScreenSnapshot): Pair<Int, Int>? {
        return if (snapshot.screenWidth > 0 && snapshot.screenHeight > 0) {
            val px = ScreenCaptureHelper.normalizedToPixel(rawX, snapshot.screenWidth)
            val py = ScreenCaptureHelper.normalizedToPixel(rawY, snapshot.screenHeight)
            if (px < 0 || py < 0) null else px to py
        } else {
            rawX to rawY
        }
    }

    private fun hitsPasswordPoint(x: Int, y: Int, snapshot: ScreenSnapshot): Boolean {
        return snapshot.nodes.any { node ->
            isPasswordNode(node) &&
                x in node.bounds.left..node.bounds.right &&
                y in node.bounds.top..node.bounds.bottom
        }
    }

    fun isSensitivePackage(packageName: String): Boolean {
        val raw = packageName.trim()
        if (raw.isEmpty()) return false
        if (raw in SENSITIVE_PACKAGES) return true
        val lower = raw.lowercase(Locale.ROOT)
        if (SENSITIVE_PACKAGES.any { it.equals(lower, ignoreCase = true) }) return true
        if (SENSITIVE_PACKAGE_KEYWORDS.any { lower.contains(it) }) return true
        val segments = lower.split('.', '_', '-')
        return segments.any { it in SENSITIVE_PACKAGE_SEGMENTS }
    }

    fun isSensitiveAppNameOrPackage(appNameOrPackage: String): Boolean {
        val raw = appNameOrPackage.trim()
        if (raw.isEmpty()) return false
        if (isSensitivePackage(raw)) return true
        val lower = raw.lowercase(Locale.ROOT)
        val norm = WakeWordMatcher.stripDiacritics(raw)
        return SENSITIVE_APP_NAME_KEYWORDS.any { kw ->
            val kwNorm = WakeWordMatcher.stripDiacritics(kw)
            containsWholePhrase(lower, kw) || containsWholePhrase(norm, kwNorm)
        }
    }

    fun isPasswordNode(node: ScreenUiNode): Boolean {
        if (node.isPassword) return true
        return isPasswordMetadata(
            text = node.text,
            contentDescription = node.contentDescription,
            hintText = node.hintText,
            viewIdResourceName = node.viewIdResourceName
        )
    }

    fun isPasswordMetadata(
        text: String,
        contentDescription: String,
        hintText: String,
        viewIdResourceName: String
    ): Boolean {
        val combined = "$text\n$contentDescription\n$hintText".lowercase(Locale.ROOT)
        if (combined.isNotBlank()) {
            if (PASSWORD_TEXT_KEYWORDS.any { combined.contains(it) }) return true
            if (OTP_WORD_REGEX.containsMatchIn(combined)) return true
        }
        val resId = viewIdResourceName.substringAfterLast('/')
        if (resId.isNotBlank() && PASSWORD_ID_REGEX.containsMatchIn(resId)) {
            return true
        }
        return false
    }

    private fun containsWholePhrase(text: String, phrase: String): Boolean {
        if (phrase.isBlank()) return false
        val pattern = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(phrase)}(?![\\p{L}\\p{N}])")
        return pattern.containsMatchIn(text)
    }

    private fun parseNodeId(raw: Any?): Int? = when (raw) {
        is Int -> raw
        is Long -> raw.toInt()
        is Double -> raw.toInt()
        is Number -> raw.toInt()
        is String -> raw.trim().toIntOrNull()
        else -> null
    }
}
