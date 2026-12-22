package com.rutamercaderistas.util

import com.rutamercaderistas.util.brandSections
import com.rutamercaderistas.util.filterLocales
import com.rutamercaderistas.util.fuzzyMatches
import com.rutamercaderistas.util.levenshtein
import com.rutamercaderistas.util.localeChain
import com.rutamercaderistas.util.matchedBrands
import com.rutamercaderistas.util.rankLocales
import com.rutamercaderistas.domain.model.ClienteInfo
import com.rutamercaderistas.domain.model.DiaSemana
import com.rutamercaderistas.domain.model.LocalDelDia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchTest {

    @Test
    fun blankQueryMatchesEverything() {
        assertTrue(fuzzyMatches("", "cualquier texto"))
    }

    @Test
    fun exactMatch() {
        assertTrue(fuzzyMatches("By Maria", "BY MARIA"))
    }

    @Test
    fun accentsTolerant() {
        assertTrue(fuzzyMatches("jose", "JOSÉ"))
        assertTrue(fuzzyMatches("ñandu", "NANDU"))
    }

    @Test
    fun typoTolerant() {
        assertTrue(fuzzyMatches("supermercado", "supermercadoz"))
        assertTrue(fuzzyMatches("farmacity", "farmacia"))
    }

    @Test
    fun tokenAllMustMatch() {
        assertTrue(fuzzyMatches("comercio sz", "COMERCIO SZ"))
        assertFalse(fuzzyMatches("comercio xyz", "COMERCIO SZ"))
    }

    @Test
    fun noFalsePositiveOnUnrelated() {
        assertFalse(fuzzyMatches("zeus", "panaderia del barrio"))
    }

    @Test
    fun levenshteinBasic() {
        assertTrue(levenshtein("kit", "cit") <= 1)
        assertTrue(levenshtein("casa", "calle") >= 2)
    }

    @Test
    fun compactMatchIgnoresSpaces() {
        assertTrue(fuzzyMatches("supermercado", "super mercado"))
        assertTrue(fuzzyMatches("bymaria", "by maria"))
    }

    @Test
    fun numericCodesTolerant() {
        assertTrue(fuzzyMatches("13710", "13710"))
        assertFalse(fuzzyMatches("99999", "13710"))
    }

    @Test
    fun singleTokenDoesNotMatchUnrelatedMultiToken() {
        assertFalse(fuzzyMatches("zzz", "panaderia del barrio supermercado"))
    }

    private fun local(
        codigo: String,
        nombre: String,
        rutero: String = "",
        cadena: String = "",
        formato: String = "",
    ) = LocalDelDia(
        codigo = codigo,
        local = nombre,
        direccion = "Dir $nombre",
        rutero = rutero,
        cadena = cadena,
        formato = formato,
        clientes = listOf(ClienteInfo("Marca", false, 1)),
    )

    @Test
    fun rankLocales_blankReturnsEmpty() {
        assertTrue(rankLocales("", listOf(local("1", "Jumbo"))).isEmpty())
    }

    @Test
    fun rankLocales_exactCodeFirst() {
        val locales = listOf(
            local("12", "Jumbo Temuco", "AMU-1"),
            local("112", "Santa Isabel", "AMU-2"),
        )
        val ranked = rankLocales("12", locales)
        assertEquals(2, ranked.size)
        assertEquals("12", ranked[0].codigo)
    }

    @Test
    fun rankLocales_leadingZerosTolerant() {
        val locales = listOf(local("0012", "Jumbo", "AMU-1"))
        assertEquals(1, rankLocales("12", locales).size)
    }

    @Test
    fun rankLocales_nameBeatsFuzzy() {
        val locales = listOf(
            local("1", "Panadería Barrio"),
            local("2", "Jumbo Temuco"),
        )
        val ranked = rankLocales("jumbo", locales)
        assertEquals(1, ranked.size)
        assertEquals("Jumbo Temuco", ranked[0].local)
    }

    @Test
    fun rankLocales_accentsTolerant() {
        val locales = listOf(local("1", "José Martínez"))
        assertEquals(1, rankLocales("jose", locales).size)
    }

    @Test
    fun rankLocales_keepsRutero() {
        val locales = listOf(local("1", "Jumbo Temuco", "AMU-1"))
        assertEquals("AMU-1", rankLocales("jumbo", locales)[0].rutero)
    }

    @Test
    fun rankLocales_matchesChainByFormatoCode() {
        val locales = listOf(
            local("1", "Temuco Av. Alemania", "AMU-1", cadena = "CENCOSUD", formato = "J"),
            local("2", "Barrio Panadería", "AMU-2", cadena = "UNIMARC"),
        )
        val ranked = rankLocales("jumbo", locales)
        assertEquals(1, ranked.size)
        assertEquals("1", ranked[0].codigo)
    }

    @Test
    fun rankLocales_sisaFindsSantaIsabel() {
        val locales = listOf(
            local("1", "Temuco Centro", "AMU-1", cadena = "CENCOSUD", formato = "N"),
            local("2", "Barrio Panadería", "AMU-2", cadena = "UNIMARC"),
        )
        assertEquals(1, rankLocales("sisa", locales).size)
        assertEquals(1, rankLocales("santa isabel", locales).size)
    }

    @Test
    fun rankLocales_walmartFindsLider() {
        val locales = listOf(
            local("1", "Local Centro", "AMU-1", cadena = "", formato = "EX"),
            local("2", "Barrio Panadería", "AMU-2", cadena = "UNIMARC"),
        )
        assertEquals(1, rankLocales("walmart", locales).size)
        assertEquals(1, rankLocales("lider", locales).size)
    }

    @Test
    fun rankLocales_unimarcAndAlvi() {
        val locales = listOf(
            local("1", "Local Centro", "AMU-1", cadena = "UNIMARC"),
            local("2", "Local Norte", "AMU-2", cadena = "ALVI"),
        )
        assertEquals("1", rankLocales("unimarc", locales)[0].codigo)
        assertEquals("2", rankLocales("alvi", locales)[0].codigo)
    }

    @Test
    fun rankLocales_alphanumericCodeFindsStore() {
        val locales = listOf(
            LocalDelDia(
                codigo = "J513",
                local = "Jumbo El Llano Subercaseaux",
                direccion = "El Llano Subercaseaux 3519, San Miguel",
                rutero = "DMU-6",
                comuna = "San Miguel",
                cadena = "CENCOSUD",
                formato = "JUMBO",
                clientes = listOf(ClienteInfo("CUK", false, 1)),
            ),
            local("J506", "Jumbo Temuco", "AMU-1", cadena = "CENCOSUD", formato = "JUMBO"),
        )
        val ranked = rankLocales("j513", locales)
        assertEquals(1, ranked.size)
        assertEquals("J513", ranked[0].codigo)
    }

    @Test
    fun filterLocales_nullChainReturnsAll() {
        val locales = listOf(
            local("1", "A", cadena = "CENCOSUD", formato = "JUMBO"),
            local("2", "B", cadena = "UNIMARC"),
        )
        assertEquals(2, filterLocales(locales, null).size)
    }

    @Test
    fun filterLocales_byChainNormalizesFormato() {
        val locales = listOf(
            local("1", "A", cadena = "CENCOSUD", formato = "J"),
            local("2", "B", cadena = "UNIMARC"),
        )
        val filtered = filterLocales(locales, "JUMBO")
        assertEquals(1, filtered.size)
        assertEquals("1", filtered[0].codigo)
    }

    @Test
    fun localeChain_blankIsBlank() {
        assertEquals("", localeChain(local("1", "A")))
        assertEquals("JUMBO", localeChain(local("1", "A", cadena = "CENCOSUD", formato = "JUMBO")))
    }

    // ── matchedBrands ──

    @Test
    fun matchedBrands_exactMatch() {
        val local = local("1", "Local").copy(clientes = listOf(ClienteInfo("BIGU", false, 1)))
        assertEquals(1, matchedBrands(local, "BIGU").size)
        assertEquals("BIGU", matchedBrands(local, "BIGU")[0].nombre)
    }

    @Test
    fun matchedBrands_blankQueryReturnsEmpty() {
        val local = local("1", "Local").copy(clientes = listOf(ClienteInfo("BIGU", false, 1)))
        assertTrue(matchedBrands(local, "").isEmpty())
    }

    @Test
    fun matchedBrands_shortQueryReturnsEmpty() {
        val local = local("1", "Local").copy(clientes = listOf(ClienteInfo("BIGU", false, 1)))
        assertTrue(matchedBrands(local, "B").isEmpty())
    }

    @Test
    fun matchedBrands_caseInsensitive() {
        val local = local("1", "Local").copy(clientes = listOf(ClienteInfo("BIGU", false, 1)))
        assertEquals(1, matchedBrands(local, "bigu").size)
    }

    @Test
    fun matchedBrands_accentsTolerant() {
        val local = local("1", "Local").copy(clientes = listOf(ClienteInfo("JOSE", false, 1)))
        assertEquals(1, matchedBrands(local, "jose").size)
    }

    @Test
    fun matchedBrands_multipleClientsFiltersCorrectly() {
        val local = local("1", "Local").copy(clientes = listOf(
            ClienteInfo("BIGU", false, 1),
            ClienteInfo("NAT", false, 1),
            ClienteInfo("OTRA", false, 1),
        ))
        val matches = matchedBrands(local, "NAT", limit = 5)
        assertEquals(1, matches.size)
        assertEquals("NAT", matches[0].nombre)
    }

    @Test
    fun matchedBrands_respectsLimit() {
        val local = local("1", "Local").copy(clientes = listOf(
            ClienteInfo("BIGU", false, 1),
            ClienteInfo("NATURAL", false, 1),
            ClienteInfo("NATURA", false, 1),
            ClienteInfo("OTRA", false, 1),
        ))
        val matches = matchedBrands(local, "NAT", limit = 2)
        assertEquals(2, matches.size)
    }

    // ── brandSections ──

    @Test
    fun brandSections_blankQueryReturnsEmpty() {
        val locales = listOf(local("1", "A").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))))
        assertTrue(brandSections("", locales).isEmpty())
    }

    @Test
    fun brandSections_shortQueryReturnsEmpty() {
        val locales = listOf(local("1", "A").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))))
        assertTrue(brandSections("B", locales).isEmpty())
    }

    @Test
    fun brandSections_groupsByBrandAndCountsLocales() {
        val locales = listOf(
            local("1", "Local A").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))),
            local("2", "Local B").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))),
            local("3", "Local C").copy(clientes = listOf(ClienteInfo("NAT", false, 1))),
        )
        val sections = brandSections("BIGU", locales)
        assertEquals(1, sections.size)
        assertEquals("BIGU", sections[0].brand)
        assertEquals(2, sections[0].locales.size)
        assertEquals(listOf("1", "2"), sections[0].locales.map { it.codigo })
    }

    @Test
    fun brandSections_multipleBrandsSortedByCountDesc() {
        val locales = listOf(
            local("1", "A").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))),
            local("2", "B").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))),
            local("3", "C").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))),
            local("4", "D").copy(clientes = listOf(ClienteInfo("BIV", false, 1))),
            local("5", "E").copy(clientes = listOf(ClienteInfo("BIV", false, 1))),
        )
        val sections = brandSections("BI", locales) // matches BIGU and BIV
        assertEquals(2, sections.size)
        assertEquals("BIGU", sections[0].brand)
        assertEquals(3, sections[0].locales.size)
        assertEquals("BIV", sections[1].brand)
        assertEquals(2, sections[1].locales.size)
    }

    @Test
    fun brandSections_tieBreaksByBrandName() {
        val locales = listOf(
            local("1", "A").copy(clientes = listOf(ClienteInfo("AAA", false, 1))),
            local("2", "B").copy(clientes = listOf(ClienteInfo("AAB", false, 1))),
        )
        val sections = brandSections("AA", locales) // matches both AAA and AAB
        assertEquals(2, sections.size)
        assertEquals("AAA", sections[0].brand)
        assertEquals("AAB", sections[1].brand)
    }

    @Test
    fun brandSections_filtersByDay() {
        // brandVisitDays se computa desde EntradaRuta; simulamos el resultado
        // poniendo marcasDias directamente en el LocalDelDia.
        val lunes = setOf(DiaSemana.LUNES)
        val martes = setOf(DiaSemana.MARTES)
        val locales = listOf(
            local("1", "A").copy(
                clientes = listOf(ClienteInfo("BIGU", false, 1)),
                marcasDias = mapOf("BIGU" to lunes)
            ),
            local("2", "B").copy(
                clientes = listOf(ClienteInfo("BIV", false, 1)),
                marcasDias = mapOf("BIV" to martes)
            ),
        )
        // BIGU solo LUNES, BIV solo MARTES (query "BI" matchea ambas)
        val sectionsLunes = brandSections("BI", locales, day = DiaSemana.LUNES)
        val sectionsMartes = brandSections("BI", locales, day = DiaSemana.MARTES)
        assertEquals(1, sectionsLunes.size)
        assertEquals("BIGU", sectionsLunes[0].brand)
        assertEquals(1, sectionsMartes.size)
        assertEquals("BIV", sectionsMartes[0].brand)
    }

    @Test
    fun brandSections_localesSortedByCodigoWithinSection() {
        val locales = listOf(
            local("3", "C").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))),
            local("1", "A").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))),
            local("2", "B").copy(clientes = listOf(ClienteInfo("BIGU", false, 1))),
        )
        val sections = brandSections("BIGU", locales)
        assertEquals(listOf("1", "2", "3"), sections[0].locales.map { it.codigo })
    }

    private fun enComuna(codigo: String, direccion: String, comuna: String) =
        LocalDelDia(codigo = codigo, local = "Jumbo $codigo", direccion = direccion, comuna = comuna, clientes = emptyList())

    private val porComuna = listOf(
        enComuna("1", "Maipú 646, Antofagasta", "Antofagasta"),
        enComuna("2", "Av. Pajaritos 1759, 9250000 Maipú, Región Metropolitana", "Maipú"),
        enComuna("3", "Av. Las Condes 12916, Lo Barnechea", "Lo Barnechea"),
        enComuna("4", "Apoquindo 100, Las Condes", "Las Condes"),
        enComuna("5", "Av. Portales 3698, San Bernardo, Región Metropolitana", "La Florida"),
        enComuna("6", "Ejército 470, Puerto Montt, Los Lagos", Comunas.canonica("PUERTO MONT")),
    )

    private fun codigos(q: String) = searchLocales(q, porComuna).map { it.codigo }

    @Test
    fun buscarPorComunaNoTraeOtrasComunas() {
        assertEquals(listOf("2"), codigos("maipu"))
        assertEquals(listOf("4"), codigos("las condes"))
        assertEquals(listOf("4"), codigos("jumbo las condes"))
        assertEquals(listOf("3"), codigos("av las condes"))
        assertEquals(listOf("1"), codigos("maipu 646"))
        assertEquals(listOf("5"), codigos("san bernardo"))
        assertEquals(listOf("5"), codigos("la florida"))
        assertEquals(listOf("4"), rankLocales("las condes", porComuna).map { it.codigo })
    }

    @Test
    fun comunaMalEscritaSeUnificaYLosNumerosNoSonAproximados() {
        assertEquals(listOf("6"), codigos("puerto montt"))
        assertEquals(listOf("4"), codigos("apoqindo"))
        assertTrue(codigos("1795").isEmpty())
    }

    @Test
    fun mapasRecibeLaComunaSoloSiLaDireccionNoLaTrae() {
        assertEquals("Av. Matta 10, Ñuñoa", enComuna("7", "Av. Matta 10", "Ñuñoa").direccionParaMapas)
        assertEquals(porComuna[1].direccion, porComuna[1].direccionParaMapas)
        assertEquals("", porComuna[1].comunaVisible)
        assertEquals("La Florida", porComuna[4].comunaVisible)
    }
}

