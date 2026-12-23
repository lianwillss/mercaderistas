package com.rutamercaderistas.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ManualIndexTest {

    // Inicio de cada ficha del MANUAL 4.0, sacado de la capa de texto del PDF
    // (independiente del mapa que usa ManualIndex).
    private val fichas = mapOf(
        "ABEJA DORADA" to 8, "ALUSWEET" to 9, "TAGATOSA" to 10, "ASMODEE" to 11, "BAGNO" to 16,
        "BESHOS" to 19, "BIGU" to 20, "BREDEN MASTER" to 24, "BY MARIA" to 26, "CALIFORNIA" to 27,
        "CALLAQUI" to 28, "CASO Y CIA" to 32, "CINNABON" to 45, "COMERCIAL SZ" to 46,
        "CORRALES DEL SUR" to 47, "CUK" to 51, "DEJAPOO" to 56, "DERAIZ" to 57, "DU SOLEIL" to 60,
        "ECOCULTIVA" to 62, "EL GAJO" to 63, "EVERSKIN" to 64, "FROZT" to 65, "GLARE" to 66,
        "GLOBAL RETAIL" to 67, "GRANA" to 69, "JAPI JANE" to 71, "KOBBO" to 72, "LA CABRESA" to 75,
        "LA FERMENTISTA" to 76, "LOVE CO" to 77, "MAILEMU MIEL" to 79, "MANADA" to 80, "MENESS" to 81,
        "MIEL TRAPENSES" to 82, "MORETTA WINES" to 83, "NAT NATURAL" to 84, "OLIMPIA" to 86,
        "PATPOT CHIP" to 87, "PEPILU" to 88, "PROPAL" to 89, "QUINTAL" to 90, "SOHO" to 92,
        "SUK" to 95, "TALLOW" to 98, "THE POWER OF FOOD" to 99, "TNOGAL" to 100, "UP WINE" to 102,
        "VEG MONKEY" to 103, "WANKÜN" to 104, "WILD LAMA" to 105, "AMAMANTAS" to 108,
    )

    @Test
    fun cadaFicha_empiezaEnSuPagina() {
        fichas.forEach { (marca, inicio) ->
            assertEquals(marca, inicio, ManualIndex.paginas(marca)?.first)
        }
    }

    @Test
    fun lasFichas_cubrenElManualSinHuecosNiSolapes() {
        // Las páginas 1-7 son portada e índice; la 18 es BERRY SUR, dada de baja.
        val cubiertas = fichas.keys
            .mapNotNull { ManualIndex.paginas(it) }
            .flatMap { it.toList() }
        assertEquals((8..ManualIndex.TOTAL_PAGES).filter { it != 18 }, cubiertas.sorted())
    }

    @Test
    fun marca_abarcaHastaLaFichaSiguiente() {
        assertEquals(51..55, ManualIndex.paginas("CUK"))
        assertEquals(95..97, ManualIndex.paginas("SUK"))
        assertEquals(84..85, ManualIndex.paginas("NAT NATURAL"))
        assertEquals(8..8, ManualIndex.paginas("ABEJA DORADA"))
    }

    @Test
    fun fichaDeMarcaDadaDeBaja_cortaElRangoDeLaAnteriorYNoSeOfrece() {
        assertEquals(16..17, ManualIndex.paginas("BAGNO"))
        assertNull(ManualIndex.paginas("BERRYSUR"))
        assertNull(ManualIndex.paginas("BERRY SUR"))
    }

    @Test
    fun ultimaMarca_llegaHastaElFinalDelManual() {
        assertEquals(105..107, ManualIndex.paginas("WILD LAMA"))
        assertEquals(108..ManualIndex.TOTAL_PAGES, ManualIndex.paginas("AMAMANTAS"))
    }

    @Test
    fun subMarcasYVariantes_abrenLaFichaDeSuProveedor() {
        val caso = ManualIndex.paginas("CASO Y CIA")
        assertEquals(32..44, caso)
        listOf("JUMEX", "SCRUB DADDY", "SUPERZINGS", "APPLIED NUTRITION", "Caso & Cia").forEach {
            assertEquals(it, caso, ManualIndex.paginas(it))
        }
        assertEquals(ManualIndex.paginas("KOBBO"), ManualIndex.paginas("LOLA"))
        assertEquals(ManualIndex.paginas("OLIMPIA"), ManualIndex.paginas("FRANUI"))
        assertEquals(ManualIndex.paginas("COMERCIAL SZ"), ManualIndex.paginas("ETNIKER"))
        assertEquals(ManualIndex.paginas("WANKÜN"), ManualIndex.paginas("Wankun"))
        assertEquals(ManualIndex.paginas("PATPOT CHIP"), ManualIndex.paginas("Pat Pot"))
        assertEquals(ManualIndex.paginas("LOVE CO"), ManualIndex.paginas("Love & Co"))
    }

    @Test
    fun nombre_ignoraMayusculasAcentosEspaciosYEstrella() {
        val cuk = ManualIndex.paginas("CUK")
        listOf("cuk", "  Cuk  ", "⭐ CUK").forEach { assertEquals(it, cuk, ManualIndex.paginas(it)) }
        assertEquals(ManualIndex.paginas("MORETTA WINES"), ManualIndex.paginas("moretta  wines"))
    }

    @Test
    fun nombreCompuesto_usaLaPrimeraParteConocida() {
        val cuk = ManualIndex.paginas("CUK")
        listOf("CUK - Premium", "Otra / CUK", "Foo + CUK", "CUK (Kids)").forEach {
            assertEquals(it, cuk, ManualIndex.paginas(it))
        }
    }

    @Test
    fun nombreLargo_seAcortaHastaUnaMarcaDelManual() {
        assertEquals(ManualIndex.paginas("SUK"), ManualIndex.paginas("SUK Kids"))
        assertEquals(ManualIndex.paginas("LA CABRESA"), ManualIndex.paginas("La Cabresa Premium Pack"))
    }

    @Test
    fun marcasSinFichaEnElManual_devuelvenNull() {
        listOf(
            "BWILD", "CAFE LLANQUIHUE", "HIJUELAS", "HUENTELAUQUEN", "KEY FOODS", "KHATAR",
            "KOMBUCHACHA", "MUNDO LIMPIO", "PET KITCHEN", "PRIZE", "SANGRIA CANDELA", "SR PECADO",
            "UNIBAG", "", "   ",
        ).forEach { assertNull(it, ManualIndex.paginas(it)) }
    }

    @Test
    fun totalDePaginas_coincideConElPdfEmpaquetado() {
        val pdf = File("../manual/manual_marcas.pdf")
        assumeTrue("PDF no disponible en este entorno", pdf.exists())
        val paginas = Regex("""/Type\s*/Page(?![s\w])""")
            .findAll(String(pdf.readBytes(), Charsets.ISO_8859_1))
            .count()
        // Un PDF con páginas en object streams no se puede contar así: no falla por eso.
        assumeTrue("No se pudieron contar las páginas del PDF", paginas > 0)
        assertNotNull(ManualIndex.paginas("WILD LAMA"))
        assertEquals(
            "Cambió el manual: revisar ManualIndex (TOTAL_PAGES y páginas de cada marca)",
            paginas,
            ManualIndex.TOTAL_PAGES,
        )
    }
}
