package com.rutamercaderistas.data.jumbo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Estado compartido de Ofertas Jumbo (pantalla y tarea de fondo ven lo mismo). Port de las reglas que en iOS
 * viven en `OfertasJumboViewModel`: cuándo se actualiza sola, qué marcas quedan pendientes y qué se avisa.
 */
@Singleton
class JumboOfertasRepository @Inject constructor(
    private val store: JumboOfertasStore,
    private val ajustes: JumboAjustes,
    private val avisos: JumboAvisos,
) {
    private val _snapshot = MutableStateFlow<SnapshotJumbo?>(null)
    val snapshot: StateFlow<SnapshotJumbo?> = _snapshot.asStateFlow()

    private val _sincronizando = MutableStateFlow(false)
    val sincronizando: StateFlow<Boolean> = _sincronizando.asStateFlow()

    /** (marcas listas, total de marcas a buscar) mientras corre una descarga. */
    private val _progreso = MutableStateFlow<Pair<Int, Int>?>(null)
    val progreso: StateFlow<Pair<Int, Int>?> = _progreso.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Vínculos manuales marca del rutero → marca de Jumbo. */
    private val _alias = MutableStateFlow(ajustes.alias())
    val alias: StateFlow<Map<String, String>> = _alias.asStateFlow()

    /** Marcas del rutero activo: solo se muestran (y buscan) ofertas de estas. */
    private val _marcasRuta = MutableStateFlow<List<String>>(emptyList())
    val marcasRuta: StateFlow<List<String>> = _marcasRuta.asStateFlow()

    /** Vinculadas o desvinculadas: hay que volver a buscarlas. */
    private val porRebuscar = MutableStateFlow<Set<String>>(emptySet())

    @Volatile
    private var reintentos = 0

    /** Las pruebas lo reemplazan. */
    internal var reloj: () -> Long = System::currentTimeMillis
    internal var scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun setMarcasRuta(marcas: List<String>) {
        if (_marcasRuta.value != marcas) _marcasRuta.value = marcas
    }

    suspend fun cargar() {
        if (_snapshot.value != null) return
        store.cargarLocal()?.let { _snapshot.value = it }
    }

    // ── Derivados ──────────────────────────────────────────────────

    /** Marcas de la ruta que conviene buscar sin repetir toda la descarga: nuevas, vinculadas a mano o que fallaron. */
    fun marcasPendientes(): Set<String> {
        val s = _snapshot.value ?: return emptySet()
        val ruta = _marcasRuta.value
        return ruta.filter { it !in s.marcasBuscadas }.toSet() +
            marcasDesactualizadas() +
            porRebuscar.value.filter { it in ruta }
    }

    /** Marcas de la ruta que no se pudieron actualizar en la última descarga y muestran lo anterior. */
    fun marcasDesactualizadas(): List<String> =
        _snapshot.value?.marcasDesactualizadas.orEmpty().filter { it in _marcasRuta.value }

    // ── Descarga ───────────────────────────────────────────────────

    /**
     * Al ver la pantalla: si lo descargado tiene 12 h se baja todo; si solo hay marcas pendientes, solo esas
     * (hasta [MAX_REINTENTOS] seguidos). Va en silencio (sin error) y tras un intento no se repite en 15 min,
     * aunque haya fallado.
     * @param avisar notificación local si llegaron ofertas nuevas de las marcas de la ruta (tarea de fondo).
     */
    suspend fun actualizarSiCorresponde(avisar: Boolean = false) {
        if (_sincronizando.value) return
        val s = _snapshot.value ?: return
        if (_marcasRuta.value.isEmpty()) return
        val ahora = reloj()
        val vencida = ahora - s.fecha >= INTERVALO_AUTO_MS
        if (!vencida && marcasPendientes().isEmpty()) return
        // Una marca que siempre falla no debe repetir la búsqueda sin fin.
        if (!vencida && reintentos >= MAX_REINTENTOS) return
        val ultimo = ajustes.ultimoIntentoAuto()
        if (ultimo > 0 && ahora - ultimo < ESPERA_TRAS_INTENTO_MS) return
        ajustes.setUltimoIntentoAuto(ahora)
        if (!vencida) reintentos++
        sincronizar(silencioso = true, avisar = avisar, soloPendientes = !vencida)
    }

    /** Tarea de fondo: sin una descarga previa no hace nada (la primera la pide el usuario). */
    suspend fun actualizarEnFondo(marcas: List<String>, ahora: LocalDateTime = LocalDateTime.now()) {
        setMarcasRuta(marcas)
        cargar()
        actualizarSiCorresponde(avisar = true)
        avisarVenceManana(ahora)
    }

    /** [soloPendientes]: busca solo las marcas pendientes y deja el resto como estaba (con una descarga previa). */
    suspend fun sincronizar(silencioso: Boolean = false, avisar: Boolean = false, soloPendientes: Boolean = false) {
        if (!_sincronizando.compareAndSet(expect = false, update = true)) return
        try {
            val solo: Set<String>? = if (soloPendientes && _snapshot.value != null) marcasPendientes() else null
            if (solo != null && solo.isEmpty()) return
            _error.value = null
            _progreso.value = null
            try {
                val s = store.sincronizar(_marcasRuta.value, _alias.value, solo) { listas, total ->
                    _progreso.value = listas to total
                }
                porRebuscar.value = emptySet()
                _snapshot.value = s
                if (solo == null || marcasPendientes().isEmpty()) reintentos = 0
                if (avisar) avisarNuevas(s)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!silencioso) _error.value = mensaje(e)
            }
        } finally {
            _sincronizando.value = false
            _progreso.value = null
        }
    }

    /** true la primera vez (hay que pedir el permiso de notificaciones); después false. */
    fun marcarPermisoPedido(): Boolean {
        if (ajustes.permisoPedido()) return false
        ajustes.setPermisoPedido()
        return true
    }

    fun limpiarError() {
        _error.value = null
    }

    private fun mensaje(e: Exception): String = when (e) {
        is JumboError -> e.message.orEmpty()
        is IOException -> JumboError.SinDatos.message.orEmpty()
        else -> e.message ?: "No se pudieron cargar las ofertas."
    }

    // ── Vínculos manuales de marca ─────────────────────────────────

    fun vincular(marca: String, con: String) {
        _alias.update { it + (marca to con) }
        ajustes.guardarAlias(_alias.value)
        buscarDeNuevoTrasVincular(marca)
    }

    fun quitarVinculo(marca: String) {
        _alias.update { it - marca }
        ajustes.guardarAlias(_alias.value)
        buscarDeNuevoTrasVincular(marca)
    }

    /**
     * Busca solo esa marca (y las demás pendientes). Con una descarga en curso espera a que termine:
     * esa ya no trae el vínculo nuevo.
     */
    private fun buscarDeNuevoTrasVincular(marca: String) {
        porRebuscar.update { it + marca }
        scope.launch {
            while (_sincronizando.value) delay(500)
            sincronizar(soloPendientes = true)
        }
    }

    // ── Avisos ─────────────────────────────────────────────────────

    private fun avisarNuevas(s: SnapshotJumbo) {
        val enRuta = _marcasRuta.value.toSet()
        val nuevas = s.ofertas.filter { it.primeraVez == s.fecha && it.marcaRutero in enRuta }
        val (titulo, cuerpo) = textoNuevas(nuevas) ?: return
        avisos.nuevas(titulo, cuerpo)
    }

    /** Una vez al día, de día: ofertas de la ruta cuya promo principal termina mañana. */
    internal fun avisarVenceManana(ahora: LocalDateTime) {
        val s = _snapshot.value ?: return
        val hoy = ahora.toLocalDate().toString()
        if (ahora.hour !in 7 until 21 || ajustes.avisoVence() == hoy) return
        val enRuta = _marcasRuta.value.toSet()
        val terminan = s.ofertas.filter { it.marcaRutero in enRuta && it.diasParaTerminar(hoy) == 1 }
        if (terminan.isEmpty()) return
        ajustes.setAvisoVence(hoy)
        avisos.vence(
            if (terminan.size == 1) "1 oferta de Jumbo termina mañana" else "${terminan.size} ofertas de Jumbo terminan mañana",
            resumenPorMarca(terminan),
        )
    }

    companion object {
        /** Una descarga más vieja que esto se baja entera en la actualización automática. */
        const val INTERVALO_AUTO_MS = 12 * 3_600_000L
        const val ESPERA_TRAS_INTENTO_MS = 15 * 60_000L

        /** Reintentos automáticos seguidos de las marcas pendientes (nuevas, vinculadas o que fallaron). */
        const val MAX_REINTENTOS = 3

        /** Sin fecha de término, una promo solo se da por vigente mientras la descarga tenga menos de esto. */
        const val VIDA_SIN_FECHA_MS = 48 * 3_600_000L

        /** Una descarga más vieja que esto se resalta en el resumen. */
        const val DESCARGA_VIEJA_MS = 24 * 3_600_000L

        /** Ofertas que la app ve por primera vez en esta descarga (de marcas que ya se buscaban antes). */
        fun textoNuevas(nuevas: List<OfertaJumbo>): Pair<String, String>? {
            if (nuevas.isEmpty()) return null
            val titulo = if (nuevas.size == 1) "Oferta nueva en Jumbo" else "${nuevas.size} ofertas nuevas en Jumbo"
            return titulo to resumenPorMarca(nuevas)
        }

        /** "COLUN (3) · SOPROLE (2) y 1 marca más", de la que más ofertas tiene a la que menos. */
        fun resumenPorMarca(ofertas: List<OfertaJumbo>): String {
            val porMarca = ofertas.groupBy { it.marcaRutero }.map { it.key to it.value.size }
                .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
            val texto = porMarca.take(3).joinToString(" · ") { "${it.first} (${it.second})" }
            val resto = porMarca.size - 3
            return if (resto > 0) "$texto y $resto ${if (resto == 1) "marca más" else "marcas más"}" else texto
        }

        fun hoy(): String = LocalDate.now().toString()
    }
}
