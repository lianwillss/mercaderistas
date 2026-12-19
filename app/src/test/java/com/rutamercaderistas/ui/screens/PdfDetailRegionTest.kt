package com.rutamercaderistas.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfDetailRegionTest {

    // Teléfono vertical 1080x2000 con una página 16:9 (el manual): ocupa todo el ancho.
    private val boxW = 1080
    private val boxH = 2000
    private val aspect = 16f / 9f
    private val base = 2160

    private fun region(scale: Float, ox: Float = 0f, oy: Float = 0f, margin: Float = 0.25f) =
        detailRegion(boxW, boxH, aspect, scale, ox, oy, base, margin)

    @Test
    fun sinZoomOConZoomQueElBaseAguanta_noHaceFaltaDetalle() {
        assertNull(region(1f))
        // 1080 * 2 = 2160 px: el base todavía rinde 1 a 1.
        assertNull(region(2f))
    }

    @Test
    fun conZoomMayorQueElBase_renderizaAResolucionDePantalla() {
        val r = region(4f)!!
        assertEquals(4320, r.pageWidthPx)
        // Caja completa de ancho (con margen se acota a la página) y recortada al alto de la página.
        assertTrue(r.x >= 0 && r.y >= 0)
        assertTrue(r.x + r.width <= r.pageWidthPx)
        assertTrue(r.y + r.height <= (4320 / aspect).toInt() + 1)
    }

    @Test
    fun laZonaIncluyeTodoLoVisible() {
        val scale = 4f
        val ox = 600f
        val oy = -300f
        val r = region(scale, ox, oy, margin = 0f)!!
        val pageW = 4320f
        val pageH = pageW / aspect
        val viewLeft = (pageW - boxW) / 2f - ox
        val viewTop = (pageH - boxH) / 2f - oy
        assertTrue(r.x <= viewLeft + 1 && r.x + r.width >= viewLeft + boxW - 1)
        assertTrue(r.y <= maxOf(0f, viewTop) + 1)
    }

    @Test
    fun elMargenAmplia_peroNuncaSalePorFueraDeLaPagina() {
        val tight = region(5f, 0f, 0f, margin = 0f)!!
        val wide = region(5f, 0f, 0f, margin = 0.25f)!!
        assertTrue(wide.width >= tight.width)
        assertTrue(wide.x >= 0 && wide.y >= 0)
        assertTrue(wide.x + wide.width <= wide.pageWidthPx)
        assertTrue(wide.y + wide.height <= (wide.pageWidthPx / aspect).toInt() + 1)
        assertTrue(wide.covers(tight))
    }

    @Test
    fun covers_exigeLaMismaEscalaYContencion() {
        val a = DetailRegion(4320, 100, 100, 1000, 1000)
        assertTrue(a.covers(DetailRegion(4320, 200, 200, 500, 500)))
        assertFalse(a.covers(DetailRegion(4320, 50, 200, 500, 500)))
        assertFalse(a.covers(DetailRegion(4000, 200, 200, 500, 500)))
    }

    @Test
    fun valoresInvalidos_noGeneranRegion() {
        assertNull(detailRegion(0, boxH, aspect, 4f, 0f, 0f, base))
        assertNull(detailRegion(boxW, boxH, 0f, 4f, 0f, 0f, base))
        assertNull(detailRegion(boxW, boxH, aspect, Float.NaN, 0f, 0f, base))
        assertNull(detailRegion(boxW, boxH, aspect, 4f, Float.NaN, 0f, base))
    }

    @Test
    fun pantallaEnorme_caeASinMargenYLuegoANull() {
        // 4000x4000 px de caja con zoom: sin margen son 16M px, por encima del tope.
        assertNull(detailRegion(4000, 4000, 1f, 4f, 0f, 0f, 1000, 0.25f))
        assertNotNull(detailRegion(3000, 3000, 1f, 4f, 0f, 0f, 1000, 0.25f))
    }
}
