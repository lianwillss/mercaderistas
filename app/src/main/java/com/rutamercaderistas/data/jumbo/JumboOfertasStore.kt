package com.rutamercaderistas.data.jumbo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

sealed class JumboError(mensaje: String) : Exception(mensaje) {
    /** El rutero no tiene marcas cargadas. */
    data object SinMarcas : JumboError("Carga primero el rutero: no hay marcas con las que buscar.")

    /** El listado no respondió (sin internet o sitio caído). */
    data object SinDatos : JumboError("No se pudo contactar a Jumbo. Revisa tu conexión y reintenta.")

    /** Respondió, pero ya no se pueden leer los productos. */
    data object FormatoCambiado : JumboError(
        "Jumbo cambió su página y la app ya no puede leer las ofertas. Se conserva lo anterior; hará falta actualizar la app.",
    )

    data class Incompleto(val ok: Int, val total: Int) :
        JumboError("Solo bajaron $ok de $total marcas. Se conserva lo anterior.")
}

/**
 * Busca en jumbo.cl las ofertas de las marcas del rutero y guarda el resultado (port de `JumboOfertasStore`).
 * 1) `/jumbo-ofertas` trae el filtro "Marcas" con cuántos productos en oferta tiene cada una.
 * 2) Se emparejan con las marcas del rutero y solo se buscan esas (`/busqueda?ft=<marca>`, por mayor descuento).
 * Web pública, sin API key ni sesión; los precios son los de la tienda por defecto del sitio.
 *
 * Usa su propio cliente HTTP: nunca comparte el de KPI One, que adjunta la cookie de esa sesión.
 */
