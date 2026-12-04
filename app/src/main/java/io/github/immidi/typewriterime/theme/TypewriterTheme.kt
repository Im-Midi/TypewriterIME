package io.github.immidi.typewriterime.theme

import android.content.Context
import android.content.res.Configuration
import io.github.immidi.typewriterime.prefs.ThemeMode

/**
 * Dual Industrial Colorways inspired by Braun / Olivetti Lettera (Day) and Leica Matte Black-Gold (Night).
 */
data class TypewriterPalette(
    val isDark: Boolean,
    val chassisTop: Int,
    val chassisMid: Int,
    val chassisBottom: Int,
    val chassisTopHighlight: Int,
    val candidateText: Int,
    val candidateMuted: Int,
    val candidatePillBg: Int,
    val candidatePillText: Int,
    val dividerColor: Int,
    val iconStroke: Int,
    // Top machined typebar slots
    val slotOuterBevel: Int,
    val slotCavityTop: Int,
    val slotCavityBottom: Int,
    val slotGlintColor: Int,
    // Brushed metallic rods & carriage brackets
    val rodDarkEdge: Int,
    val rodHighlight: Int,
    val rodMidSteel: Int,
    val rodShadowEdge: Int,
    val rodCastShadow: Int,
    // Keycap metallic bezel
    val bezelOuterHairline: Int,
    val bezelLight: Int,
    val bezelMid: Int,
    val bezelDark: Int,
    val bezelInnerLip: Int,
    // Porcelain keycap face
    val keyFaceTopLeft: Int,
    val keyFaceCenter: Int,
    val keyFaceBottomRight: Int,
    val keyFacePressedTop: Int,
    val keyFacePressedCenter: Int,
    val keyLegend: Int,
    val keyLegendPressed: Int,
    val keyHintText: Int,
    // Signature Accent Backspace (Braun/Olivetti Red in Day, Leica Amber-Crimson in Night)
    val accentFaceTop: Int,
    val accentFaceBottom: Int,
    val accentFacePressed: Int,
    val accentIcon: Int,
    // Shadows & Shift LED
    val keyDropShadow: Int,
    val keyPressedShadow: Int,
    val capsLedActive: Int,
    // Drawer & Sticky-Note Clipboard
    val drawerCardBg: Int,
    val drawerChipBg: Int,
    val drawerChipActiveBg: Int,
    val drawerChipActiveText: Int,
    val stickyNoteBg: Int,
    val stickyNoteBorder: Int,
    val stickyNoteText: Int
)

object TypewriterTheme {

    val OlivettiDay = TypewriterPalette(
        isDark = false,
        chassisTop = 0xFFE1E5EC.toInt(),
        chassisMid = 0xFFDCDEE5.toInt(),
        chassisBottom = 0xFFD9DDE4.toInt(),
        chassisTopHighlight = 0xFFF4F6FA.toInt(),
        candidateText = 0xFF2E323A.toInt(),
        candidateMuted = 0xFF6B717C.toInt(),
        candidatePillBg = 0xFFCFD4DE.toInt(),
        candidatePillText = 0xFF1E2229.toInt(),
        dividerColor = 0xFFC1C6D0.toInt(),
        iconStroke = 0xFF22262D.toInt(),
        slotOuterBevel = 0xFFECEFF5.toInt(),
        slotCavityTop = 0xFF0E1014.toInt(),
        slotCavityBottom = 0xFF2B3038.toInt(),
        slotGlintColor = 0xFFF7FAFF.toInt(),
        rodDarkEdge = 0xFF3E434B.toInt(),
        rodHighlight = 0xFFE8ECF2.toInt(),
        rodMidSteel = 0xFF838A96.toInt(),
        rodShadowEdge = 0xFF2B2F36.toInt(),
        rodCastShadow = 0x4D171C26.toInt(),
        bezelOuterHairline = 0xFF5D6470.toInt(),
        bezelLight = 0xFFF7F9FC.toInt(),
        bezelMid = 0xFFB8BFC9.toInt(),
        bezelDark = 0xFF777E8A.toInt(),
        bezelInnerLip = 0xFF7B828E.toInt(),
        keyFaceTopLeft = 0xFFECEDF1.toInt(),
        keyFaceCenter = 0xFFF6F7FA.toInt(),
        keyFaceBottomRight = 0xFFFFFFFF.toInt(),
        keyFacePressedTop = 0xFFBFC6D0.toInt(),
        keyFacePressedCenter = 0xFFCCD2DC.toInt(),
        keyLegend = 0xFF21242A.toInt(),
        keyLegendPressed = 0xFF2F343D.toInt(),
        keyHintText = 0xFF8C939F.toInt(),
        accentFaceTop = 0xFFE3332E.toInt(),
        accentFaceBottom = 0xFFC5211D.toInt(),
        accentFacePressed = 0xFFA21A16.toInt(),
        accentIcon = 0xFF211010.toInt(),
        keyDropShadow = 0x5C151B26.toInt(),
        keyPressedShadow = 0x7010141C.toInt(),
        capsLedActive = 0xFFE0312B.toInt(),
        drawerCardBg = 0xFFEAEEF4.toInt(),
        drawerChipBg = 0xFFD9DFE8.toInt(),
        drawerChipActiveBg = 0xFF252931.toInt(),
        drawerChipActiveText = 0xFFF7F9FC.toInt(),
        stickyNoteBg = 0xFFF9F4E3.toInt(),
        stickyNoteBorder = 0xFFD8CEB2.toInt(),
        stickyNoteText = 0xFF2A261E.toInt()
    )

