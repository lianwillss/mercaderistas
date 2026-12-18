package com.rutamercaderistas.data.novedades

import android.content.Context
import androidx.core.content.edit
import com.rutamercaderistas.data.stock.remote.KpiHttpException
import com.rutamercaderistas.data.stock.remote.KpiOneClient
import com.rutamercaderistas.data.stock.remote.SessionExpiredException
import com.rutamercaderistas.util.AvisosLocales
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class CacheNovedades(
    val vigentes: List<Novedad> = emptyList(),
    val pendientes: Int = 0,
)

/**
 * Comunicados de KPI One (solo lectura). Estado compartido entre la pantalla y la tarea de fondo. Port de
 * `NovedadesViewModel` (iOS): revisión con tope de 15 min, "conocidas" para avisar solo de lo nuevo (la primera
 * revisión nunca avisa) y caché local para ver algo sin red.
 */
@Singleton
class NovedadesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val kpi: KpiOneClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val archivo = File(context.filesDir, "novedades.json")
    private val prefs = context.getSharedPreferences("novedades_kpi", Context.MODE_PRIVATE)
    private val candado = Mutex()

    private val _vigentes = MutableStateFlow<List<Novedad>>(emptyList())
    val vigentes: StateFlow<List<Novedad>> = _vigentes.asStateFlow()

    private val _anteriores = MutableStateFlow<List<Novedad>>(emptyList())
    val anteriores: StateFlow<List<Novedad>> = _anteriores.asStateFlow()

    private val _pendientes = MutableStateFlow(prefs.getInt(KEY_PENDIENTES, 0))
    val pendientes: StateFlow<Int> = _pendientes.asStateFlow()

    private val _cargando = MutableStateFlow(false)
    val cargando: StateFlow<Boolean> = _cargando.asStateFlow()

    private val _cargandoAnteriores = MutableStateFlow(false)
    val cargandoAnteriores: StateFlow<Boolean> = _cargandoAnteriores.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Sin cookie ni credenciales: se pide entrar en Ajustes en vez de mostrar un error. */
    private val _sinAcceso = MutableStateFlow(false)
    val sinAcceso: StateFlow<Boolean> = _sinAcceso.asStateFlow()

    internal var reloj: () -> Long = System::currentTimeMillis

    val urlBase: String get() = kpi.urlBase

    fun cargarLocal() {
        if (_vigentes.value.isNotEmpty() || !archivo.exists()) return
        runCatching {
            val c = json.decodeFromString<CacheNovedades>(archivo.readText())
            _vigentes.value = c.vigentes
            _pendientes.value = c.pendientes
        }
    }

    /** Al abrir la app o la pantalla: revisa solo si pasaron 15 min desde la última revisión. */
    suspend fun refrescarSiCorresponde() {
        if (reloj() - prefs.getLong(KEY_ULTIMA, 0L) < INTERVALO_MS) return
        actualizar(avisar = true)
    }

    /** `avisar` publica una notificación si hay novedades que no se habían visto. */
    suspend fun actualizar(avisar: Boolean) {
        candado.withLock {
            if (!kpi.puedeEntrar()) {
                _sinAcceso.value = true
                return
            }
            _sinAcceso.value = false
            _cargando.value = true
            try {
                val r = kpi.novedades()
                val vigentes = r.items.filter { !it.anterior }
                _vigentes.value = vigentes
                _pendientes.value = r.pendientes
                _error.value = null
                prefs.edit { putLong(KEY_ULTIMA, reloj()).putInt(KEY_PENDIENTES, r.pendientes) }
                guardarLocal(vigentes, r.pendientes)
                registrarConocidas(vigentes, avisar)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = mensaje(e)
            } finally {
                _cargando.value = false
            }
        }
    }

    suspend fun cargarAnteriores() {
        if (_cargandoAnteriores.value) return
        _cargandoAnteriores.value = true
        try {
            _anteriores.value = kpi.novedades(anteriores = true).items.filter { it.anterior }
            _error.value = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _error.value = mensaje(e)
        } finally {
            _cargandoAnteriores.value = false
        }
    }

    suspend fun datosAdjunto(url: String): ByteArray = kpi.datosAdjunto(url)

    fun limpiarError() {
        _error.value = null
    }

    private suspend fun guardarLocal(vigentes: List<Novedad>, pendientes: Int) = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(archivo.path + ".tmp")
            tmp.writeText(json.encodeToString(CacheNovedades(vigentes, pendientes)))
            if (!tmp.renameTo(archivo)) {
                archivo.delete()
                tmp.renameTo(archivo)
            }
        }
    }

    /** La primera revisión solo registra lo que hay; después se avisa de los pendientes que no se conocían. */
    private fun registrarConocidas(vigentes: List<Novedad>, avisar: Boolean) {
        val previas = prefs.getStringSet(KEY_CONOCIDAS, null)
        // id + versión: una versión nueva de un comunicado vuelve a contar como nueva.
        val claves = vigentes.map { it.clave() }.toSet()
        prefs.edit { putStringSet(KEY_CONOCIDAS, (previas.orEmpty() + claves)) }
        if (previas == null || !avisar) return
        val nuevas = vigentes.filter { it.pendiente && it.clave() !in previas }
        val (titulo, cuerpo) = textoAviso(nuevas) ?: return
        AvisosLocales.publicar(context, AvisosLocales.CANAL_NOVEDADES, ID_AVISO, titulo, cuerpo, AvisosLocales.DESTINO_NOVEDADES)
    }

    companion object {
        const val INTERVALO_MS = 15 * 60 * 1000L
        private const val ID_AVISO = 2003
        private const val KEY_ULTIMA = "ultima_revision"
        private const val KEY_PENDIENTES = "pendientes"
        private const val KEY_CONOCIDAS = "conocidas"

        private fun Novedad.clave() = "$id:$version"

        /** Título y cuerpo de la notificación; null si no hay nada nuevo. */
        fun textoAviso(nuevas: List<Novedad>): Pair<String, String>? {
            if (nuevas.isEmpty()) return null
            val titulo = if (nuevas.size == 1) "Novedad en KPI One" else "${nuevas.size} novedades en KPI One"
            return titulo to nuevas.take(3).joinToString(" · ") { it.titulo }
        }

        fun mensaje(e: Throwable): String = when (e) {
            is SessionExpiredException -> "KPI One no aceptó tu acceso. Revísalo en Ajustes."
            is KpiHttpException -> "KPI One respondió con error ${e.statusCode}. Intenta más tarde."
            is IOException -> "Sin conexión con KPI One."
            else -> "No se pudieron cargar las novedades."
        }
    }
}
