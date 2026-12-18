package com.rutamercaderistas.viewmodel

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rutamercaderistas.Constants
import com.rutamercaderistas.R
import com.rutamercaderistas.data.network.ConnectivityObserver
import com.rutamercaderistas.data.network.downloadBytes
import com.rutamercaderistas.data.network.sha256Hex
import com.rutamercaderistas.data.promotions.PromotionRepository
import timber.log.Timber
import com.rutamercaderistas.data.result.SyncResult
import com.rutamercaderistas.data.result.messageOrNull
import com.rutamercaderistas.pdf.BrandReference
import com.rutamercaderistas.domain.model.DiaSemana
import com.rutamercaderistas.domain.model.EntradaRuta
import com.rutamercaderistas.data.rutero.RutaHoyNotifier
import com.rutamercaderistas.data.rutero.RuteroManager
import com.rutamercaderistas.data.rutero.RuteroRepository
import com.rutamercaderistas.util.StringProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface SyncState {
    data object Idle : SyncState
    data class Syncing(val phase: String? = null) : SyncState
}

data class PlanillaChanges(
    val added: List<String> = emptyList(),
    val removed: List<String> = emptyList(),
    val moved: List<MovedLocales> = emptyList(),
    val changedAddress: List<AddressChange> = emptyList(),
    val changedBrands: List<BrandChange> = emptyList(),
    val affectsToday: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = added.isEmpty() && removed.isEmpty() && moved.isEmpty() &&
        changedAddress.isEmpty() && changedBrands.isEmpty() && affectsToday.isEmpty()
}

data class MovedLocales(
    val local: String,
    val fromDays: String,
    val toDays: String,
    val fromRoute: String = "",
    val toRoute: String = "",
)

data class AddressChange(
    val local: String,
    val oldAddress: String,
    val newAddress: String,
)

data class BrandChange(
    val local: String,
    val added: List<String> = emptyList(),
    val removed: List<String> = emptyList(),
)

/**
 * Diff puro y testeable entre planilla vieja y nueva.
 *
 * - added/removed: locales por clave código|local.
 * - moved: cambió el conjunto de días de visita (de los booleanos
 *   lunes..domingo, no del nombre de ruta) y/o la ruta.
 * - changedAddress/changedBrands: mismo local, cambió dirección o marcas.
 * - affectsToday: quitados o movidos-fuera que se visitaban hoy en la
 *   ruta activa.
 */