class JumboOfertasStore(
    private val archivo: File,
    private val http: OkHttpClient = clienteHttp(),
    private val base: String = BASE,
    private val pausaReintento: Long = 2_000L,
) {
    private val corriendo = AtomicBoolean(false)

    fun cargarLocal(): SnapshotJumbo? = runCatching {
        if (!archivo.exists()) null else JSON.decodeFromString<SnapshotJumbo>(archivo.readText())
    }.getOrNull()

    private fun guardar(s: SnapshotJumbo) {
        archivo.parentFile?.mkdirs()
        val tmp = File(archivo.parentFile, archivo.name + ".tmp")
        tmp.writeText(JSON.encodeToString(SnapshotJumbo.serializer(), s))
        if (!tmp.renameTo(archivo)) {
            archivo.writeText(tmp.readText())
            tmp.delete()
        }
    }

    /**
     * Reemplaza lo guardado. Si alguna marca no bajó, conserva las ofertas que ya había de esa marca y la anota en
     * `marcasDesactualizadas`; solo se descarta todo si no bajó ninguna, o si es la primera descarga y faltan más
     * de un 10 % de marcas (quedarían huecos sin nada que mostrar).
     *
     * @param alias vínculos manuales marca del rutero → marca de Jumbo.
     * @param soloMarcas con una descarga previa, busca únicamente estas marcas del rutero y las demás conservan lo
     *   guardado (marcas nuevas, vinculadas o por reintentar); null busca todas.
     * @param progreso (marcas listas, total de marcas a buscar).
     */
    suspend fun sincronizar(
        marcasRutero: List<String>,
        alias: Map<String, String> = emptyMap(),
        soloMarcas: Set<String>? = null,
        orden: String = ORDEN_DESCUENTO,
        hoy: String = LocalDate.now().toString(),
        ahora: Long = System.currentTimeMillis(),
        progreso: (Int, Int) -> Unit = { _, _ -> },
    ): SnapshotJumbo = withContext(Dispatchers.IO) {
        if (marcasRutero.isEmpty()) throw JumboError.SinMarcas
        if (!corriendo.compareAndSet(false, true)) throw CancellationException("Ya hay una descarga en curso")
        try {
            val listado = pagina("jumbo-ofertas", emptyList(), 1, orden, hoy) ?: throw JumboError.SinDatos
            if (listado.productos <= 0 || listado.marcas.isEmpty()) throw JumboError.FormatoCambiado

            val previo = cargarLocal()
            val buscadasAntes = previo?.marcasBuscadas?.toSet().orEmpty()
            val emparejadasAntes = previo?.marcasEmparejadas?.toSet().orEmpty()

            val pares = MarcasRutero.emparejar(marcasRutero, listado.marcas, alias)
            val esperado = pares.sumOf { it.jumbo.cantidad }
            // Sin descarga previa no hay nada que conservar: se busca todo.
            val limite = if (previo == null) null else soloMarcas
            val aBuscar = limite?.let { l -> pares.filter { it.rutero in l } } ?: pares
            val conservadas = limite?.let { l -> pares.filter { it.rutero !in l } } ?: emptyList()
            progreso(0, aBuscar.size)

            // Ventana de PARALELAS marcas a la vez: educado con el servidor.
            val semaforo = Semaphore(PARALELAS)
            val terminadas = AtomicInteger(0)
            val resultados = coroutineScope {
                aBuscar.map { par ->
                    async {
                        semaforo.withPermit {
                            val ofertas = try {
                                ofertasDeMarca(par.jumbo, par.rutero, orden, hoy)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                            progreso(terminadas.incrementAndGet(), aBuscar.size)
                            par to ofertas
                        }
                    }
                }.awaitAll()
            }

            val porId = LinkedHashMap<String, OfertaJumbo>()
            var listas = 0
            val fallidas = ArrayList<Pair<String, String>>() // (marca del rutero, marca de Jumbo)
            for ((par, ofertas) in resultados) {
                if (ofertas != null) {
                    ofertas.forEach { porId[it.id] = it }
                    listas++
                } else {
                    fallidas.add(par.rutero to par.jumbo.nombre)
                }
            }

            if (fallidas.isNotEmpty()) {
                val aceptable = listas > 0 && (previo != null || fallidas.size * 10 <= aBuscar.size)
                if (!aceptable) throw JumboError.Incompleto(listas, aBuscar.size)
            }

            // Marcas que fallaron o que no se buscaron esta vez: se conserva lo que ya había de ellas (y sigue vigente).
            var desactualizadas = emptySet<String>()
            if (previo != null) {
                val aConservar = conservadas.map { it.rutero to it.jumbo.nombre } + fallidas
                for (o in previo.ofertas) {
                    if (o.id in porId || o.promosVigentes(hoy).isEmpty()) continue
                    if (aConservar.none { it.first == o.marcaRutero && MarcasRutero.igual(it.second, o.marca) }) continue
                    porId[o.id] = o
                }
                // Siguen desactualizadas las que fallaron ahora y las que ya lo estaban y no se reintentaron.
                val sinReintentar = conservadas.map { it.rutero }.toSet()
                desactualizadas = (fallidas.map { it.first }.toSet() +
                    previo.marcasDesactualizadas.filter { it in sinReintentar })
                    .filter { it in buscadasAntes }
                    .toSet()

                // "Nueva" para las promos sin fecha de inicio: desde la primera vez que se vieron. Solo si la marca
                // ya se buscaba y emparejaba antes: si no, todas las ofertas de una marca recién agregada o
                // vinculada saldrían nuevas.
                val antes = HashMap<String, OfertaJumbo>()
                previo.ofertas.forEach { antes.putIfAbsent(it.id, it) }
                for ((id, o) in porId.entries.toList()) {
                    val a = antes[id]
                    if (a?.primeraVez != null ||
                        (a == null && o.marcaRutero in buscadasAntes && o.marcaRutero in emparejadasAntes)
                    ) {
                        porId[id] = o.copy(primeraVez = a?.primeraVez ?: ahora)
                    }
                }
            }

            // Una marca que nunca se había buscado y falló (o quedó fuera de `soloMarcas`) no cuenta como buscada:
            // se reintenta en la próxima.
            val sinBuscar = fallidas.map { it.first }.toSet() + conservadas.map { it.rutero }
            val buscadas = marcasRutero.filter { it !in sinBuscar || it in buscadasAntes }

            val ofertas = porId.values.sortedWith(
                compareByDescending<OfertaJumbo> { it.ahorroPct(hoy) }.thenBy { it.nombre },
            )
            val snapshot = SnapshotJumbo(
                fecha = ahora,
                ofertas = ofertas,
                marcasBuscadas = buscadas,
                esperado = esperado,
                marcasDesactualizadas = desactualizadas.sorted(),
                marcasJumbo = listado.marcas.map { it.nombre },
                marcasEmparejadas = pares.map { it.rutero }.toSet().sorted(),
            )
            guardar(snapshot)
            snapshot
        } finally {
            corriendo.set(false)
        }
    }

    /** Ofertas de una marca. null si ni la primera página se pudo leer. */
    suspend fun ofertasDeMarca(marca: MarcaJumbo, rutero: String, orden: String, hoy: String): List<OfertaJumbo>? {
        // Por mayor descuento las ofertas vienen primero: se corta al primer bloque sin ofertas de la marca.
        val tope = ((marca.cantidad + 39) / 40 + 1).coerceAtLeast(2).coerceAtMost(MAX_PAGINAS_POR_MARCA)
        val salida = ArrayList<OfertaJumbo>()
        var n = 1
        while (n <= tope) {
            val p = pagina("busqueda", listOf("ft" to marca.nombre), n, orden, hoy)
                ?: return if (n == 1) null else salida
            val propias = p.ofertas.filter { MarcasRutero.igual(it.marca, marca.nombre) }
            propias.forEach { salida.add(it.copy(marcaRutero = rutero)) }
            if (propias.isEmpty() || salida.size >= marca.cantidad || n >= (p.totalPaginas ?: 1)) break
            n++
        }
        return salida
    }

    /** null si es 404 o no hubo respuesta; lanza [JumboError.FormatoCambiado] si respondió 200 sin el payload esperado. */
    suspend fun pagina(
        ruta: String,
        consulta: List<Pair<String, String>>,
        pagina: Int,
        orden: String,
        hoy: String,
    ): JumboParser.Pagina? {
        val url = "$base/$ruta".toHttpUrl().newBuilder().apply {
            consulta.forEach { (k, v) -> addQueryParameter(k, v) }
            addQueryParameter("orderBy", orden)
            addQueryParameter("page", pagina.toString())
        }.build()
        val pedido = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "es-CL,es;q=0.9")
            .build()

        var respondioSinPayload = false
        for (intento in 0 until INTENTOS) {
            currentCoroutineContext().ensureActive()
            if (intento > 0) delay(intento * pausaReintento)
            val html: String? = try {
                http.newCall(pedido).execute().use { r ->
                    when {
                        r.code == 404 -> return null
                        r.code != 200 -> null
                        else -> {
                            val cuerpo = r.body ?: return@use null
                            if (cuerpo.contentLength() > MAX_BYTES_PAGINA) null
                            else cuerpo.string().takeIf { it.length <= MAX_BYTES_PAGINA }
                        }
                    }
                }
            } catch (e: IOException) {
                null
            }
            if (html == null) continue
            JumboParser.parsear(html, hoy)?.let { return it }
            respondioSinPayload = true
        }
        if (respondioSinPayload) throw JumboError.FormatoCambiado
        return null
    }

    companion object {
        const val BASE = "https://www.jumbo.cl"
        const val ORDEN_DESCUENTO = "OrderByBestDiscountDESC"
        private const val USER_AGENT = "RutaMercaderistas/1.0 (Android)"
        private const val MAX_PAGINAS_POR_MARCA = 8
        private const val PARALELAS = 3
        private const val MAX_BYTES_PAGINA = 8 * 1024 * 1024
        private const val INTENTOS = 3
        private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun clienteHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build()
    }
}
