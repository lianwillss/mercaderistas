package com.rutamercaderistas.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.work.WorkInfo
import com.rutamercaderistas.data.local.EanCodigo
import com.rutamercaderistas.data.local.EanProductDao
import com.rutamercaderistas.data.local.EanSkuLookup
import com.rutamercaderistas.data.stock.CachedStock
import com.rutamercaderistas.data.stock.StockCache
import com.rutamercaderistas.data.stock.StockCatalog
import com.rutamercaderistas.data.stock.StockFilters
import com.rutamercaderistas.data.stock.StockRepository
import com.rutamercaderistas.data.stock.StockResult
import com.rutamercaderistas.data.stock.StockSource
import com.rutamercaderistas.data.stock.search.StockBusquedas
import com.rutamercaderistas.data.stock.search.StockSearchHistory
import com.rutamercaderistas.data.stock.search.TipoBusquedaStock
import com.rutamercaderistas.data.stock.StockStatus
import com.rutamercaderistas.data.preferences.PreferencesRepository
import com.rutamercaderistas.data.stock.sync.StockSyncPhase
import com.rutamercaderistas.data.stock.sync.StockSyncProgress
import com.rutamercaderistas.data.stock.sync.StockSyncRequest
import com.rutamercaderistas.data.stock.sync.StockSyncScheduler
import com.rutamercaderistas.data.stock.sync.StockUpdater
import com.rutamercaderistas.data.stock.conLocal
import com.rutamercaderistas.data.stock.conMarca
import com.rutamercaderistas.data.stock.conRuta
import com.rutamercaderistas.data.stock.search.construirStockResult
import com.rutamercaderistas.data.stock.hayCriterio
import com.rutamercaderistas.data.stock.search.ordenarStock
import com.rutamercaderistas.data.stock.remote.KpiOneClient
import com.rutamercaderistas.data.stock.remote.KpiSessionStore
import com.rutamercaderistas.data.stock.remote.SessionExpiredException
import com.rutamercaderistas.data.ean.EanCatalogSyncer
import com.rutamercaderistas.worker.StockSyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

