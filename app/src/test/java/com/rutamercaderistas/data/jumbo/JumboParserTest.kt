package com.rutamercaderistas.data.jumbo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port de `JumboTests.swift`: productos reales de jumbo.cl dentro del mismo envoltorio RSC que usa el sitio. */
class JumboParserTest {
    private val hoy = "2026-12-15"

    private fun fixture(): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("jumbo_fixture.html")).readBytes().decodeToString()

    private fun pagina(hoy: String = this.hoy) = checkNotNull(JumboParser.parsear(fixture(), hoy))

    private fun oferta(sku: String, p: JumboParser.Pagina = pagina()) =
        checkNotNull(p.ofertas.firstOrNull { it.sku == sku }) { "falta $sku" }

    @Test
    fun `lee solo productos con promocion y sin repetir`() {
        val p = pagina()
        assertEquals(7, p.productos) // 7 distintos (uno aparece dos veces, uno sin promo)
        assertEquals(6, p.ofertas.size)
        assertEquals(6, p.ofertas.map { it.id }.toSet().size)
        assertFalse(p.ofertas.any { it.sku == "1858321" })
    }

    @Test
    fun `paginador y filtro de marcas`() {
        val p = pagina()
        assertEquals(127, p.totalPaginas)
        assertEquals(listOf("Colun", "Soprole", "Cuisine & Co", "Franuí", "Milo"), p.marcas.map { it.nombre })
        assertEquals(120, p.marcas.first().cantidad)
    }

    @Test
    fun `empareja las marcas del rutero con las de Jumbo`() {
        val rutero = listOf("COLUN", "CUISINE Y CO", "FRANUI", "SOPROLEX", "NAT NATURAL", "MILO")
        val pares = MarcasRutero.emparejar(rutero, pagina().marcas)
        assertEquals(
            listOf("COLUN=Colun", "CUISINE Y CO=Cuisine & Co", "FRANUI=Franuí", "MILO=Milo"),
            pares.map { "${it.rutero}=${it.jumbo.nombre}" },
        )
    }

    @Test
    fun `coincidencia de marcas`() {
        assertTrue(MarcasRutero.coincide("CASO Y CIA", "Caso & Cia"))
        assertTrue(MarcasRutero.coincide("Caso&Cia", "CASO Y CIA"))
        assertTrue(MarcasRutero.coincide("NAT NATURAL", "Nat Natural Foods")) // contenida como palabras
        assertFalse(MarcasRutero.coincide("SUK", "Suk Premium")) // sigla corta: solo igual
        assertFalse(MarcasRutero.coincide("KOMBUCHA", "Kombuchacha")) // no por pedazos de palabra
        assertFalse(MarcasRutero.coincide("", ""))
    }

    @Test
    fun `vinculo manual empareja marcas con otro nombre`() {
        val jumbo = listOf(MarcaJumbo("Colun", 120), MarcaJumbo("Soprole", 84))
        val rutero = listOf("COLUN", "LACTEOS DEL SUR")
        assertEquals(listOf("COLUN"), MarcasRutero.emparejar(rutero, jumbo).map { it.rutero })
        val pares = MarcasRutero.emparejar(rutero, jumbo, mapOf("LACTEOS DEL SUR" to "Soprole"))
        assertEquals(listOf("COLUN=Colun", "LACTEOS DEL SUR=Soprole"), pares.map { "${it.rutero}=${it.jumbo.nombre}" })
    }

    @Test
    fun `precio fijo`() {
        val o = oferta("302773")
        assertEquals("Colun", o.marca)
        assertEquals("https://www.jumbo.cl/leche-entera-colun-caja-1-l-natural/p", o.url)
        assertEquals(PromoJumbo.Tipo.PRECIO_FIJO, o.promos.first().tipo)
        assertEquals("$990", o.promos.first().etiqueta)
        assertEquals(990, o.mejorPrecioPublico(hoy))
        assertEquals(1390, o.precioLista)
        assertEquals(29, o.ahorroPct(hoy))
        assertEquals("2026-12-15", o.promos.first().inicio)
        assertEquals("2026-12-25", o.promos.first().fin)
    }

    @Test
    fun porcentaje() {
        val o = oferta("266074")
        assertEquals(PromoJumbo.Tipo.PORCENTAJE, o.promos.first().tipo)
        assertEquals("-20%", o.promos.first().etiqueta)
        assertEquals("2027-01-03", o.promos.first().fin)
        assertEquals(20, o.ahorroPct(hoy))
    }

    @Test
    fun `pack calcula precio por unidad aunque el precio de lista sea igual`() {
        val o = oferta("886614")
        val promo = o.promos.first()
        assertEquals(PromoJumbo.Tipo.PACK, promo.tipo)
        assertEquals(4, promo.cantidad)
        assertEquals("4 x $5.000", promo.etiqueta)
        assertEquals(1370, o.precio)
        assertEquals(1250, o.mejorPrecioPublico(hoy))
        assertEquals(9, o.ahorroPct(hoy))
    }

    @Test
    fun `lleva y paga solo Prime no cuenta como precio publico`() {
        val o = oferta("1820071")
        val promo = o.promos.first()
        assertEquals(PromoJumbo.Tipo.LLEVA_PAGA, promo.tipo)
        assertEquals(4, promo.cantidad)
        assertEquals(3, promo.paga)
        assertTrue(promo.soloPrime)
        assertFalse(promo.esPublica)
        assertEquals("Lleva 4, paga 3 · Prime", promo.etiqueta)
        assertEquals(1100, o.mejorPrecioPublico(hoy)) // sin promo pública
        assertEquals(0, o.ahorroPct(hoy))
    }

    @Test
    fun `tarjeta Cencosud convive con la promo publica`() {
        val o = oferta("1862250")
        assertEquals(2, o.promos.size)
        assertEquals(1, o.promos.count { it.soloTarjetaCencosud })
        assertEquals(1145, o.mejorPrecioPublico(hoy)) // la de tarjeta (995) no se mezcla
        assertTrue(o.promos.any { it.etiqueta == "2 x $1.990 · Tarjeta Cencosud" })
    }

    @Test
    fun `promos vencidas no cuentan`() {
        val p = pagina("2027-02-01")
        assertEquals(7, p.productos)
        assertTrue(p.ofertas.isEmpty())
        // El 14 aún no empieza "Colun $990" (15–25 dic).
        val antes = pagina("2026-12-14")
        assertFalse(antes.ofertas.any { it.sku == "302773" })
        assertTrue(antes.ofertas.any { it.sku == "266074" })
    }

    @Test
    fun `texto de vigencia`() {
        val p = pagina()
        val colun = oferta("302773", p).promos.first() // 15–25 dic 2026
        assertEquals("15 dic – 25 dic", colun.vigenciaTexto(hoy))
        assertEquals("Termina hoy", colun.vigenciaTexto("2026-12-25"))
        assertEquals("Termina mañana", colun.vigenciaTexto("2026-12-24"))
        assertTrue(colun.terminaPronto("2026-12-24"))
        assertFalse(colun.terminaPronto(hoy))
        val supremo = oferta("266074", p).promos.first() // 24 nov 2026 – 3 ene 2027
        assertEquals("24 nov 2026 – 3 ene 2027", supremo.vigenciaTexto(hoy))
        assertEquals("24 nov 2026 – 3 ene", supremo.vigenciaTexto("2027-01-01"))
        assertEquals("2027-01-01", PromoJumbo.diaSiguiente("2026-12-31"))
    }

    @Test
    fun `promo principal es la publica mas barata`() {
        val p = pagina()
        assertEquals(1145, oferta("1862250", p).promoPrincipal(hoy)?.precioUnidad) // no la de tarjeta (995)
        assertEquals(true, oferta("1820071", p).promoPrincipal(hoy)?.soloPrime) // sin pública: la primera
    }

    @Test
    fun `nueva y dias para terminar`() {
        val p = pagina()
        val colun = oferta("302773", p) // 15–25 dic
        val supremo = oferta("266074", p) // 24 nov – 3 ene
        assertTrue(colun.esNueva(hoy))
        assertTrue(colun.esNueva("2026-12-17"))
        assertFalse(colun.esNueva("2026-12-18"))
        assertFalse(supremo.esNueva(hoy))
        assertEquals(10, colun.diasParaTerminar(hoy))
        assertEquals(19, supremo.diasParaTerminar(hoy))
        assertEquals(3, PromoJumbo.dias("2026-12-30", "2027-01-02"))
        assertNull(PromoJumbo.dias("x", "2027-01-02"))
    }

    @Test
    fun `nueva sin fecha de inicio vale desde que se vio`() {
        val promo = PromoJumbo(PromoJumbo.Tipo.PRECIO_FIJO, 0, 900, 1, 1, false, false, "SIN FECHAS", "", "")
        val visto = 1_000_000_000L
        val o = OfertaJumbo("1", "S", "N", "M", "", "", 900, 1000, listOf(promo), primeraVez = visto)
        val dia = 86_400_000L
        assertFalse(o.copy(primeraVez = null).esNueva(hoy, ahora = visto)) // no se sabe cuándo apareció
        assertTrue(o.esNueva(hoy, ahora = visto + dia))
        assertFalse(o.esNueva(hoy, ahora = visto + 4 * dia))
    }

    @Test
    fun `promos sin fecha se descartan con una descarga vieja`() {
        fun promo(fin: String) = PromoJumbo(PromoJumbo.Tipo.PRECIO_FIJO, 0, 900, 1, 1, false, false, "x", "", fin)
        val mixta = OfertaJumbo("1", "S", "N", "M", "", "", 900, 1000, listOf(promo(""), promo("2026-12-31")))
        val solo = mixta.copy(promos = listOf(promo("")))
        assertEquals(listOf("2026-12-31"), mixta.soloPromosConFecha()?.promos?.map { it.fin })
        assertNull(solo.soloPromosConFecha())
    }

    @Test
    fun `precio ignora promos vencidas`() {
        fun promo(precio: Int, fin: String) =
            PromoJumbo(PromoJumbo.Tipo.PRECIO_FIJO, 0, precio, 1, 1, false, false, "x", "2026-12-01", fin)
        val o = OfertaJumbo(
            "1", "S", "N", "M", "", "", 800, 1000,
            listOf(promo(800, "2026-12-14"), promo(900, "2026-12-31")),
        )
        assertEquals(800, o.mejorPrecioPublico("2026-12-10")) // las dos vigentes
        assertEquals(900, o.mejorPrecioPublico(hoy)) // el 15 la de $800 ya venció
        assertEquals(10, o.ahorroPct(hoy))
        assertEquals(1000, o.mejorPrecioPublico("2027-01-05")) // ninguna vigente: precio de lista
    }

    @Test
    fun `payload sin productos es pagina vacia no null`() {
        val html = """<script>self.__next_f.push([1,"0:[\"x\"]"])</script>"""
        val p = checkNotNull(JumboParser.parsear(html, hoy))
        assertEquals(0, p.productos)
        assertTrue(p.ofertas.isEmpty())
    }

    @Test
    fun `html sin payload es null no lista vacia`() {
        assertNull(JumboParser.parsear("<html><body>404</body></html>", hoy))
    }

    @Test
    fun `vigencia del nombre`() {
        val v = JumboParser.vigencia("TMP OFERTA - CIC: JUMBO 24112026 AL 03012027")
        assertEquals("2026-11-24", v?.first)
        assertEquals("2027-01-03", v?.second)
        assertNull(JumboParser.vigencia("OFERTA SIN FECHAS"))
    }

    @Test
    fun `desescapa comillas y unicode del payload`() {
        val html = """<script>self.__next_f.push([1,"a\"b ñ \\ c{\"x\":1}"])</script>"""
        assertEquals("a\"b ñ \\ c{\"x\":1}", JumboParser.unirPayload(html))
    }

    @Test
    fun `formato en pesos`() {
        assertEquals("$990", OfertaJumbo.clp(990))
        assertEquals("$1.250", OfertaJumbo.clp(1250))
        assertEquals("$1.234.567", OfertaJumbo.clp(1234567))
        assertNotNull(OfertaJumbo.clp(0))
    }
}
