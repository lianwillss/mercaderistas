package com.rutamercaderistas.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.rutamercaderistas.data.jumbo.JumboOfertasRepository
import com.rutamercaderistas.data.novedades.NovedadesRepository
import com.rutamercaderistas.data.preferences.PreferencesRepository
import com.rutamercaderistas.data.stock.remote.KpiOneClient
import com.rutamercaderistas.data.rutero.RuteroManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/**
 * Cada hora: ofertas de Jumbo (si ya hubo una descarga) y novedades de KPI One, con aviso local si hay algo nuevo.
 * Un fallo de una no frena a la otra ni reintenta: la siguiente ejecución lo vuelve a intentar.
 */
@HiltWorker
class ExtrasRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val jumbo: JumboOfertasRepository,
    private val novedades: NovedadesRepository,
    private val kpi: KpiOneClient,
    private val ruteroManager: RuteroManager,
    private val preferencesRepository: PreferencesRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            val ruta = preferencesRepository.getSelectedRoute()
            if (!ruta.isNullOrBlank()) {
                val marcas = ruteroManager.loadRoute(ruta)
                    .map { it.clienteLimpio }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                jumbo.actualizarEnFondo(marcas)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "ExtrasRefreshWorker: ofertas Jumbo")
        }
        try {
            if (kpi.puedeEntrar()) novedades.actualizar(avisar = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "ExtrasRefreshWorker: novedades")
        }
        return Result.success()
    }
}
