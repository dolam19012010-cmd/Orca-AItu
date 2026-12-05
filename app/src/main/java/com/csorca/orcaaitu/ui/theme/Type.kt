package com.csorca.orcaaitu.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.R

val Vt323FontFamily: FontFamily = FontFamily(
    Font(resId = R.font.vt323_regular, weight = FontWeight.Normal),
    Font(resId = R.font.vt323_regular, weight = FontWeight.Medium),
    Font(resId = R.font.vt323_regular, weight = FontWeight.SemiBold),
    Font(resId = R.font.vt323_regular, weight = FontWeight.Bold)
)

val Typography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val PixelNatureTypography = Typography(
    displayLarge = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Normal, fontSize = 58.sp, lineHeight = 64.sp),
    displayMedium = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Normal, fontSize = 46.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Normal, fontSize = 38.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Medium, fontSize = 19.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Normal, fontSize = 18.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Vt323FontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp)
)