internal fun diffPlanilla(
    old: List<EntradaRuta>,
    new: List<EntradaRuta>,
    activeRoute: String? = null,
    today: DiaSemana? = null,
): PlanillaChanges {
    fun key(e: EntradaRuta) = e.codigo.uppercase() + "|" + e.local.uppercase()
    fun visitDays(entries: List<EntradaRuta>): Set<DiaSemana> = buildSet {
        if (entries.any { it.lunes }) add(DiaSemana.LUNES)
        if (entries.any { it.martes }) add(DiaSemana.MARTES)
        if (entries.any { it.miercoles }) add(DiaSemana.MIERCOLES)
        if (entries.any { it.jueves }) add(DiaSemana.JUEVES)
        if (entries.any { it.viernes }) add(DiaSemana.VIERNES)
        if (entries.any { it.sabado }) add(DiaSemana.SABADO)
        if (entries.any { it.domingo }) add(DiaSemana.DOMINGO)
    }
    fun routesOf(entries: List<EntradaRuta>): Set<String> =
        entries.map { it.rutero.trim() }.filter { it.isNotBlank() }.toSet()
    fun daysLabel(days: Set<DiaSemana>): String =
        DiaSemana.todos().filter { it in days }.joinToString(", ") { it.abreviacion }
    fun visitsToday(entries: List<EntradaRuta>): Boolean {
        if (today == null) return false
        val inRoute = activeRoute == null || entries.any { it.rutero.trim().equals(activeRoute.trim(), ignoreCase = true) }
        if (!inRoute) return false
        return entries.any { it.visitaEl(today) }
    }

    val oldMap = old.groupBy(::key)
    val newMap = new.groupBy(::key)

    val added = newMap.keys.subtract(oldMap.keys)
        .mapNotNull { newMap[it]?.firstOrNull()?.local }.filter { it.isNotBlank() }
    val removedKeys = oldMap.keys.subtract(newMap.keys)
    val removed = removedKeys
        .mapNotNull { oldMap[it]?.firstOrNull()?.local }.filter { it.isNotBlank() }

    val moved = mutableListOf<MovedLocales>()
    val changedAddress = mutableListOf<AddressChange>()
    val changedBrands = mutableListOf<BrandChange>()
    for (k in newMap.keys.intersect(oldMap.keys)) {
        val oldEntries = oldMap[k].orEmpty()
        val newEntries = newMap[k].orEmpty()
        val oldDays = visitDays(oldEntries)
        val newDays = visitDays(newEntries)
        val oldRoutes = routesOf(oldEntries)
        val newRoutes = routesOf(newEntries)
        val name = newEntries.firstOrNull()?.local ?: oldEntries.firstOrNull()?.local ?: ""
        if (oldDays != newDays || oldRoutes != newRoutes) {
            moved.add(
                MovedLocales(
                    local = name,
                    fromDays = daysLabel(oldDays),
                    toDays = daysLabel(newDays),
                    fromRoute = oldRoutes.sorted().joinToString(", "),
                    toRoute = newRoutes.sorted().joinToString(", "),
                )
            )
        }
        val oldAddr = oldEntries.firstOrNull()?.direccion?.trim().orEmpty()
        val newAddr = newEntries.firstOrNull()?.direccion?.trim().orEmpty()
        if (oldAddr.isNotBlank() && newAddr.isNotBlank() && !oldAddr.equals(newAddr, ignoreCase = true)) {
            changedAddress.add(AddressChange(local = name, oldAddress = oldAddr, newAddress = newAddr))
        }
        val oldBrands = oldEntries.map { it.cliente.trim() }.filter { it.isNotBlank() }.toSet()
        val newBrands = newEntries.map { it.cliente.trim() }.filter { it.isNotBlank() }.toSet()
        val addedBrands = (newBrands - oldBrands).sorted()
        val removedBrands = (oldBrands - newBrands).sorted()
        if (addedBrands.isNotEmpty() || removedBrands.isNotEmpty()) {
            changedBrands.add(BrandChange(local = name, added = addedBrands, removed = removedBrands))
        }
    }

    val affectsToday = mutableListOf<String>()
    if (today != null) {
        for (k in removedKeys) {
            val entries = oldMap[k].orEmpty()
            if (visitsToday(entries)) {
                entries.firstOrNull()?.local?.takeIf { it.isNotBlank() }?.let { affectsToday.add(it) }
            }
        }
        for (k in newMap.keys.intersect(oldMap.keys)) {
            val oldEntries = oldMap[k].orEmpty()
            val newEntries = newMap[k].orEmpty()
            if (visitsToday(oldEntries) && !visitsToday(newEntries)) {
                (newEntries.firstOrNull() ?: oldEntries.firstOrNull())?.local
                    ?.takeIf { it.isNotBlank() }?.let { affectsToday.add(it) }
            }
        }
    }

    return PlanillaChanges(
        added = added,
        removed = removed,
        moved = moved,
        changedAddress = changedAddress,
        changedBrands = changedBrands,
        affectsToday = affectsToday.distinct(),
    )
}

private fun EntradaRuta.visitaEl(dia: DiaSemana): Boolean = when (dia) {
    DiaSemana.LUNES -> lunes
    DiaSemana.MARTES -> martes
    DiaSemana.MIERCOLES -> miercoles
    DiaSemana.JUEVES -> jueves
    DiaSemana.VIERNES -> viernes
    DiaSemana.SABADO -> sabado
    DiaSemana.DOMINGO -> domingo
}

