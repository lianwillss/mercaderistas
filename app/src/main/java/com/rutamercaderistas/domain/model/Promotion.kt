package com.rutamercaderistas.domain.model

/** Promoción vigente de una marca en una cadena; modelo de dominio sin dependencias de Room. */
data class Promotion(
    val id: Long = 0,
    val brand: String,
    val chain: String,
    val productName: String,
    val price: String,
    val startDate: String = "",
    val endDate: String = "",
    val lastUpdated: Long = System.currentTimeMillis(),
)
