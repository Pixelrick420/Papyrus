package io.github.pixelrick420.papyrus.ui.theme

// Six levels per palette, each at least 4.5:1 on its page; checked in MarkdownColorsTest.
object MarkdownColors {

    val lightHeadings = intArrayOf(
        0xFF0550AE.toInt(), 0xFF8250DF.toInt(), 0xFF116329.toInt(),
        0xFF953800.toInt(), 0xFFA40E26.toInt(), 0xFF57606A.toInt(),
    )
    val darkHeadings = intArrayOf(
        0xFF79C0FF.toInt(), 0xFFD2A8FF.toInt(), 0xFF7EE787.toInt(),
        0xFFFFA657.toInt(), 0xFFFF7B72.toInt(), 0xFFB1BAC4.toInt(),
    )
    val colorblindLightHeadings = intArrayOf(
        0xFF0072B2.toInt(), 0xFFA84800.toInt(), 0xFF00704F.toInt(),
        0xFF8E4A72.toInt(), 0xFF005A8C.toInt(), 0xFF5C5C5C.toInt(),
    )
    val colorblindDarkHeadings = intArrayOf(
        0xFF64B6F7.toInt(), 0xFFF5A66E.toInt(), 0xFF4DBAA0.toInt(),
        0xFFE29AC4.toInt(), 0xFF9FD3FA.toInt(), 0xFFC4C4C4.toInt(),
    )

    // Semi-transparent so the page still shows through; opaque enough for body text to keep 4.5:1.
    const val tableHeaderFill = 0x2E8B949E.toInt()
    const val tableEvenRowFill = 0x0F8B949E.toInt()

    fun headingPalette(dark: Boolean, colorblind: Boolean): IntArray = when {
        dark && colorblind -> colorblindDarkHeadings
        dark -> darkHeadings
        colorblind -> colorblindLightHeadings
        else -> lightHeadings
    }
}
