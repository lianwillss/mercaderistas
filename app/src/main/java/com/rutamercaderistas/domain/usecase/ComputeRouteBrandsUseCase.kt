package com.rutamercaderistas.domain.usecase

import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.domain.model.RouteBrand
import com.rutamercaderistas.util.cleanBrand
import javax.inject.Inject

class ComputeRouteBrandsUseCase @Inject constructor() {

    /** Marcas únicas de los locales: prioritarias primero, luego alfabético. */
    operator fun invoke(locales: List<LocalDelDia>): List<RouteBrand> {
        return locales
            .flatMap { local -> local.clientes.map { cliente -> cliente to local.codigo } }
            // La clave normalizada une "Olímpia"/"OLIMPIA"; se muestra el primer nombre visto.
            .groupBy { (cliente, _) -> cliente.nombre.cleanBrand() }
            .map { (_, filas) ->
                RouteBrand(
                    nombre = filas.first().first.nombre.replace("⭐", "").trim(),
                    esPrioritaria = filas.any { (cliente, _) -> cliente.esPrioritaria },
                    locales = filas.map { (_, codigo) -> codigo }.distinct().size,
                )
            }
            .filter { it.nombre.isNotBlank() }
            .sortedWith(
                compareByDescending<RouteBrand> { it.esPrioritaria }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.nombre },
            )
    }
}