@Stable
data class SyncUiState(
    val isOnline: Boolean = false,
    val state: SyncState = SyncState.Idle,
    val snackbarMessage: String? = null,
    val syncError: String? = null,
    val syncChanges: PlanillaChanges? = null,
) {
    val isSyncing: Boolean get() = state is SyncState.Syncing
    val syncPhase: String? get() = (state as? SyncState.Syncing)?.phase
}

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val strings: StringProvider,
    private val connectivity: ConnectivityObserver,
    private val rutaHoyNotifier: RutaHoyNotifier,
    private val ruteroManager: RuteroManager,
    private val repository: RuteroRepository,
    private val promotionRepository: PromotionRepository,
    private val brandReference: BrandReference,
    private val preferencesRepository: com.rutamercaderistas.data.preferences.PreferencesRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SyncUiState())
    val state: StateFlow<SyncUiState> = _state.asStateFlow()

    private var syncJob: kotlinx.coroutines.Job? = null

    init {
        _state.value = _state.value.copy(isOnline = connectivity.isOnline())
        viewModelScope.launch {
            connectivity.observe().collect { online ->
                _state.value = _state.value.copy(isOnline = online)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        syncJob?.cancel()
    }

    fun syncFromDrive() {
        syncJob?.cancel()
        _state.value = _state.value.copy(state = SyncState.Syncing(), syncError = null, syncChanges = null)
        syncJob = viewModelScope.launch {
            val result = performDriveSync()
            _state.value = _state.value.copy(state = SyncState.Idle)
            result.messageOrNull()?.let { msg ->
                _state.value = _state.value.copy(syncError = msg)
            }
        }
    }

    private suspend fun performDriveSync(): SyncResult<Boolean> {
        return ruteroManager.withSyncLock {
            withContext(Dispatchers.IO) {
            try {
                // Marcar la revisión (haya cambios o no) para "Última revisión" en Ajustes.
                try { preferencesRepository.setLastSyncCheck(System.currentTimeMillis()) } catch (_: Exception) {}
                val oldEntries = ruteroManager.loadAllEntries()
                val activeRoute = repository.getActiveRuteroName()
                // Nota: antes había un gate por ETag vía HEAD, pero el export de
                // Google no garantiza ETag fresco (el HEAD no sigue redirects ni
                // lleva cache-buster) y producía falsos "sin cambios" sin llegar
                // al hash. La única compuerta confiable es el SHA-256 post-descarga.
                _state.value = _state.value.copy(state = SyncState.Syncing(phase = strings.get(R.string.sync_descargando)))
                val cacheBustedUrl = "${Constants.DRIVE_EXPORT_URL}&ts=${System.currentTimeMillis()}"
                val bytes = downloadWithRetries(cacheBustedUrl)
                    ?: return@withContext SyncResult.Error(
                        if (!_state.value.isOnline) strings.get(R.string.sync_sin_internet)
                        else strings.get(R.string.sync_error_drive)
                    ).also {
                        _state.value = _state.value.copy(state = SyncState.Idle)
                    }

                _state.value = _state.value.copy(state = SyncState.Syncing(phase = strings.get(R.string.sync_procesando)))
                // Hash incremental: si el contenido no cambió, no re-procesar
                val lastHash = try { preferencesRepository.getLastSyncHash() } catch (_: Exception) { null }
                val currentHash = sha256Hex(bytes)
                if (lastHash != null && currentHash != null && lastHash == currentHash) {
                    _state.value = _state.value.copy(state = SyncState.Idle)
                    return@withContext SyncResult.NoChange
                }
                if (!ruteroManager.saveMasterExcel(bytes)) {
                    _state.value = _state.value.copy(state = SyncState.Idle)
                    return@withContext SyncResult.Error(strings.get(R.string.sync_error_excel))
                }

                completeCommittedSync(oldEntries, activeRoute, currentHash)
            } catch (e: Exception) {
                _state.value = _state.value.copy(state = SyncState.Idle)
                SyncResult.Error(e.message ?: strings.get(R.string.sync_error_general))
            }
            }
        }
    }

    private suspend fun completeCommittedSync(
        oldEntries: List<EntradaRuta>,
        activeRoute: String?,
        currentHash: String?,
    ): SyncResult<Boolean> {
        _state.value = _state.value.copy(state = SyncState.Syncing(phase = strings.get(R.string.sync_indexando)))
        if (!ruteroManager.createIndex()) {
            _state.value = _state.value.copy(state = SyncState.Idle)
            return SyncResult.Error(strings.get(R.string.sync_error_excel))
        }
        try { preferencesRepository.setLastSyncTime(System.currentTimeMillis()) } catch (_: Exception) {}

        // Only mark the source as committed after the file and Room index are valid.
        // Se guarda solo el hash: el ETag vía HEAD ya no se usa (ver performDriveSync).
        if (currentHash != null) {
            try { preferencesRepository.setLastSyncHash(currentHash) } catch (_: Exception) {}
        }

        _state.value = _state.value.copy(state = SyncState.Syncing(phase = strings.get(R.string.sync_actualizando_promos)))
        promotionRepository.refresh()
        val newEntries = ruteroManager.loadAllEntries()
        val changes = if (oldEntries.isEmpty()) {
            PlanillaChanges()
        } else {
            computePlanillaChanges(oldEntries, newEntries, activeRoute, todayDia())
        }
        if (!changes.isEmpty) {
            preferencesRepository.addSyncHistoryEntry(
                com.rutamercaderistas.data.preferences.SyncHistoryEntry(
                    timestamp = System.currentTimeMillis(),
                    summary = changesSummary(changes),
                )
            )
            if (changes.affectsToday.isNotEmpty()) {
                rutaHoyNotifier.avisar(changes.affectsToday)
            }
        }
        _state.value = _state.value.copy(state = SyncState.Idle, syncChanges = changes)
        return SyncResult.Success(true)
    }

    fun syncFromDriveWithRouteReload(currentRoute: String?) {
        syncJob?.cancel()
        _state.value = _state.value.copy(state = SyncState.Syncing(), syncError = null, syncChanges = null)
        syncJob = viewModelScope.launch {
            val result = performDriveSync()
            applyDriveSyncResult(result, currentRoute)
        }
    }

    /**
     * Chequeo automático silencioso al abrir la app: si pasó el intervalo mínimo
     * desde el último sync y hay conexión, corre el mismo flujo manual. Sin
     * cambios reales queda en Idle sin snackbar; con cambios muestra el aviso
     * habitual y recarga la ruta activa.
     */
    fun autoSyncIfStale(currentRoute: String?) {
        if (currentRoute.isNullOrBlank() || !_state.value.isOnline) return
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            val last = try { preferencesRepository.getLastSyncTime() } catch (_: Exception) { 0L }
            if (!shouldAutoSync(last, System.currentTimeMillis())) return@launch
            _state.value = _state.value.copy(state = SyncState.Syncing(), syncError = null, syncChanges = null)
            val result = performDriveSync()
            applyDriveSyncResult(result, currentRoute)
        }
    }

    /**
     * Decisión pura del throttle de auto-sync, testeable en JVM.
     * Solo corre si alguna vez hubo un sync previo y venció el intervalo.
     */
    internal fun shouldAutoSync(
        lastSyncTime: Long,
        now: Long = System.currentTimeMillis(),
        minIntervalMs: Long = Constants.AUTO_SYNC_MIN_INTERVAL_MS,
    ): Boolean {
        if (lastSyncTime <= 0L) return false
        if (now < lastSyncTime) return false
        return now - lastSyncTime >= minIntervalMs
    }

    private suspend fun applyDriveSyncResult(result: SyncResult<Boolean>, currentRoute: String?) {
        when (result) {
            is SyncResult.Success -> {
                val index = ruteroManager.loadIndex()
                val routeToLoad = if (currentRoute != null && index.contains(currentRoute)) {
                    currentRoute
                } else {
                    index.firstOrNull()
                }
                if (routeToLoad != null) {
                    val entries = ruteroManager.loadRoute(routeToLoad)
                    if (entries.isNotEmpty()) {
                        repository.clear()
                        repository.setEntries(entries, routeToLoad)
                    }
                }
                _state.value = _state.value.copy(
                    state = SyncState.Idle,
                    snackbarMessage = strings.get(R.string.sync_datos_actualizados),
                )
            }
            is SyncResult.Error -> {
                _state.value = _state.value.copy(
                    state = SyncState.Idle,
                    syncError = result.message,
                )
            }
            is SyncResult.NoChange -> {
                _state.value = _state.value.copy(state = SyncState.Idle)
            }
            is SyncResult.Offline -> {
                _state.value = _state.value.copy(
                    state = SyncState.Idle,
                    syncError = strings.get(R.string.sync_sin_conexion),
                )
            }
        }
    }

    fun clearSnackbar() {
        _state.value = _state.value.copy(snackbarMessage = null)
    }

    fun clearChanges() {
        _state.value = _state.value.copy(syncChanges = null)
    }

    private fun changesSummary(changes: PlanillaChanges): String {
        return buildList {
            if (changes.added.isNotEmpty()) add(strings.get(R.string.sync_cambios_agregados, changes.added.size))
            if (changes.removed.isNotEmpty()) add(strings.get(R.string.sync_cambios_eliminados, changes.removed.size))
            if (changes.moved.isNotEmpty()) add(strings.get(R.string.sync_cambios_movidos, changes.moved.size))
            if (changes.changedAddress.isNotEmpty()) {
                add(strings.get(R.string.sync_cambios_direcciones, changes.changedAddress.size))
            }
            if (changes.changedBrands.isNotEmpty()) {
                add(strings.get(R.string.sync_cambios_marcas, changes.changedBrands.size))
            }
        }.joinToString(" · ")
    }

    internal fun computePlanillaChanges(
        old: List<EntradaRuta>,
        new: List<EntradaRuta>,
        activeRoute: String? = null,
        today: DiaSemana? = null,
    ): PlanillaChanges = diffPlanilla(old, new, activeRoute, today)

    private fun todayDia(): DiaSemana = when (java.time.LocalDate.now().dayOfWeek) {
        java.time.DayOfWeek.MONDAY -> DiaSemana.LUNES
        java.time.DayOfWeek.TUESDAY -> DiaSemana.MARTES
        java.time.DayOfWeek.WEDNESDAY -> DiaSemana.MIERCOLES
        java.time.DayOfWeek.THURSDAY -> DiaSemana.JUEVES
        java.time.DayOfWeek.FRIDAY -> DiaSemana.VIERNES
        java.time.DayOfWeek.SATURDAY -> DiaSemana.SABADO
        else -> DiaSemana.DOMINGO
    }

    private suspend fun downloadWithRetries(url: String, retries: Int = Constants.MAX_RETRIES): ByteArray? {
        return withContext(Dispatchers.IO) {
            var attempt = 0
            var lastError: Exception? = null
            while (attempt < retries) {
                val result = downloadBytes(
                    url = url,
                    connectTimeout = Constants.CONNECT_TIMEOUT_MS,
                    readTimeout = Constants.READ_TIMEOUT_MS,
                )
                result.onSuccess { return@withContext it }
                result.onFailure { lastError = it as? Exception ?: Exception(it) }
                attempt++
                if (attempt >= retries) {
                    Timber.w(lastError, "downloadBytes agotó %d intentos", retries)
                    return@withContext null
                }
                kotlinx.coroutines.delay(Constants.RETRY_BACKOFF_MS * (1 shl attempt))
            }
            null
        }
    }

    private fun convertDriveUrl(url: String): String {
        return when {
            url.contains("/file/d/") -> {
                val id = url.substringAfter("/file/d/").substringBefore("/")
                "https://drive.google.com/uc?export=download&id=$id"
            }
            url.contains("/spreadsheets/d/") -> {
                val id = url.substringAfter("/spreadsheets/d/").substringBefore("/")
                "https://docs.google.com/spreadsheets/d/$id/export?format=xlsx"
            }
            else -> url
        }
    }
}
