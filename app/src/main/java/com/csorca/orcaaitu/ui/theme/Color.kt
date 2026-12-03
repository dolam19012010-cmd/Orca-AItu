package com.csorca.orcaaitu.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

val PrimaryWhite = Color(0xFFFFFFFF)
val PrimaryBlack = Color(0xFF000000)

val PrimaryIndigo: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.primary

val PrimaryIndigoDark: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.surfaceVariant

val PrimaryIndigoLight: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.accent

val AccentCyan: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.accent

val AccentEmerald: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.emerald

val AccentRose: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.rose

val AccentAmber: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.amber

val BackgroundDark: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.background

val SurfaceDark: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.surface

val SurfaceVariantDark: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.surfaceVariant

val GlassSurfaceDark: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.glassSurface

val GlassSurfaceCard: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.glassSurfaceCard

val GlassSurfaceInner: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.glassSurfaceInner

val GlassBorder: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.glassBorder

val GlassBorderSubtle: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.glassBorderSubtle

val GlassBorderHighlight: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.glassBorderHighlight

val TextPrimaryDark: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.textPrimary

val TextSecondaryDark: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.textSecondary

val TextMutedDark: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.textMuted

val CardBorder: Color
    @Composable @ReadOnlyComposable get() = LocalAituColors.current.cardBorder