    /**
     * Exact colorway from HX-y92AXEAAMjJb.jpg & Video 1:
     * Cool silver-white matte chassis + charcoal-black circular keycaps + brushed gunmetal rims + wine-red backspace!
     */
    val RemingtonNoir = TypewriterPalette(
        isDark = false,
        chassisTop = 0xFFE5E7EC.toInt(),
        chassisMid = 0xFFE0E3E8.toInt(),
        chassisBottom = 0xFFDCDFE5.toInt(),
        chassisTopHighlight = 0xFFF7F8FA.toInt(),
        candidateText = 0xFF2B2F36.toInt(),
        candidateMuted = 0xFF6B717C.toInt(),
        candidatePillBg = 0xFFD1D5DE.toInt(),
        candidatePillText = 0xFF1A1D23.toInt(),
        dividerColor = 0xFFC5C9D2.toInt(),
        iconStroke = 0xFF1F2329.toInt(),
        slotOuterBevel = 0xFFEEEFF3.toInt(),
        slotCavityTop = 0xFF0C0E12.toInt(),
        slotCavityBottom = 0xFF292D35.toInt(),
        slotGlintColor = 0xFFFFFFFF.toInt(),
        rodDarkEdge = 0xFF2E3239.toInt(),
        rodHighlight = 0xFFE4E8EE.toInt(),
        rodMidSteel = 0xFF717884.toInt(),
        rodShadowEdge = 0xFF22252B.toInt(),
        rodCastShadow = 0x52141922.toInt(),
        bezelOuterHairline = 0xFF1A1D22.toInt(),
        bezelLight = 0xFFCFD4DC.toInt(),
        bezelMid = 0xFF7D848F.toInt(),
        bezelDark = 0xFF343840.toInt(),
        bezelInnerLip = 0xFF181B20.toInt(),
        keyFaceTopLeft = 0xFF22252A.toInt(),
        keyFaceCenter = 0xFF2A2D33.toInt(),
        keyFaceBottomRight = 0xFF343840.toInt(),
        keyFacePressedTop = 0xFF15171B.toInt(),
        keyFacePressedCenter = 0xFF1C1F24.toInt(),
        keyLegend = 0xFFF0EDE6.toInt(),
        keyLegendPressed = 0xFFD0CBC0.toInt(),
        keyHintText = 0xFF9196A0.toInt(),
        accentFaceTop = 0xFF871B2B.toInt(),
        accentFaceBottom = 0xFF67111E.toInt(),
        accentFacePressed = 0xFF4F0B15.toInt(),
        accentIcon = 0xFFF5E9EB.toInt(),
        keyDropShadow = 0x6911151E.toInt(),
        keyPressedShadow = 0x800B0E14.toInt(),
        capsLedActive = 0xFFE8424D.toInt(),
        drawerCardBg = 0xFFECEFF4.toInt(),
        drawerChipBg = 0xFFDADEE7.toInt(),
        drawerChipActiveBg = 0xFF25282E.toInt(),
        drawerChipActiveText = 0xFFF5F6F8.toInt(),
        stickyNoteBg = 0xFFF9F4E3.toInt(),
        stickyNoteBorder = 0xFFD8CEB2.toInt(),
        stickyNoteText = 0xFF2A261E.toInt()
    )

