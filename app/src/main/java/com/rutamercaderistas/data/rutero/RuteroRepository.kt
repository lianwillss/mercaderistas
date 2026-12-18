package com.rutamercaderistas.data.rutero

import com.rutamercaderistas.domain.model.RouteStats
import com.rutamercaderistas.data.local.EanProductDao
import com.rutamercaderistas.domain.model.ClienteInfo
import timber.log.Timber
import com.rutamercaderistas.domain.model.brandVisitDays
import com.rutamercaderistas.domain.model.sortedForDisplay
import com.rutamercaderistas.domain.model.DiaSemana
import com.rutamercaderistas.domain.model.EntradaRuta
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.domain.model.toNaturalCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RuteroRepository: Maneja únicamente los datos de la ruta ACTIVA.
 */
@Singleton
class RuteroRepository @Inject constructor(
    private val eanProductDao: EanProductDao,
) {
    private val _entriesFlow = MutableStateFlow<List<EntradaRuta>>(emptyList())
    val entriesFlow: StateFlow<List<EntradaRuta>> = _entriesFlow.asStateFlow()

    private var activeRuteroName: String? = null
    private var cachedStats: RouteStats? = null

    /**
     * Establece los datos de la ruta seleccionada.
     */
    suspend fun setEntries(entries: List<EntradaRuta>, ruteroName: String) {
        activeRuteroName = ruteroName
        val normalized = entries.map { e ->
            e.copy(codigo = e.codigo.trim(), local = e.local.trim())
        }
        _entriesFlow.value = normalized
        cachedStats = computeStats(normalized)
        Timber.d("ROUTE_LOADED: %s con %d registros", ruteroName, normalized.size)
    }

    fun getActiveRuteroName() = activeRuteroName

    fun clear() {
        activeRuteroName = null
        cachedStats = null
        _entriesFlow.value = emptyList()
        Timber.d("REPOSITORY_CLEARED: Memoria del repositorio vaciada")
    }

    /**
     * Procesa los locales para el día seleccionado de la ruta activa.
     */
    fun getLocalesForDay(dia: DiaSemana): List<LocalDelDia> {
        val allEntries = _entriesFlow.value
        if (allEntries.isEmpty()) return emptyList()

        return allEntries
            .filter { isAssignedForDay(it, dia) }
            .groupBy { it.codigo.uppercase() + it.local.uppercase() }
            .map { (_, entries) ->
                val first = entries.first()
                LocalDelDia(
                    codigo = first.codigo,
                    local = first.local.toNaturalCase(),
                    direccion = first.direccion.toNaturalCase(),
                    rutero = first.rutero,
                    cadena = first.cadena,
                    formato = first.formato,
                    region = first.region,
                    comuna = first.comuna,
                    clientes = entries.map { entry ->
                        ClienteInfo(
                            nombre = entry.cliente,
                            esPrioritaria = entry.esPrioritaria,
                            frecuencia = entry.frecuencia
                        )
                    }.sortedForDisplay(),
                    marcasDias = brandVisitDays(entries),
                )
            }
    }

    private fun isAssignedForDay(entry: EntradaRuta, dia: DiaSemana): Boolean {
        return when (dia) {
            DiaSemana.LUNES -> entry.lunes
            DiaSemana.MARTES -> entry.martes
            DiaSemana.MIERCOLES -> entry.miercoles
            DiaSemana.JUEVES -> entry.jueves
            DiaSemana.VIERNES -> entry.viernes
            DiaSemana.SABADO -> entry.sabado
            DiaSemana.DOMINGO -> entry.domingo
        }
    }

    fun hasAnyVisitOnDay(dia: DiaSemana): Boolean {
        return _entriesFlow.value.any { isAssignedForDay(it, dia) }
    }

    suspend fun getStats(): RouteStats {
        return cachedStats ?: computeStats(_entriesFlow.value).also { cachedStats = it }
    }

    fun getAllLocales(): List<LocalDelDia> {
        val allEntries = _entriesFlow.value
        if (allEntries.isEmpty()) return emptyList()
        return allEntries
            .groupBy { it.codigo.uppercase() + it.local.uppercase() }
            .map { (_, entries) ->
                val first = entries.first()
                LocalDelDia(
                    codigo = first.codigo,
                    local = first.local.toNaturalCase(),
                    direccion = first.direccion.toNaturalCase(),
                    rutero = first.rutero,
                    cadena = first.cadena,
                    formato = first.formato,
                    region = first.region,
                    comuna = first.comuna,
                    clientes = entries.map { entry ->
                        ClienteInfo(
                            nombre = entry.cliente,
                            esPrioritaria = entry.esPrioritaria,
                            frecuencia = entry.frecuencia,
                        )
                    }.sortedForDisplay(),
                    marcasDias = brandVisitDays(entries),
                )
            }
    }

    private suspend fun computeStats(entries: List<EntradaRuta>): RouteStats {
        val localesUnicos = entries.distinctBy { it.codigo.uppercase() + it.local.uppercase() }.size
        val marcasTotales = entries.distinctBy { it.cliente }.size
        val totalCodEan = eanProductDao.countValidEan()
        return RouteStats(localesUnicos, marcasTotales, entries.size, totalCodEan)
    }

}
