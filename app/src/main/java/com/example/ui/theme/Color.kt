package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Pure Black OLED Kai Palette
val OledPureBlack = Color(0xFF000000)
val OledGlassSurface = Color(0xFF0A0C12)
val OledGlassVariant = Color(0xFF121622)
val OledGlassBright = Color(0xFF1C2234)
val OledBorder = Color(0xFF232A3B)

// Kai Glass Midnight Palette (Stremio-Kai inspired violet-black glass)
val MidnightGlassBg = Color(0xFF05050D)
val MidnightGlassSurface = Color(0xFF0E0F1D)
val MidnightGlassVariant = Color(0xFF17192E)
val MidnightGlassBright = Color(0xFF232645)
val MidnightBorder = Color(0xFF2D3158)

// Cinema Obsidian Palette
val ObsidianBackground = Color(0xFF0B0E14)
val SlateSurface = Color(0xFF141923)
val SlateSurfaceVariant = Color(0xFF1C2333)
val SlateSurfaceBright = Color(0xFF252E42)

val CinemaCyan = Color(0xFF38BDF8)
val CinemaCyanDark = Color(0xFF0284C7)
val CinemaCyanContainer = Color(0xFF0C4A6E)

val BroadcastAmber = Color(0xFFF59E0B)
val BroadcastAmberContainer = Color(0xFF78350F)

val EmeraldSuccess = Color(0xFF10B981)
val CrimsonError = Color(0xFFEF4444)
val CrimsonContainer = Color(0xFF7F1D1D)

val CloudWhite = Color(0xFFF8FAFC)
val MutedSlate = Color(0xFF94A3B8)
val SubtleBorder = Color(0xFF2D3748)

// Modern Flat Live TV Guide Palette (TiviMate-inspired)
val TiviGuideCanvas = Color(0xFF0A0D12)
val TiviSidebarSurface = Color(0xFF0E1219)
val TiviCellSurface = Color(0xFF191F29)
val TiviCellActiveSurface = Color(0xFF2A3241)
val TiviCellFocusedSurface = Color(0xFF343F52)
val TiviDivider = Color(0xFF1E2532)
val TiviAccentBlue = Color(0xFF6EA8FE)
val TiviWhiteFocus = Color(0xFFF3F6FA)
val TiviFocusInk = Color(0xFF0B0E14)
val TiviMutedText = Color(0xFF8B95A7)

// Minimalist Obsidian Profile Picker Palette
val ProfilePickerEdgeObsidian = Color(0xFF080C12)
val ProfilePickerCenterMidnight = Color(0xFF111B2E)
val ProfilePickerFocusRing = Color(0xFFE0F2FE)
val ProfilePickerCyanGlow = Color(0xFF22D3EE)
val ProfilePickerCyanTealTop = Color(0xFF22D3EE)
val ProfilePickerCyanTealBottom = Color(0xFF0E7490)
val ProfilePickerSkyTop = Color(0xFF38BDF8)
val ProfilePickerSapphireBottom = Color(0xFF1D4ED8)
val ProfilePickerDarkNavyGlyph = Color(0xFF0B2545)
val ProfilePickerVioletTop = Color(0xFFC084FC)
val ProfilePickerMagentaBottom = Color(0xFF7E22CE)
val ProfilePickerDarkPurpleGlyph = Color(0xFF3B0764)
val ProfilePickerKidsAmberText = Color(0xFFFBBF24)
val ProfilePickerBrandTop = Color(0xFF67E8F9)
val ProfilePickerBrandBottom = Color(0xFF0284C7)

// Unified Minimalist Obsidian Home Palette
val HomeObsidianCanvas = ProfilePickerEdgeObsidian
val HomeFeaturedPillText = Color(0xFF67E8F9)
val HomeMetadataText = Color(0xFFCBD5E1)
val HomeFrostedButtonText = Color(0xFFE2E8F0)

val ProfilePalette = listOf(
    "#22D3EE",
    "#38BDF8",
    "#C084FC",
    "#F59E0B",
    "#10B981",
    "#F43F5E"
)

fun parseHexColor(hex: String, fallback: Color = CinemaCyan): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        val value = when (clean.length) {
            6 -> 0xFF000000L or clean.toLong(16)
            8 -> clean.toLong(16)
            else -> return fallback
        }
        Color(value)
    } catch (_: Exception) {
        fallback
    }
}