    val LeicaNight = TypewriterPalette(
        isDark = true,
        chassisTop = 0xFF1D2026.toInt(),
        chassisMid = 0xFF171A1F.toInt(),
        chassisBottom = 0xFF121418.toInt(),
        chassisTopHighlight = 0xFF343944.toInt(),
        candidateText = 0xFFDCD8CE.toInt(),
        candidateMuted = 0xFF8A877F.toInt(),
        candidatePillBg = 0xFF2C3039.toInt(),
        candidatePillText = 0xFFF6EFE2.toInt(),
        dividerColor = 0xFF2E323C.toInt(),
        iconStroke = 0xFFD7CEBC.toInt(),
        slotOuterBevel = 0xFF333842.toInt(),
        slotCavityTop = 0xFF040507.toInt(),
        slotCavityBottom = 0xFF111317.toInt(),
        slotGlintColor = 0xFFE8C882.toInt(),
        rodDarkEdge = 0xFF2B2926.toInt(),
        rodHighlight = 0xFFC7AD78.toInt(),
        rodMidSteel = 0xFF7D6B4B.toInt(),
        rodShadowEdge = 0xFF171512.toInt(),
        rodCastShadow = 0x75000000,
        bezelOuterHairline = 0xFF111318.toInt(),
        bezelLight = 0xFFE1C790.toInt(),
        bezelMid = 0xFFA58B58.toInt(),
        bezelDark = 0xFF5A4B30.toInt(),
        bezelInnerLip = 0xFF3D3425.toInt(),
        keyFaceTopLeft = 0xFF22262E.toInt(),
        keyFaceCenter = 0xFF2A2F39.toInt(),
        keyFaceBottomRight = 0xFF323844.toInt(),
        keyFacePressedTop = 0xFF16191F.toInt(),
        keyFacePressedCenter = 0xFF1D2027.toInt(),
        keyLegend = 0xFFF2EBDC.toInt(),
        keyLegendPressed = 0xFFD5CBB8.toInt(),
        keyHintText = 0xFF8E8777.toInt(),
        accentFaceTop = 0xFFD4522A.toInt(),
        accentFaceBottom = 0xFFB03B18.toInt(),
        accentFacePressed = 0xFF8C2D12.toInt(),
        accentIcon = 0xFFFFF2E6.toInt(),
        keyDropShadow = 0x99000000.toInt(),
        keyPressedShadow = 0xB8000000.toInt(),
        capsLedActive = 0xFFF2A43A.toInt(),
        drawerCardBg = 0xFF21252D.toInt(),
        drawerChipBg = 0xFF2C313B.toInt(),
        drawerChipActiveBg = 0xFFC9A96E.toInt(),
        drawerChipActiveText = 0xFF16181D.toInt(),
        stickyNoteBg = 0xFF2A2822.toInt(),
        stickyNoteBorder = 0xFF4C4434.toInt(),
        stickyNoteText = 0xFFEAE3D1.toInt()
    )

    fun resolve(context: Context, mode: ThemeMode): TypewriterPalette {
        return when (mode) {
            ThemeMode.OLIVETTI_DAY -> OlivettiDay
            ThemeMode.REMINGTON_NOIR -> RemingtonNoir
            ThemeMode.LEICA_NIGHT -> LeicaNight
            ThemeMode.AUTO_SYSTEM -> {
                val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                if (nightFlags == Configuration.UI_MODE_NIGHT_YES) LeicaNight else OlivettiDay
            }
        }
    }
}
