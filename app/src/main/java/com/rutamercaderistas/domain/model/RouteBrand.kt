package com.rutamercaderistas.domain.model

/** Marca de la ruta seleccionada tal como se muestra (sin ⭐) y cuántos locales visita. */
data class RouteBrand(
    val nombre: String,
    val esPrioritaria: Boolean,
    val locales: Int,
)
