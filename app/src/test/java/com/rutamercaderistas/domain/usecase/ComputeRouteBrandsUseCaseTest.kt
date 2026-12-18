package com.rutamercaderistas.domain.usecase

import com.rutamercaderistas.domain.model.ClienteInfo
import com.rutamercaderistas.domain.model.LocalDelDia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputeRouteBrandsUseCaseTest {

    private val useCase = ComputeRouteBrandsUseCase()

    @Test
    fun `extracts brands from locales`() {
        val locales = listOf(
            local("COD1", clientes = listOf(cliente("CUK"), cliente("OLIMPIA"))),
            local("COD2", clientes = listOf(cliente("JUMBO"))),
        )

        assertEquals(setOf("CUK", "OLIMPIA", "JUMBO"), useCase(locales).map { it.nombre }.toSet())
    }

    @Test
    fun `counts each local once per brand`() {
        val locales = listOf(
            local("COD1", clientes = listOf(cliente("CUK"), cliente("CUK"))),
            local("COD2", clientes = listOf(cliente("CUK"))),
        )
        val result = useCase(locales)

        assertEquals(1, result.size)
        assertEquals(2, result.single().locales)
    }

    @Test
    fun `strips the star and merges spelling variants`() {
        val locales = listOf(
            local("COD1", clientes = listOf(cliente("⭐ CUK"), cliente("OlÍmpia"))),
            local("COD2", clientes = listOf(cliente("CUK"), cliente("OLIMPIA"))),
        )
        val result = useCase(locales)

        assertEquals(2, result.size)
        assertEquals(listOf("CUK", "OlÍmpia"), result.map { it.nombre }.sortedBy { it.uppercase() })
        assertTrue(result.all { it.locales == 2 })
    }

    @Test
    fun `priority brands first then alphabetical ignoring case`() {
        val locales = listOf(
            local(
                "COD1",
                clientes = listOf(
                    cliente("zeta"),
                    cliente("ALFA"),
                    cliente("SUK", prioritaria = true),
                    cliente("CUK", prioritaria = true),
                ),
            ),
        )

        assertEquals(listOf("CUK", "SUK", "ALFA", "zeta"), useCase(locales).map { it.nombre })
    }

    @Test
    fun `a brand is priority when any of its rows is`() {
        val locales = listOf(
            local("COD1", clientes = listOf(cliente("CUK"))),
            local("COD2", clientes = listOf(cliente("CUK", prioritaria = true))),
        )

        assertTrue(useCase(locales).single().esPrioritaria)
    }

    @Test
    fun `returns empty list for empty input`() {
        assertTrue(useCase(emptyList()).isEmpty())
    }

    @Test
    fun `returns empty list when locales have no clients`() {
        assertTrue(useCase(listOf(local("COD1", clientes = emptyList()))).isEmpty())
    }

    @Test
    fun `ignores blank brand names`() {
        assertTrue(useCase(listOf(local("COD1", clientes = listOf(cliente("  "), cliente("⭐ "))))).isEmpty())
    }

    private fun local(codigo: String, clientes: List<ClienteInfo>) = LocalDelDia(
        codigo = codigo,
        local = "Local",
        direccion = "",
        clientes = clientes,
    )

    private fun cliente(nombre: String, prioritaria: Boolean = false) =
        ClienteInfo(nombre = nombre, esPrioritaria = prioritaria, frecuencia = 1)
}
