package io.github.pixelrick420.papyrus.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpubLayoutTest {

    private fun aspect(head: String) = pageAspect("<html><head>$head</head><body/></html>".toByteArray())

    @Test
    fun `a viewport that overflows to infinity gives no shape instead of NaN`() {
        val huge = "9".repeat(400)

        assertNull(aspect("""<meta name="viewport" content="width=$huge, height=$huge"/>"""))
        assertNull(aspect("""<meta name="viewport" content="width=$huge, height=1600"/>"""))
        assertNull(aspect("""<meta name="viewport" content="width=1200, height=$huge"/>"""))
    }

    @Test
    fun `a finite viewport still yields its aspect`() {
        assertEquals(0.75f, aspect("""<meta name="viewport" content="width=1200, height=1600"/>""")!!, 0.0001f)
    }
}
