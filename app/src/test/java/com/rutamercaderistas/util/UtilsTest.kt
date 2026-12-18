package com.rutamercaderistas.util

import com.rutamercaderistas.util.cleanBrand
import com.rutamercaderistas.util.normalizeMarca
import com.rutamercaderistas.domain.model.effectiveChain
import com.rutamercaderistas.domain.model.normalizeChain
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
