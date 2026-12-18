package com.rutamercaderistas.domain.model

/** Totales de la ruta activa que muestran las tarjetas de estadísticas y la exportación. */
data class RouteStats(
    val totalLocales: Int,
    val totalMarcas: Int,
    val visitasTotales: Int,
    val totalCodEan: Int = 0,
)
