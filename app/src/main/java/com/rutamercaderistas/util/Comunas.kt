package com.rutamercaderistas.util

import com.rutamercaderistas.data.ean.normalizeSearch
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.domain.model.toNaturalCase

/** Comunas de la planilla: variantes mal escritas y la que dice la propia dirección. */
object Comunas {
    private val VARIANTES = listOf(
        "puerto mont" to "Puerto Montt", "villarica" to "Villarrica", "pucon" to "Pucón",
        "la union" to "La Unión", "viña del mar" to "Viña del Mar", "calera" to "La Calera",
        "casa blanca" to "Casablanca", "olmue" to "Olmué",
    ).associate { normalizeSearch(it.first) to it.second }

    private val REGIONES = listOf(
        "arica y parinacota", "tarapaca", "antofagasta", "atacama", "coquimbo", "valparaiso",
        "region metropolitana", "o'higgins", "maule", "ñuble", "bio bio", "araucania",
        "los rios", "los lagos", "aysen", "magallanes",
    ).map(::normalizeSearch).toSet()

    fun canonica(comuna: String): String =
        VARIANTES[normalizeSearch(comuna)]
            ?: comuna.trim().toNaturalCase().replaceFirstChar { it.uppercase() }

    fun clave(comuna: String): String = normalizeSearch(canonica(comuna))

    /** Último tramo tras comas, sin código postal ni región: "…, 7800001 Santiago, Ñuñoa, Región Metropolitana" → "nunoa". */
    fun deDireccion(direccion: String): String {
        val tramos = direccion.split(',').drop(1)
            .map { tramo ->
                clave(tramo.split(' ').filterNot { p -> p.length >= 5 && p.all(Char::isDigit) }.joinToString(" "))
            }
            .filter { it.isNotEmpty() }
            .toMutableList()
        // removeAt y no removeLast(): en Android < 15 removeLast() no existe.
        if (tramos.size >= 2 && tramos.last() in REGIONES) tramos.removeAt(tramos.lastIndex)
        return tramos.lastOrNull().orEmpty()
    }

    /**
     * La planilla y la dirección a veces se contradicen: vale cualquiera de las dos.
     * "Santiago" en una dirección suele ser la ciudad, así que ahí solo manda la planilla.
     */
    fun esDe(local: LocalDelDia, clave: String): Boolean =
        clave(local.comuna) == clave || (clave != "santiago" && deDireccion(local.direccion) == clave)
}

/** Comuna a mostrar junto a la dirección: vacía si la dirección ya termina en ella. */
val LocalDelDia.comunaVisible: String
    get() = if (Comunas.deDireccion(direccion) == Comunas.clave(comuna)) "" else comuna

/** Destino para Maps: a una dirección que es solo calle se le agrega la comuna. */
val LocalDelDia.direccionParaMapas: String
    get() = if (direccion.isNotBlank() && comuna.isNotBlank() && Comunas.deDireccion(direccion).isEmpty()) {
        "$direccion, $comuna"
    } else {
        direccion
    }
