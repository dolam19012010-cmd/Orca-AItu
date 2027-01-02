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

/**
 * Targeted Safety Gate matching the user's explicit policy:
 * ONLY pauses for confirmation on:
 *  1) Password / PIN / OTP / CVV fields (including `hintText` and camelCase resource IDs)
 *  2) Banking apps & Vietnamese e-wallets (both foreground and resolved `open_app` targets)
 *
 * All other apps and actions execute immediately without friction.
 */
object ScreenSafetyGate {

    private val MUTATING_SCREEN_TOOLS = setOf("click_node", "type_text", "scroll", "tap_point")

    private val SENSITIVE_PACKAGES = setOf(
        // Vietnamese E-Wallets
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
        // Major Vietnamese Banks & Digital Banks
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

    // Whole-word match for "otp" avoids false positives like "hotpot"
    private val OTP_WORD_REGEX = Regex("(?<![\\p{L}\\p{N}])otp(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

    // Matches snake_case & camelCase sensitive IDs while excluding "btn_pin" / "pin_message"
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
        // 1) Opening a banking / e-wallet app requires confirmation (checks resolved package + label if provided)
        if (toolName == "open_app") {
            val targetApp = args["app_name"]?.toString().orEmpty().trim()
            val resolvedLabel = args["resolved_label"]?.toString().orEmpty().trim()
            if (isSensitiveAppNameOrPackage(targetApp) || (resolvedLabel.isNotBlank() && isSensitiveAppNameOrPackage(resolvedLabel))) {
                val display = resolvedLabel.ifBlank { targetApp }
                return SafetyDecision.confirm("Mở ứng dụng ngân hàng/ví \"$display\" cần bạn xác nhận.")
            }
            return SafetyDecision.ALLOW
        }

        if (toolName !in MUTATING_SCREEN_TOOLS) {
            return SafetyDecision.ALLOW
        }

        // 2) Active screen belongs to a banking or e-wallet app
        val pkg = snapshot?.packageName.orEmpty().trim()
        if (isSensitivePackage(pkg)) {
            return SafetyDecision.confirm("Đang ở trong ứng dụng ngân hàng/ví ($pkg). Xác nhận cho phép thao tác?")
        }

        // 3) Target node is a password / PIN / OTP / CVV field
        if (toolName == "click_node" || toolName == "type_text") {
            val nodeId = parseNodeId(args["id"])
            val node = if (nodeId != null) snapshot?.findNodeById(nodeId) else null
            if (node != null && isPasswordNode(node)) {
                return SafetyDecision.confirm("Thao tác chạm vào ô mật khẩu/PIN/OTP. Bạn có chắc muốn tiếp tục?")
            }
        } else if (toolName == "tap_point") {
            val x = parseNodeId(args["x"])
            val y = parseNodeId(args["y"])
            if (x != null && y != null && snapshot != null) {
                val hitsPassword = snapshot.nodes.any { node ->
                    isPasswordNode(node) &&
                        x in node.bounds.left..node.bounds.right &&
                        y in node.bounds.top..node.bounds.bottom
                }
                if (hitsPassword) {
                    return SafetyDecision.confirm("Thao tác chạm vào tọa độ ô mật khẩu/PIN/OTP. Bạn có chắc muốn tiếp tục?")
                }
            }
        }

        return SafetyDecision.ALLOW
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
