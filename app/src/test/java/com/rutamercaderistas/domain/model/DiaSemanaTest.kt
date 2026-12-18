package com.rutamercaderistas.domain.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiaSemanaTest {

    // 2026-12-14 es lunes.
    private val lunes = LocalDate.of(2026, 12, 14)

    @Test
    fun `deFecha mapea cada dia de la semana`() {
        DiaSemana.todos().forEachIndexed { i, dia ->
            assertEquals(dia, DiaSemana.deFecha(lunes.plusDays(i.toLong())))
        }
    }

    @Test
    fun `inicial es hoy si tiene visitas`() {
        val activos = listOf(DiaSemana.LUNES, DiaSemana.MIERCOLES, DiaSemana.VIERNES)
        assertEquals(DiaSemana.MIERCOLES, DiaSemana.inicial(activos, lunes.plusDays(2)))
    }

    @Test
    fun `inicial es el proximo dia con visitas si hoy no tiene`() {
        val activos = listOf(DiaSemana.LUNES, DiaSemana.VIERNES)
        assertEquals(DiaSemana.VIERNES, DiaSemana.inicial(activos, lunes.plusDays(2)))
    }

    @Test
    fun `inicial es el primero si ya paso el ultimo dia con visitas`() {
        val activos = listOf(DiaSemana.LUNES, DiaSemana.MARTES)
        assertEquals(DiaSemana.LUNES, DiaSemana.inicial(activos, lunes.plusDays(6)))
    }

    @Test
    fun `inicial es nulo sin dias activos`() {
        assertNull(DiaSemana.inicial(emptyList(), lunes))
    }
}
