package ai.skydive.agent.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

object WingedVisorTokens {
    // Core Logo Brand DNA
    val MidnightSapphire = Color(0xFF0F1D3D)   // Squircle architectural base
    val DeepCockpit = Color(0xFF0B152E)        // Mid-stage sapphire depth
    val RoyalCobalt = Color(0xFF2563EB)        // Primary brand action & top squircle glow
    val ElectricCobalt = Color(0xFF3B82F6)     // Active borders & focus highlights
    val FrostedSkyCyan = Color(0xFF38BDF8)     // Winged glass refraction & visor pill optics
    val SpecularIceRim = Color(0xFFBAE6FD)     // 1dp top-lit glass rim highlight
    val ObsidianVisor = Color(0xFF070B14)      // Visor capsule & true AMOLED dark canvas
    val PearlRibbon = Color(0xFFFFFFFF)        // Outer wing crest & elevated light surface

    // Light / White Mode Surfaces (Crisp Pearl-Frost, 16.4:1 AAA Ink Contrast)
    val LightCanvas = Color(0xFFF4F7FC)
    val LightCard = Color(0xFFFFFFFF)
    val LightElevatedChip = Color(0xFFEDF2FA)
    val LightSubtleBorder = Color(0xFFE1E8F5)
    val LightPrimaryInk = Color(0xFF0A1224)
    val LightSecondaryInk = Color(0xFF475569)
    val LightMutedInk = Color(0xFF64748B)

    // Dark / Obsidian-Sapphire Mode Surfaces
    val DarkCanvas = Color(0xFF070B14)
    val DarkCard = Color(0xFF0D1526)
    val DarkElevatedChip = Color(0xFF13203B)
    val DarkSubtleBorder = Color(0xFF1E2F52)
    val DarkPrimaryInk = Color(0xFFF8FAFC)
    val DarkSecondaryInk = Color(0xFF94A3B8)

    // 11-State Semantic JARVIS Voice & Safety Accents
    val ListeningEmerald = Color(0xFF10B981)
    val ListeningAqua = Color(0xFF34D399)
    val SpeakingSkyCyan = Color(0xFF38BDF8)
    val ThinkingIris = Color(0xFF818CF8)
    val ExecutingCobalt = Color(0xFF60A5FA)
    val HumanGateAmber = Color(0xFFF59E0B)
    val AlertCoral = Color(0xFFEF4444)
}

val WingedVisorPaletteSpec = SkydivePaletteSpec(
    id = "winged_visor",
    label = "Winged Visor",
    swatchHex = 0xFF2563EB,
    glassTopRgb = Triple(15, 29, 61),
    glassMidRgb = Triple(11, 21, 46),
    glassBotRgb = Triple(7, 11, 20),
    glassRimAccentRgb = Triple(186, 230, 253),
    light = lightColorScheme(
        primary = WingedVisorTokens.RoyalCobalt,
        onPrimary = WingedVisorTokens.PearlRibbon,
        primaryContainer = Color(0xFFDBEAFE),
        onPrimaryContainer = WingedVisorTokens.MidnightSapphire,
        secondary = Color(0xFF0284C7),
        onSecondary = WingedVisorTokens.PearlRibbon,
        tertiary = WingedVisorTokens.ListeningEmerald,
        background = WingedVisorTokens.LightCanvas,
        onBackground = WingedVisorTokens.LightPrimaryInk,
        surface = WingedVisorTokens.LightCard,
        onSurface = WingedVisorTokens.LightPrimaryInk,
        surfaceVariant = WingedVisorTokens.LightElevatedChip,
        onSurfaceVariant = WingedVisorTokens.LightSecondaryInk,
        outline = WingedVisorTokens.LightSubtleBorder,
        error = Color(0xFFDC2626)
    ),
    dark = darkColorScheme(
        primary = WingedVisorTokens.FrostedSkyCyan,
        onPrimary = WingedVisorTokens.ObsidianVisor,
        primaryContainer = WingedVisorTokens.MidnightSapphire,
        onPrimaryContainer = Color(0xFFE0F2FE),
        secondary = WingedVisorTokens.ExecutingCobalt,
        onSecondary = WingedVisorTokens.ObsidianVisor,
        tertiary = WingedVisorTokens.ListeningAqua,
        background = WingedVisorTokens.DarkCanvas,
        onBackground = WingedVisorTokens.DarkPrimaryInk,
        surface = WingedVisorTokens.DarkCard,
        onSurface = WingedVisorTokens.DarkPrimaryInk,
        surfaceVariant = WingedVisorTokens.DarkElevatedChip,
        onSurfaceVariant = WingedVisorTokens.DarkSecondaryInk,
        outline = WingedVisorTokens.DarkSubtleBorder,
        error = Color(0xFFF87171)
    )
)
