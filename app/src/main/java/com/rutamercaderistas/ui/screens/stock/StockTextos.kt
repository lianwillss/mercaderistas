package com.rutamercaderistas.ui.screens.stock

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import com.rutamercaderistas.data.stock.StockFilters
import com.rutamercaderistas.data.stock.StockResult
import com.rutamercaderistas.data.stock.EstadoTipo
import com.rutamercaderistas.data.stock.ValidacionNegativo
import com.rutamercaderistas.data.stock.validacionNegativo
import com.rutamercaderistas.data.stock.estadoDe
import com.rutamercaderistas.ui.components.ActualizacionDatos
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter

/**
 * Los fallos de red llegan como texto del socket ("Failed to connect…",
 * "Unable to resolve host…"). Se traducen al aviso con los datos en caché;
 * el resto de errores (permisos, KPI One, snapshot incompleto) se muestran
 * tal cual los entrega el ViewModel.
 */
internal fun mensajeDeError(mensaje: String?, datos: ActualizacionDatos?): String {
    val texto = mensaje.orEmpty()
    val fecha = datos?.fechaHoraCorta()
    val esRed = texto.isBlank() || listOf(
        "conexión",
        "conect",
        "host",
        "network",
        "internet",
        "timeout",
        "tiempo de espera",
        "socket",
        "unreachable",
        "dns",
    ).any { texto.contains(it, ignoreCase = true) }
    return when {
        esRed && fecha != null -> "Sin conexión, mostrando datos del " + fecha
        esRed -> "Sin conexión. Revisa tu red e inténtalo de nuevo."
        else -> texto
    }
}

private val FORMATO_FECHA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy")

internal fun fechaCorta(iso: String): String =
    runCatching { LocalDate.parse(iso).format(FORMATO_FECHA) }.getOrDefault(iso)

/** Días entre la fecha del dato y hoy; null si la fecha viene mal. */
private fun diasDesde(iso: String): Long? = runCatching {
    ChronoUnit.DAYS.between(LocalDate.parse(iso), LocalDate.now())
}.getOrNull()

/** Fecha del snapshot de KPI One, literal. */
internal fun fechaTexto(iso: String): String = fechaCorta(iso)

/** Fecha compacta para el badge de OSA: "14/11" en vez de "14-11-2026". */
internal fun fechaOsaCorta(iso: String): String =
    runCatching {
        LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("dd/MM"))
    }.getOrDefault(iso.take(10))

internal data class LocalGrave(
    val codigo: String,
    val nombre: String,
    val negativos: Int,
    val quiebres: Int,
)

/** "J514 · JUMBO..." salvo que el nombre ya traiga el código. */
internal fun etiquetaLocal(codigo: String, nombre: String): String =
    if (nombre.startsWith(codigo, ignoreCase = true)) nombre else codigo + " · " + nombre

/**
 * Resumen listo para pegar en WhatsApp: los 10 locales más complicados.
 *
 * Con el filtro de Negativos activo el mensaje habla solo de negativos
 * (sin quiebres ni "registros"): en ese momento ese es el foco que se
 * quiere mostrar a los mercaderistas.
 */
internal fun mensajeCompartir(
    result: StockResult,
    filtros: StockFilters,
    titulo: String? = null,
): String {
    val items = result.items
    val negativos = items.count { it.stockUnits < 0.0 }
    val quiebres = items.count { estadoDe(it) == EstadoTipo.Quiebre }
    val porVerificar = items.count {
        validacionNegativo(it) == ValidacionNegativo.CONTRADICE
    }
    val peores = items.groupBy { it.storeCode to it.storeName }
        .map { (clave, lista) ->
            LocalGrave(
                codigo = clave.first,
                nombre = clave.second,
                negativos = lista.count { it.stockUnits < 0.0 },
                quiebres = lista.count { estadoDe(it) == EstadoTipo.Quiebre },
            )
        }
        .sortedWith(
            compareByDescending<LocalGrave> { it.negativos }.thenByDescending { it.quiebres },
        )
        .take(10)

    val contexto = titulo ?: listOfNotNull(
        filtros.ruta.takeIf { it.isNotBlank() }?.let { "ruta " + it },
        filtros.local.takeIf { it.isNotBlank() },
        filtros.marca.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    val localesConNegativos = items
        .filter { it.stockUnits < 0.0 }
        .map { it.storeCode }
        .distinct()
        .size

    return buildString {
        appendLine("Stock " + contexto.ifBlank { "RM" })
        result.maxSnapshot?.let { appendLine("Datos de KPI One al " + fechaCorta(it)) }
        if (filtros.soloNegativos) {
            appendLine(
                plural(negativos, "negativo", "negativos") + " en " +
                    plural(localesConNegativos, "local", "locales"),
            )
            if (porVerificar > 0) {
                appendLine(
                    plural(porVerificar, "negativo", "negativos") +
                        " con OSA sí: revisar el stock (puede estar desactualizado).",
                )
            }
            if (peores.any { it.negativos > 0 }) {
                appendLine()
                appendLine("Locales con más negativos:")
                peores.filter { it.negativos > 0 }.forEach { local ->
                    append("• ").append(etiquetaLocal(local.codigo, local.nombre))
                    append(": ").append(plural(local.negativos, "negativo", "negativos"))
                    appendLine()
                }
            }
        } else {
            appendLine(
                plural(items.size, "registro", "registros") + " · " +
                    plural(quiebres, "quiebre", "quiebres") + " · " +
                    plural(negativos, "negativo", "negativos"),
            )
            if (peores.isNotEmpty()) {
                appendLine()
                appendLine("Locales con más problemas:")
                peores.forEach { local ->
                    append("• ").append(etiquetaLocal(local.codigo, local.nombre))
                    append(": ").append(plural(local.quiebres, "quiebre", "quiebres"))
                    if (local.negativos > 0) {
                        append(", ").append(plural(local.negativos, "negativo", "negativos"))
                    }
                    appendLine()
                }
            }
        }
    }.trim()
}

internal fun plural(cantidad: Int, singular: String, plural: String): String =
    cantidad.toString() + " " + if (cantidad == 1) singular else plural

private fun resumenTexto(result: StockResult): String = buildString {
    appendLine("Resumen de stock")
    appendLine("Registros: " + result.items.size)
    appendLine("Productos: " + result.uniqueProducts)
    appendLine("Locales: " + result.uniqueLocales)
    appendLine("Quiebres: " + result.quiebres)
    result.maxSnapshot?.let { appendLine("Datos al: " + fechaCorta(it)) }
}

// ── Previews ───────────────────────────────────────────────────────
