package com.rutamercaderistas.domain.model

// ── Marcas consideradas prioritarias ───────────────────────────────
val MARCAS_PRIORITARIAS = setOf(
    "CASO Y CIA",
    "CUK",
    "SUK",
    "KOMBUCHA",
    "ECOCULTIVA",
    "NAT NATURAL",
    "OLIMPIA",
    "FRANUI"
)

// Representa una fila leída del Excel
data class EntradaRuta(
    val reponedor: String,
    val rutero: String,
    val codigo: String,
    val local: String,
    val direccion: String,
    val cliente: String,
    val cadena: String = "",
    val formato: String = "",
    val region: String = "",
    val comuna: String = "",
    val supervisor: String = "",
    val gestores: String = "",
    val modalidad: String = "",
    val equipo: String = "",
    val lunes: Boolean = false,
    val martes: Boolean = false,
    val miercoles: Boolean = false,
    val jueves: Boolean = false,
    val viernes: Boolean = false,
    val sabado: Boolean = false,
    val domingo: Boolean = false,
    val codEan: String = "",
) {
    // Cuántos días a la semana se visita esta marca en este local
    val frecuencia: Int get() =
        listOf(lunes, martes, miercoles, jueves, viernes, sabado, domingo).count { it }

    val esPrioritaria: Boolean get() {
        val limpio = clienteLimpio.uppercase()
        return MARCAS_PRIORITARIAS.any { marca ->
            limpio == marca ||
            limpio.startsWith("$marca ") ||
            limpio.contains(" $marca ") ||
            limpio.endsWith(" $marca")
        }
    }

    // Elimina el ⭐ si viene del Excel
    val clienteLimpio: String get() =
        cliente.replace("⭐ ", "").trim()
}

// ── Agrupa los clientes de un local para un día específico ─────────
data class LocalDelDia(
    val codigo: String,
    val local: String,
    val direccion: String,
    val rutero: String = "",
    val comuna: String = "",
    val region: String = "",
    val cadena: String = "",
    val formato: String = "",
    val supervisor: String = "",
    val gestores: String = "",
    val modalidad: String = "",
    val equipo: String = "",
    val reponedor: String = "",
    val     clientes: List<ClienteInfo>,
    /** Por marca, días en que se visita en este local (para búsqueda por marca). */
    val marcasDias: Map<String, Set<DiaSemana>> = emptyMap(),
) {
    val totalClientes: Int get() = clientes.size
}

// ── Información de un cliente/marca dentro de un local ─────────────
data class ClienteInfo(
    val nombre: String,
    val esPrioritaria: Boolean,
    val frecuencia: Int
) {
    val frecuenciaTexto: String get() = when (frecuencia) {
        7    -> "Todos los días"
        6    -> "6 días/sem"
        5    -> "5 días/sem"
        4    -> "4 días/sem"
        3    -> "3 días/sem"
        2    -> "2 días/sem"
        1    -> "1 día/sem"
        else -> ""
    }
    /** Versión corta para badges ("3×/sem"): cabe junto al nombre sin truncar. */
    val frecuenciaCorta: String get() = when (frecuencia) {
        7    -> "Todos los días"
        6    -> "6×/sem"
        5    -> "5×/sem"
        4    -> "4×/sem"
        3    -> "3×/sem"
        2    -> "2×/sem"
        1    -> "1×/sem"
        else -> ""
    }
}

/** Orden de marcas en UI: prioritarias primero, luego por frecuencia desc. */
fun List<ClienteInfo>.sortedForDisplay(): List<ClienteInfo> =
    sortedWith(compareByDescending<ClienteInfo> { it.esPrioritaria }.thenByDescending { it.frecuencia })

/** Días en que se visita el local (unión de los días de todas sus marcas). */
fun LocalDelDia.diasVisita(): Set<DiaSemana> =
    marcasDias.values.flatten().toSet()

/** Días en que se visita una entrada (de sus booleanos lunes..domingo). */
fun diasDeVisita(e: EntradaRuta): Set<DiaSemana> = buildSet {
    if (e.lunes) add(DiaSemana.LUNES)
    if (e.martes) add(DiaSemana.MARTES)
    if (e.miercoles) add(DiaSemana.MIERCOLES)
    if (e.jueves) add(DiaSemana.JUEVES)
    if (e.viernes) add(DiaSemana.VIERNES)
    if (e.sabado) add(DiaSemana.SABADO)
    if (e.domingo) add(DiaSemana.DOMINGO)
}

/** Por cada marca, la unión de días en que aparece en estas entradas. */
fun brandVisitDays(entries: List<EntradaRuta>): Map<String, Set<DiaSemana>> =
    entries.groupBy { it.cliente }
        .mapValues { (_, es) -> es.flatMapTo(mutableSetOf()) { diasDeVisita(it) } }

/** Etiqueta "LUN, MIÉ, VIE" ordenada de lunes a domingo. */
fun diasLabel(dias: Set<DiaSemana>): String =
    DiaSemana.todos().filter { it in dias }.joinToString(", ") { it.abreviacion }

// ── Enum de días de la semana ───────────────────────────────────────
enum class DiaSemana(val abreviacion: String, val nombreCompleto: String) {
    LUNES("LUN", "Lunes"),
    MARTES("MAR", "Martes"),
    MIERCOLES("MIE", "Miércoles"),
    JUEVES("JUE", "Jueves"),
    VIERNES("VIE", "Viernes"),
    SABADO("SAB", "Sábado"),
    DOMINGO("DOM", "Domingo");

    companion object {
        fun todos(): List<DiaSemana> = values().toList()

        /** Lunes = 1 … domingo = 7 en [java.time.DayOfWeek]; aquí coincide con el ordinal + 1. */
        fun deFecha(fecha: java.time.LocalDate): DiaSemana = entries[fecha.dayOfWeek.value - 1]

        /**
         * Día en que arranca el rutero: hoy si tiene visitas; si no, el próximo día
         * con visitas de la semana; si no, el primero. Null si no hay días activos.
         */
        fun inicial(activos: List<DiaSemana>, fecha: java.time.LocalDate): DiaSemana? {
            val hoy = deFecha(fecha)
            return activos.firstOrNull { it == hoy }
                ?: activos.firstOrNull { it > hoy }
                ?: activos.firstOrNull()
        }
    }
}

private val PREPS = setOf("y", "de", "del", "la", "los", "las", "en", "a", "el", "por", "con", "sin", "su")

fun String.toNaturalCase(): String {
    if (isBlank()) return this
    return split(" ").joinToString(" ") { word ->
        when {
            word.isBlank() -> word
            word == "S/N" || word == "S/C" -> word
            word.lowercase() in PREPS -> word.lowercase()
            else -> word.lowercase().replaceFirstChar { it.uppercase() }
        }
    }
}
