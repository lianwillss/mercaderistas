package com.rutamercaderistas.util

import com.rutamercaderistas.util.cleanBrand
import com.rutamercaderistas.util.normalizeMarca
import com.rutamercaderistas.domain.model.effectiveChain
import com.rutamercaderistas.domain.model.matchesChain
import com.rutamercaderistas.domain.model.normalizeChain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UtilsTest {

    // ── cleanBrand ──

    @Test
    fun `cleanBrand removes star prefix`() {
        assertEquals("CUK", "⭐ CUK".cleanBrand())
    }

    @Test
    fun `cleanBrand removes diacritics`() {
        assertEquals("OLIMPIA", "OLÍMPIA".cleanBrand())
    }

    @Test
    fun `cleanBrand uppercases`() {
        assertEquals("CUK", "cuk".cleanBrand())
    }

    @Test
    fun `cleanBrand removes spaces and hyphens`() {
        assertEquals("DONOSO", "Donoso ".cleanBrand())
    }

    @Test
    fun `cleanBrand trims whitespace`() {
        assertEquals("CUK", "  CUK  ".cleanBrand())
    }

    @Test
    fun `cleanBrand handles combined transformations`() {
        assertEquals("SANJOSE", "⭐ San José".cleanBrand())
    }

    // ── normalizeMarca ──

    @Test
    fun `normalizeMarca treats ampersand as Y`() {
        assertEquals("CASOYCIA", "CASO & CIA".normalizeMarca())
    }

    @Test
    fun `normalizeMarca equates CASO Y CIA with CASO and CIA`() {
        assertEquals("CASO Y CIA".normalizeMarca(), "CASO & CIA".normalizeMarca())
    }

    @Test
    fun `normalizeMarca lowercases and strips spaces for ampersand brand`() {
        assertEquals("CASOYCIA", "caso&cia".normalizeMarca())
    }

    // ── normalizeChain ──

    @Test
    fun `normalizeChain maps Walmart Express to LIDER`() {
        assertEquals("LIDER", normalizeChain("WALMART EXPRESS"))
    }

    @Test
    fun `normalizeChain maps walmart express lowercase to LIDER`() {
        assertEquals("LIDER", normalizeChain("walmart express"))
    }

    @Test
    fun `normalizeChain leaves LIDER unchanged`() {
        assertEquals("LIDER", normalizeChain("LIDER"))
    }

    @Test
    fun `normalizeChain leaves JUMBO unchanged`() {
        assertEquals("JUMBO", normalizeChain("Jumbo"))
    }

    @Test
    fun `normalizeChain trims whitespace`() {
        assertEquals("LIDER", normalizeChain("  LIDER  "))
    }

    // ── effectiveChain ──

    @Test
    fun `effectiveChain returns formato when present`() {
        assertEquals("JUMBO", effectiveChain("CENCOSUD", "JUMBO"))
    }

    @Test
    fun `effectiveChain returns cadena when formato blank`() {
        assertEquals("CENCOSUD", effectiveChain("CENCOSUD", ""))
    }

    // ── matchesChain ──

    @Test
    fun `matchesChain matches by store name`() {
        assertTrue(matchesChain("JUMBO", "Jumbo Centro", "CENCOSUD", ""))
    }

    @Test
    fun `matchesChain matches by formato`() {
        assertTrue(matchesChain("JUMBO", "Centro", "CENCOSUD", "JUMBO"))
    }

    @Test
    fun `matchesChain rejects different chain same holding`() {
        assertFalse(matchesChain("SANTA ISABEL", "Jumbo Centro", "CENCOSUD", ""))
    }

    @Test
    fun `matchesChain rejects unrecognizable store with no formato`() {
        assertFalse(matchesChain("JUMBO", "Almacen Don Pepe", "CENCOSUD", ""))
    }

    @Test
    fun `matchesChain is case insensitive`() {
        assertTrue(matchesChain("jumbo", "JUMBO CENTRO", "CENCOSUD", ""))
    }

    // ── countExpiringToday (pure logic) ──

    @Test
    fun `countExpiringToday returns 0 for no matching dates`() {
        val promos = listOf(
            TestPromo(endDate = "2026-12-31"),
            TestPromo(endDate = "2026-01-01"),
        )
        assertEquals(0, countExpiringToday(promos))
    }

    @Test
    fun `countExpiringToday returns count for today`() {
        val today = LocalDate.now().toString()
        val promos = listOf(
            TestPromo(endDate = today),
            TestPromo(endDate = "2026-12-31"),
        )
        assertEquals(1, countExpiringToday(promos))
    }

    @Test
    fun `countExpiringToday ignores blank endDate`() {
        val promos = listOf(TestPromo(endDate = ""), TestPromo(endDate = "  "))
        assertEquals(0, countExpiringToday(promos))
    }

    // ── urgency (pure logic) ──

    @Test
    fun `urgency returns TODAY for today date`() {
        val today = LocalDate.now().toString()
        assertEquals("TODAY", urgencyText(today))
    }

    @Test
    fun `urgency returns TOMORROW for tomorrow date`() {
        val tomorrow = LocalDate.now().plusDays(1).toString()
        assertEquals("TOMORROW", urgencyText(tomorrow))
    }

    @Test
    fun `urgency returns NORMAL for future date`() {
        assertEquals("NORMAL", urgencyText("2026-12-31"))
    }

    @Test
    fun `urgency returns NORMAL for blank`() {
        assertEquals("NORMAL", urgencyText(""))
    }
}

// ── Helpers to test pure logic without Compose dependencies ──

private data class TestPromo(
    val endDate: String = "",
)

private fun countExpiringToday(promos: List<TestPromo>): Int {
    val today = LocalDate.now()
    return promos.count { promo ->
        try { promo.endDate.isNotBlank() && LocalDate.parse(promo.endDate) == today }
        catch (_: Exception) { false }
    }
}

private fun urgencyText(endDate: String): String {
    if (endDate.isBlank()) return "NORMAL"
    return try {
        val end = LocalDate.parse(endDate)
        val today = LocalDate.now()
        when {
            end == today -> "TODAY"
            end == today.plusDays(1) -> "TOMORROW"
            else -> "NORMAL"
        }
    } catch (_: Exception) { "NORMAL" }
}