data class StockUiState(
    val catalog: StockCatalog = StockCatalog(),
    val result: StockResult = StockResult(),
    val status: StockStatus = StockStatus.Idle,
    val isDemo: Boolean = false,
    val hasSession: Boolean = true,
    val fechaDatos: String? = null,
    /** Instante ISO en que se generó el snapshot; alimenta "Actualizado hoy 07:21". */
    val generadoEn: String? = null,
    /** Fecha del stock descargado (respaldo); puede ser más vieja que [fechaDatos]. */
    val fechaDescargado: String? = null,
    val actualizando: Boolean = false,
    val mensajeActualizacion: String? = null,
    val actualizacionError: Boolean = false,
    val progreso: StockSyncProgress? = null,
    /** Si la última consulta fue en vivo o contra el snapshot. */
    val fuente: StockSource = StockSource.SNAPSHOT,
    /** Instante ISO de la última consulta en vivo. */
    val consultadoEn: String? = null,
    /** Hay una consulta nueva en curso y se conserva la lista anterior. */
    val refrescando: Boolean = false,
    /** 0f..1f real de la carga actual; null cuando no hay barra que mostrar. */
    val progresoCarga: Float? = null,
    /** true durante el breve "Stock actualizado · 100%". */
    val progresoCompleto: Boolean = false,
    /** La consulta en vivo se cortó por el tope de páginas. */
    val truncado: Boolean = false,
    /** Se están cruzando los negativos con la OSA de la última visita. */
    val osaEnCurso: Boolean = false,
    /** Aviso cuando se cayó al snapshot por falta de red o error. */
    val aviso: String? = null,
    /** EAN válido escrito o escaneado que no está en el catálogo EAN. */
    val eanNoEncontrado: String? = null,
    /** Pull-to-refresh en curso (no es lo mismo que una búsqueda con caché). */
    val pullRefresh: Boolean = false,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class StockViewModel @Inject constructor(
    private val repo: StockRepository,
    private val cookies: KpiSessionStore,
    private val updater: StockUpdater,
    private val prefs: PreferencesRepository,
    private val scheduler: StockSyncScheduler,
    private val client: KpiOneClient,
    private val stockCache: StockCache,
    private val eanDao: EanProductDao,
    private val eanSyncer: EanCatalogSyncer,
    private val historialStore: StockSearchHistory,
) : ViewModel() {

    private val _filters = MutableStateFlow(StockFilters())
    val filters: StateFlow<StockFilters> = _filters.asStateFlow()

    private val _state = MutableStateFlow(StockUiState())
    val state: StateFlow<StockUiState> = _state.asStateFlow()

    /** Selecciones de Local/Ruta/Marca persistidas: alimenta "Recientes" y el desempate. */
    private val _historial = MutableStateFlow(StockBusquedas())
    val historial: StateFlow<StockBusquedas> = _historial.asStateFlow()

    private var trabajoActual: UUID? = null
    private var ultimoTerminado: UUID? = null
    /** Última búsqueda resuelta contra la fuente; evita repetir la misma consulta. */
    private var ultimaConsulta: StockFilters? = null

    /** Filtros de las filas que están en pantalla (pueden venir de la caché). */
    private var filtrosMostrados: StockFilters? = null

    /** Consulta que está en vuelo para no dispararla dos veces. */
    private var consultaEnCurso: StockFilters? = null

    /** Cuándo se actualizaron por última vez las filas mostradas. */
    private var ultimaCargaEn = 0L

    /** Última fecha de datos vista en KPI One: una respuesta en vivo sin filas no trae ninguna. */
    private var fechaEnVivo: String? = null

    /** Descarta respuestas viejas si se dispararon dos búsquedas a la vez. */
    private var generacionConsulta = 0

    init {
        // El historial se observa para "Recientes" y para el desempate por uso.
        viewModelScope.launch {
            historialStore.busquedas.collect { _historial.value = it }
        }
        // Recuerda la última búsqueda y, si hay caché en disco, la pinta de
        // inmediato. Después el flujo de filtros pide la versión nueva.
        viewModelScope.launch {
            val local = prefs.getStockLocal()
            val marca = prefs.getStockMarca()
            val ruta = prefs.getStockRuta()
            val sku = prefs.getStockSku()
            val filtros = StockFilters(local = local, marca = marca, ruta = ruta, sku = sku)
            val cache = withContext(Dispatchers.IO) { stockCache.load() }
            val mostroCache = cache != null &&
                filtros.hayCriterio &&
                cache.coincide(filtros)
            if (mostroCache) {
                mostrarCache(cache, filtros)
            } else if (local.isNotBlank() || marca.isNotBlank() ||
                ruta.isNotBlank() || sku.isNotBlank()
            ) {
                _filters.update { it.copy(local = local, marca = marca, ruta = ruta, sku = sku) }
            }
        }
        viewModelScope.launch {
            _filters.debounce(600).collect { filtros ->
                prefs.setStockFilters(filtros.local, filtros.marca, filtros.ruta, filtros.sku)
            }
        }

        // Al abrir, la app intenta entrar sola: el usuario no debería tocar nada.
        viewModelScope.launch {
            if (_state.value.result.items.isEmpty()) {
                _state.update { it.copy(status = StockStatus.Loading) }
            }
            val listo = runCatching { repo.ensureSession() }.getOrDefault(false)
            _state.update { it.copy(hasSession = listo) }
            if (listo) {
                cargarCatalogo()
            } else if (_state.value.result.items.isEmpty()) {
                _state.update { it.copy(status = StockStatus.SinSesion) }
            }
        }
        // Cambios posteriores: login manual de respaldo o sesión que expira.
        // El snapshot local no depende de la cookie; solo el modo en vivo.
        if (repo.requiereSesion) {
            viewModelScope.launch {
                cookies.hasSession.drop(1).collect { haySesion ->
                    _state.update { it.copy(hasSession = haySesion) }
                    if (!haySesion) {
                        _state.update {
                            it.copy(status = StockStatus.SinSesion, result = StockResult())
                        }
                    } else if (_state.value.status == StockStatus.SinSesion) {
                        cargarCatalogo()
                        cargar(_filters.value)
                    }
                }
            }
        }
        viewModelScope.launch {
            // El debounce evita una consulta por tecla al escribir el SKU y
            // collectLatest cancela la búsqueda anterior si el usuario sigue
            // escribiendo: con red no conviene encolar consultas viejas.
            _filters
                .debounce(300)
                .distinctUntilChanged()
                .collectLatest { filtros -> cargar(filtros) }
        }
        observarTrabajo()
    }

    /**
     * La barra no se alimenta de un contador local: se reengancha al WorkInfo
     * para que siga viva aunque se rote la pantalla o se apague la app.
     */
    private fun observarTrabajo() {
        viewModelScope.launch {
            scheduler.observar().collect { infos ->
                // La lista puede traer generaciones viejas del mismo nombre.
                // Priorizamos la que está activa; si no, la que arrancamos.
                val info = infos.firstOrNull {
                    it.state == WorkInfo.State.RUNNING ||
                        it.state == WorkInfo.State.ENQUEUED ||
                        it.state == WorkInfo.State.BLOCKED
                } ?: infos.firstOrNull { it.id == trabajoActual }
                    ?: infos.lastOrNull()
                    ?: return@collect
                // Si el trabajo ya existía, KEEP conserva el id viejo: al verlo
                // corriendo adoptamos ese id para no confundirlo con un
                // SUCCEEDED viejo que quedó en la cola de WorkManager.
                if (info.state == WorkInfo.State.ENQUEUED ||
                    info.state == WorkInfo.State.RUNNING ||
                    info.state == WorkInfo.State.BLOCKED
                ) {
                    trabajoActual = info.id
                }
                val esActual = info.id == trabajoActual
                when (info.state) {
                    WorkInfo.State.ENQUEUED,
                    WorkInfo.State.RUNNING,
                    WorkInfo.State.BLOCKED -> {
                        _state.update {
                            it.copy(
                                actualizando = true,
                                progreso = info.progress.aProgreso()
                                    ?: StockSyncProgress(StockSyncPhase.CONNECTING),
                                mensajeActualizacion = null,
                                actualizacionError = false,
                            )
                        }
                    }
                    WorkInfo.State.SUCCEEDED -> {
                        if (!esActual || info.id == ultimoTerminado) return@collect
                        ultimoTerminado = info.id
                        val filas = info.outputData.getInt(StockSyncWorker.KEY_ROWS, 0)
                        val locales = info.outputData.getInt(StockSyncWorker.KEY_LOCALES, 0)
                        val fallidos = info.outputData.getInt(StockSyncWorker.KEY_FAILED, 0)
                        repo.invalidarCache()
                        cargarCatalogo()
                        // El snapshot cambió: hay que releer aunque la consulta
                        // anterior tenga las mismas filas en pantalla.
                        cargar(_filters.value, force = true)
                        val mensaje = buildString {
                            append("Stock actualizado: ").append(filas).append(" filas · ")
                            append(locales).append(" locales")
                            if (fallidos > 0) append(" · ").append(fallidos).append(" sin datos")
                        }
                        _state.update {
                            it.copy(
                                actualizando = false,
                                progreso = null,
                                mensajeActualizacion = mensaje,
                                actualizacionError = false,
                            )
                        }
                    }
                    WorkInfo.State.FAILED -> {
                        if (!esActual || info.id == ultimoTerminado) return@collect
                        ultimoTerminado = info.id
                        val error = info.outputData.getString(StockSyncWorker.KEY_ERROR)
                            ?: "No se pudo actualizar el stock"
                        _state.update {
                            it.copy(
                                actualizando = false,
                                progreso = null,
                                mensajeActualizacion = error,
                                actualizacionError = true,
                            )
                        }
                    }
                    WorkInfo.State.CANCELLED -> {
                        if (!esActual) return@collect
                        _state.update {
                            it.copy(
                                actualizando = false,
                                progreso = null,
                                mensajeActualizacion = "Actualización cancelada",
                                actualizacionError = false,
                            )
                        }
                    }
                }
            }
        }
    }

    /** Genera el stock dentro de la app (KPI One directo). */
    fun iniciarActualizacion(force: Boolean = false) {
        if (_state.value.actualizando) return
        if (!client.puedeEntrar()) {
            _state.update {
                it.copy(
                    actualizando = false,
                    progreso = null,
                    mensajeActualizacion = "Falta configurar el acceso a KPI One en Ajustes.",
                    actualizacionError = true,
                )
            }
            return
        }
        val request = StockSyncRequest(
            rutas = emptySet(),
            force = force,
        )
        val id = runCatching { scheduler.start(request) }.getOrNull()
        if (id == null) {
            _state.update {
                it.copy(
                    actualizando = false,
                    progreso = null,
                    mensajeActualizacion = "No se pudo iniciar la actualización",
                    actualizacionError = true,
                )
            }
            return
        }
        trabajoActual = id
        _state.update {
            it.copy(
                actualizando = true,
                progreso = StockSyncProgress(StockSyncPhase.CONNECTING),
                mensajeActualizacion = null,
                actualizacionError = false,
            )
        }
    }

    fun cancelarActualizacion() {
        scheduler.cancel()
    }

    private fun androidx.work.Data.aProgreso(): StockSyncProgress? {
        val fase = getString(StockSyncWorker.KEY_PHASE) ?: return null
        val phase = runCatching { StockSyncPhase.valueOf(fase) }.getOrNull() ?: return null
        return StockSyncProgress(
            phase = phase,
            done = getInt(StockSyncWorker.KEY_DONE, 0),
            total = getInt(StockSyncWorker.KEY_TOTAL, 0),
            rows = getInt(StockSyncWorker.KEY_ROWS, 0),
            current = getString(StockSyncWorker.KEY_CURRENT).orEmpty(),
            failed = getInt(StockSyncWorker.KEY_FAILED, 0),
        )
    }

    /** Pinta la última búsqueda guardada mientras se pide la versión nueva. */
    private fun mostrarCache(cache: CachedStock, base: StockFilters) {
        // La caché guarda también el estado/orden con el que se consultó; si no,
        // al volver se mostraría sólo Disponible aunque el usuario estuviera en
        // Negativos, o al revés.
        val filtros = base.copy(
            estado = cache.estado,
            cobertura = cache.cobertura,
            validacion = cache.validacion,
            soloQuiebre = cache.soloQuiebre,
            soloNegativos = cache.soloNegativos,
            orden = cache.orden,
            modo = cache.modo,
        )
        val resultado = construirStockResult(
            base = cache.items,
            filtros = filtros,
            source = StockSource.CACHE,
            fetchedAt = cache.fetchedAt,
            total = cache.total,
            truncated = cache.truncated,
            osaConsultada = cache.osaConsultada,
        ).copy(
            // Los conteos de las tarjetas salen de la búsqueda sin filtrar por
            // estado; el subconjunto cacheado no alcanza para recalcularlos.
            conteoQuiebre = cache.conteoQuiebre,
            conteoBajo = cache.conteoBajo,
            conteoDisponible = cache.conteoDisponible,
            conteoNegativos = cache.conteoNegativos,
            conteoCritico = cache.conteoCritico,
            conteoCoberturaBaja = cache.conteoCoberturaBaja,
            conteoSano = cache.conteoSano,
            conteoSobrestock = cache.conteoSobrestock,
            conteoConfirmados = cache.conteoConfirmados,
            conteoContradicen = cache.conteoContradicen,
            conteoSinOsa = cache.conteoSinOsa,
        )
        filtrosMostrados = filtros
        ultimaCargaEn = cache.fetchedAt
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: 0L
        _state.update {
            it.copy(
                result = resultado,
                status = if (resultado.items.isEmpty()) StockStatus.Empty else StockStatus.Ready,
                // Queda girando hasta que el flujo de filtros resuelve la
                // consulta que revalida la caché.
                refrescando = true,
                progresoCarga = 0f,
                progresoCompleto = false,
                osaEnCurso = false,
                fuente = StockSource.CACHE,
                consultadoEn = cache.fetchedAt,
                truncado = cache.truncated,
                aviso = null,
                fechaDatos = resultado.maxSnapshot,
                generadoEn = cache.fetchedAt,
            )
        }
        // Después de pintar: el flujo de filtros dispara la revalidación.
        _filters.update { filtros }
    }

    private suspend fun cargarCatalogo() {
        // catalog() recorre locales x items (miles de comparaciones): en Main
        // congelaba la app al cambiar a la pestaña Stock.
        runCatching { withContext(Dispatchers.Default) { repo.catalog() } }
            .onSuccess { catalogo ->
                // Si ya hay filas (caché o búsqueda en vivo) o KPI One ya respondió,
                // no pisan su fecha con la del snapshot viejo.
                val conFecha = _state.value.let {
                    it.result.items.isNotEmpty() || it.fuente == StockSource.LIVE
                }
                val descargado = runCatching { repo.ultimaActualizacion() }.getOrNull()
                val generado = if (conFecha) null else {
                    runCatching { repo.generadoEn() }.getOrNull()
                }
                _state.update {
                    it.copy(
                        catalog = catalogo,
                        isDemo = repo.isDemo,
                        fechaDescargado = descargado,
                        fechaDatos = if (conFecha) it.fechaDatos else descargado,
                        generadoEn = if (conFecha) it.generadoEn else generado,
                    )
                }
            }
            .onFailure { error ->
                if (error is SessionExpiredException && _state.value.result.items.isEmpty()) {
                    _state.update { it.copy(status = StockStatus.SinSesion) }
                }
            }
    }

    private suspend fun cargar(filtros: StockFilters, force: Boolean = false) {
        // Cambiar sólo el orden no cambia las filas: se reordena en memoria,
        // sin consultar, sin skeleton y sin invalidar una búsqueda en curso.
        val previo = _state.value.result
        val conservar = mismaBase(filtrosMostrados, filtros) && previo.items.isNotEmpty()
        if (conservar && filtrosMostrados?.orden != filtros.orden && !force) {
            ultimaConsulta = filtros
            filtrosMostrados = filtros
            _state.update { estado ->
                estado.copy(
                    result = estado.result.copy(
                        items = ordenarStock(estado.result.items, filtros.orden),
                    ),
                )
            }
            return
        }

        val generacion = ++generacionConsulta
        if (repo.requiereSesion && !_state.value.hasSession) {
            _state.update { it.copy(status = StockStatus.SinSesion) }
            return
        }
        // Sin criterio de búsqueda la pantalla queda en blanco: el stock se
        // muestra recién cuando el usuario elige local, marca o producto.
        if (!filtros.hayCriterio) {
            ultimaConsulta = null
            filtrosMostrados = null
            consultaEnCurso = null
            _state.update {
                it.copy(
                    result = StockResult(),
                    status = StockStatus.Idle,
                    refrescando = false,
                    progresoCarga = null,
                    progresoCompleto = false,
                    fuente = StockSource.SNAPSHOT,
                    consultadoEn = null,
                    truncado = false,
                    osaEnCurso = false,
                    aviso = null,
                    eanNoEncontrado = null,
                    pullRefresh = false,
                )
            }
            return
        }
        // Evita pedir dos veces lo mismo: misma consulta en vuelo o ya resuelta
        // con filas en pantalla. El refresco de fondo usa force = true.
        if (!force) {
            if (consultaEnCurso == filtros) return
            if (filtros == ultimaConsulta && _state.value.result.items.isNotEmpty()) return
        }
        consultaEnCurso = filtros
        // Un EAN escrito o escaneado se resuelve a SKU con el catálogo EAN:
        // el repositorio busca por SKU/nombre, no por código de barras. El
        // filtro sigue mostrando el texto que escribió el usuario.
        val consulta = resolverEan(filtros)
        _state.update { it.copy(eanNoEncontrado = consulta.eanNoEncontrado) }
        try {
        // Fase 1: pintar ya. Si la base es la misma, se conserva la lista; si
        // es nueva, se intenta el snapshot local antes de tocar la red.
        _state.update {
            it.copy(
                status = if (conservar) StockStatus.Ready else StockStatus.Loading,
                refrescando = true,
                progresoCarga = if (conservar) 0.25f else 0f,
                progresoCompleto = false,
            )
        }
        var local: StockResult? = null
        if (!conservar) {
            local = try {
                withContext(Dispatchers.Default) { repo.searchLocal(consulta.filtros) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (generacion != generacionConsulta) return
            if (local != null && local.items.isNotEmpty()) {
                filtrosMostrados = filtros
                _state.update {
                    it.copy(
                        result = local,
                        status = StockStatus.Ready,
                        refrescando = true,
                        progresoCarga = 0.25f,
                        fuente = local.source,
                        consultadoEn = local.fetchedAt,
                        truncado = local.truncated,
                        aviso = null,
                        fechaDatos = local.maxSnapshot ?: it.fechaDatos,
                    )
                }
            }
        }

        // Fase 2: la versión en vivo. Mientras corre, la barra superior y la
        // lista local siguen visibles.
        var errorEnVivo: String? = null
        // Avance inmediato al iniciar la búsqueda en vivo: evita quedarse pegado
        // en 25 % mientras KPI One tarda en responder la primera página.
        _state.update {
            it.copy(
                // Antes de la primera página: 5 % ("Conectando con KPI One…").
                // Desde la primera página el callback ya pasa de ahí.
                progresoCarga = 0.05f,
                progresoCompleto = false,
            )
        }
        val enVivo = try {
            withContext(Dispatchers.Default) {
                repo.searchLive(consulta.filtros, force) { cargados, total ->
                    if (generacion == generacionConsulta && total > 0) {
                        val fraccion = (cargados.toFloat() / total).coerceIn(0f, 1f)
                        _state.update {
                            it.copy(
                                // 25 % de la fase local + 70 % de la descarga.
                                progresoCarga = (0.25f + 0.70f * fraccion)
                                    .coerceIn(0.25f, 0.95f),
                                progresoCompleto = false,
                            )
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            errorEnVivo = "No se pudo actualizar; mostrando datos guardados"
            null
        }
        if (generacion != generacionConsulta) return

        val final = enVivo
            ?: local
            ?: previo.takeIf { conservar }
        if (final == null) {
            _state.update {
                it.copy(
                    status = if (errorEnVivo != null) StockStatus.Error else StockStatus.Empty,
                    refrescando = false,
                    progresoCarga = null,
                    progresoCompleto = false,
                )
            }
            return
        }

        val resultado = if (errorEnVivo != null && final.aviso == null) {
            final.copy(aviso = errorEnVivo)
        } else {
            final
        }
        // Sólo hay "100 %" si KPI One respondió de verdad. Si se cayó al
        // snapshot por red/error, se oculta la barra y manda el aviso.
        val actualizado = enVivo != null && enVivo.source == StockSource.LIVE
        // Una búsqueda que no va en vivo (p. ej. sólo marca) se resuelve con el
        // snapshot: es la fuente autoritativa, no queda "pendiente". Sin esto
        // la pantalla rehacía la búsqueda en cada cambio y nunca refrescaba al
        // volver a la pestaña. Si la consulta en vivo falló y caímos a
        // snapshot/previo, NO se marca resuelta para poder reintentar.
        val resuelta = actualizado || enVivo == null
        if (resuelta) {
            ultimaConsulta = filtros
            filtrosMostrados = filtros
        }
        ultimaCargaEn = System.currentTimeMillis()
        // KPI One sin filas no trae fecha: vale la última vista en vivo, nunca la
        // del respaldo local que se haya pintado mientras tanto.
        val deKpi = resultado.source == StockSource.LIVE
        if (deKpi) resultado.maxSnapshot?.let { fechaEnVivo = it }
        _state.update {
            it.copy(
                result = resultado,
                status = when {
                    resultado.items.isNotEmpty() -> StockStatus.Ready
                    errorEnVivo != null -> StockStatus.Error
                    else -> StockStatus.Empty
                },
                refrescando = false,
                progresoCarga = if (actualizado) 1f else null,
                progresoCompleto = actualizado,
                fuente = resultado.source,
                consultadoEn = resultado.fetchedAt,
                truncado = resultado.truncated,
                osaEnCurso = false,
                aviso = resultado.aviso,
                fechaDatos = if (deKpi) fechaEnVivo else resultado.maxSnapshot ?: it.fechaDatos,
                generadoEn = when {
                    !deKpi -> it.generadoEn
                    fechaEnVivo == null -> null
                    else -> resultado.fetchedAt ?: it.generadoEn
                },
            )
        }
        // Sólo se cachean búsquedas acotadas: una marca sola puede devolver
        // miles de filas y no vale la pena escribir el archivo.
        if (resultado.items.isNotEmpty() &&
            (filtros.local.isNotBlank() ||
                filtros.ruta.isNotBlank() ||
                filtros.sku.trim().length >= 3)
        ) {
            withContext(Dispatchers.IO) {
                runCatching { stockCache.save(filtros, resultado) }
            }
        }
        // Segunda fase: cruzar los negativos con la OSA de la última visita.
        // No bloquea la lista; los badges aparecen cuando llegan.
        if (enVivo?.source == StockSource.LIVE &&
            resultado.conteoNegativos > 0 &&
            !resultado.osaConsultada
        ) {
            iniciarCruceOsa(generacion, filtros, consulta.filtros)
        }
        if (actualizado) ocultarProgreso(generacion)
        // El catálogo remoto "aprende" marcas por ruta con cada búsqueda en
        // vivo: al terminar una exitosa se refresca para que el selector de
        // Marca se acote a las marcas vistas en esa ruta. No dispara una
        // búsqueda nueva, así que no hay bucle de recarga.
        if (enVivo?.source == StockSource.LIVE) {
            viewModelScope.launch { cargarCatalogo() }
        }
        } finally {
            if (generacion == generacionConsulta && consultaEnCurso == filtros) {
                consultaEnCurso = null
            }
        }
    }

    /**
     * Completa los negativos con la OSA de la última visita en segundo plano.
     *
     * La búsqueda ya quedó pintada: si el cruce tarda o falla, la lista sigue
     * igual y sólo faltan los badges. Se reemplaza el resultado completo para
     * que los conteos y los chips "Verificar / Confirmados / Sin OSA" queden
     * consistentes.
     */
    private fun iniciarCruceOsa(
        generacion: Int,
        filtros: StockFilters,
        filtrosRepo: StockFilters,
    ) {
        if (_state.value.osaEnCurso) return
        _state.update { it.copy(osaEnCurso = true) }
        viewModelScope.launch {
            val enriquecido = try {
                withContext(Dispatchers.IO) {
                    repo.completarOsa(filtrosRepo, _state.value.result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (generacion != generacionConsulta || _filters.value != filtros) {
                _state.update { it.copy(osaEnCurso = false) }
                return@launch
            }
            if (enriquecido == null) {
                _state.update { it.copy(osaEnCurso = false) }
                return@launch
            }
            _state.update { actual ->
                if (actual.fuente != StockSource.LIVE) {
                    actual.copy(osaEnCurso = false)
                } else {
                    actual.copy(result = enriquecido, osaEnCurso = false)
                }
            }
            // La caché de la última búsqueda también guarda el cruce, así al
            // volver a la pestaña los badges siguen ahí mientras revalida.
            if (filtros.local.isNotBlank() ||
                filtros.ruta.isNotBlank() ||
                filtros.sku.trim().length >= 3
            ) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        stockCache.save(filtros, _state.value.result, forzar = true)
                    }
                }
            }
        }
    }

    /** Consulta con el EAN ya resuelto a SKU, lista para el repositorio. */
    private data class ConsultaResuelta(
        val filtros: StockFilters,
        val eanNoEncontrado: String? = null,
    )

    /**
     * Resuelve un EAN válido a su SKU del catálogo EAN.
     *
     * Solo consulta el catálogo cuando el texto es un EAN con dígito
     * verificador correcto: si no, se busca tal cual (SKU o nombre). Un EAN
     * que no está catalogado se deja como vino y se avisa en
     * [StockUiState.eanNoEncontrado].
     */
    private suspend fun resolverEan(filtros: StockFilters): ConsultaResuelta {
        val crudo = filtros.sku.trim()
        val ean = EanCodigo.valido(crudo) ?: return ConsultaResuelta(filtros)
        val sku = withContext(Dispatchers.IO) {
            // El catálogo se importa si hizo falta; Stock no depende de haber
            // abierto Cód. EAN.
            runCatching { eanSyncer.ensure() }
            runCatching { eanDao.skuPorEan(ean) }.getOrNull()
        }
        return if (sku.isNullOrBlank()) {
            ConsultaResuelta(filtros, ean)
        } else {
            ConsultaResuelta(filtros.copy(sku = sku))
        }
    }

    /**
     * ¿La nueva búsqueda usa la misma base visible? El orden y el modo no
     * cambian las filas; el estado sí, así que se muestra el skeleton mientras
     * se aplica (evita dejar una lista de Disponible bajo la tarjeta Negativos).
     */
    private fun mismaBase(anterior: StockFilters?, nueva: StockFilters): Boolean =
        anterior != null &&
            anterior.local == nueva.local &&
            anterior.ruta == nueva.ruta &&
            anterior.marca == nueva.marca &&
            anterior.sku == nueva.sku &&
            anterior.estado == nueva.estado &&
            anterior.cobertura == nueva.cobertura &&
            anterior.soloQuiebre == nueva.soloQuiebre &&
            anterior.soloNegativos == nueva.soloNegativos &&
            anterior.validacion == nueva.validacion

    fun onFilter(cambio: (StockFilters) -> StockFilters) {
        _filters.update(cambio)
    }

    /**
     * Escaneo desde la barra de búsqueda: el código se normaliza (UPC-A →
     * EAN-13) y se usa como producto. Se limpian los filtros de estado para no
     * producto escaneado (viene de la misma decisión del módulo Cód. EAN, que
     * al escanear quita los chips de marca/caja).
     */
    fun onBarcodeScanned(barcode: String) {
        val ean = EanCodigo.normalizar(barcode) ?: barcode.trim()
        onFilter {
            it.copy(
                sku = ean,
                estado = null,
                cobertura = null,
                validacion = null,
                soloQuiebre = false,
                soloNegativos = false,
            )
        }
    }

    /**
     * Aplica una SELECCIÓN (elegida del combo o de una sugerencia del estado
     * vacío) y la registra en el historial. Se distingue de [onFilter], que
     * también captura cada tecla: el historial sólo guarda elecciones.
     */
    fun elegirLocal(valor: String) {
        onFilter { it.conLocal(valor) }
        registrarSeleccion(TipoBusquedaStock.LOCAL, valor)
    }

    fun elegirRuta(valor: String) {
        onFilter { it.conRuta(valor) }
        registrarSeleccion(TipoBusquedaStock.RUTA, valor)
    }

    fun elegirMarca(valor: String) {
        onFilter { it.conMarca(valor) }
        registrarSeleccion(TipoBusquedaStock.MARCA, valor)
    }

    /** El registro no bloquea la UI: corre en el scope del ViewModel. */
    private fun registrarSeleccion(tipo: TipoBusquedaStock, valor: String) {
        if (valor.isBlank()) return
        viewModelScope.launch { historialStore.registrar(tipo, valor) }
    }

    fun reintentar() {
        viewModelScope.launch { cargar(_filters.value, force = true) }
    }

    /**
     * Pull-to-refresh: reconsulta el alcance actual sin pasar por la caché
     * corta. La pantalla lo distingue de una búsqueda normal para no dejar
     * el spinner delatado mientras se muestra la caché.
     */
    fun refrescar() {
        if (_state.value.pullRefresh) return
        _state.update { it.copy(pullRefresh = true) }
        viewModelScope.launch {
            try {
                cargar(_filters.value, force = true)
            } finally {
                _state.update { it.copy(pullRefresh = false) }
            }
        }
    }

    /**
     * Al volver a la pestaña Stock, si pasó un minuto, pide la versión nueva
     * en segundo plano. La lista guardada sigue visible mientras refresca.
     */
    /** Deja el "100 %" visible un momento y vuelve a la píldora de frescura. */
    private fun ocultarProgreso(generacion: Int) {
        viewModelScope.launch {
            delay(1_100)
            if (generacion == generacionConsulta) {
                _state.update {
                    it.copy(progresoCarga = null, progresoCompleto = false)
                }
            }
        }
    }

    fun alVolver() {
        val filtros = _filters.value
        if (!filtros.hayCriterio || ultimaConsulta == null) return
        if (System.currentTimeMillis() - ultimaCargaEn < REFRESCO_AL_VOLVER_MS) return
        viewModelScope.launch { cargar(filtros, force = true) }
    }

    /** Respaldo: aplica un stock.json publicado por URL (Drive). */
    fun actualizarStock(url: String) {
        if (_state.value.actualizando) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    actualizando = true,
                    progreso = null,
                    mensajeActualizacion = null,
                    actualizacionError = false,
                )
            }
            val resultado = updater.actualizar(url)
            val filas = resultado.getOrNull()
            if (filas != null) {
                repo.invalidarCache()
                cargarCatalogo()
                _state.update {
                    it.copy(
                        fechaDatos = runCatching { repo.ultimaActualizacion() }.getOrNull(),
                        generadoEn = runCatching { repo.generadoEn() }.getOrNull(),
                    )
                }
                cargar(_filters.value, force = true)
                _state.update {
                    it.copy(
                        actualizando = false,
                        mensajeActualizacion = "Stock actualizado: " + filas + " filas",
                        actualizacionError = false,
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        actualizando = false,
                        mensajeActualizacion = resultado.exceptionOrNull()?.message
                            ?: "No se pudo actualizar",
                        actualizacionError = true,
                    )
                }
            }
        }
    }

    /**
     * Código de barras del catálogo EAN para un SKU (Cód. Cencosud).
     *
     * Primero asegura el catálogo (importa si cambió la versión o los assets) y
     * después observa la consulta: si el catálogo se reimporta con códigos
     * nuevos, el detalle de stock abierto recibe el valor actualizado solo.
     */
    fun eanParaSku(sku: String): Flow<EanSkuLookup> = flow {
        emit(EanSkuLookup.Cargando)
        if (sku.isBlank()) {
            emit(EanSkuLookup.Resultado(null))
            return@flow
        }
        runCatching { eanSyncer.ensure() }
        emitAll(
            eanDao.eanPorSkuFlow(sku.trim()).map { codigo ->
                EanSkuLookup.Resultado(codigo?.trim()?.takeIf { it.isNotBlank() })
            },
        )
    }.flowOn(Dispatchers.IO)

    private companion object {
        const val REFRESCO_AL_VOLVER_MS = 60_000L
    }
}