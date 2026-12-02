package io.github.pixelrick420.papyrus.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SceneColorsTest {

    @Test
    fun `short hex repeats each nibble`() {
        assertEquals(0xffff0000.toInt(), parseSceneColor("#f00"))
        assertEquals(0x88ff0000.toInt(), parseSceneColor("#f008"))
        assertEquals(0xff123456.toInt(), parseSceneColor("#123456"))
        assertEquals(0x80123456.toInt(), parseSceneColor("#12345680"))
    }

    @Test
    fun `hex is case insensitive and trims whitespace`() {
        assertEquals(0xffaabbcc.toInt(), parseSceneColor("  #AABBCC  "))
        assertEquals(0x40aabbcc.toInt(), parseSceneColor(" #aabbcc40 "))
    }

    @Test
    fun `none and transparent have no colour`() {
        assertNull(parseSceneColor("none"))
        assertNull(parseSceneColor(" TRANSPARENT "))
    }

    @Test
    fun `anything else uses the safe default`() {
        val default = 0xff000000.toInt()
        assertEquals(default, parseSceneColor("red"))
        assertEquals(default, parseSceneColor("rgb(255, 0, 0)"))
        assertEquals(default, parseSceneColor("#12"))
        assertEquals(default, parseSceneColor("#12345"))
        assertEquals(default, parseSceneColor("#1234567"))
        assertEquals(default, parseSceneColor("#gggggg"))
        assertEquals(default, parseSceneColor(""))
    }

    @Test
    fun `alpha multiplier scales css alpha`() {
        assertEquals(0x40ff0000.toInt(), parseSceneColor("#ff000080", 0.5f))
        assertEquals(0x00ff0000, parseSceneColor("#ff0000", 0f))
        assertEquals(0xffff0000.toInt(), parseSceneColor("#ff0000", 2f))
    }
}
