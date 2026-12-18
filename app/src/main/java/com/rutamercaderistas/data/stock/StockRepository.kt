package com.rutamercaderistas.data.stock

import com.rutamercaderistas.data.stock.search.construirStockResult
import com.rutamercaderistas.data.stock.search.codigosDeRuta
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fuente de stock de la app.
 *
 * Contrato deliberadamente angosto: la pantalla no sabe si los datos vienen de
 * KPI One en vivo o del snapshot local. [StockRepositoryRouter] decide en cada
 * búsqueda y deja el snapshot como respaldo.
 */
interface StockRepository {
    /** true mientras la pantalla use la muestra local en vez del proxy. */
    val isDemo: Boolean get() = false

    /** ¿Hay filas cargadas? Sirve para no forzar "SinSesion" si el snapshot existe. */
    val tieneDatos: Boolean get() = false

    /** El archivo local no necesita cookie; la consulta en vivo sí. */
    val requiereSesion: Boolean get() = false

    /** ¿Hay sesión de KPI One guardada? El demo siempre responde que sí. */
    suspend fun hasSession(): Boolean = true

    /** Deja la sesión lista sin intervención del usuario. */
    suspend fun ensureSession(): Boolean = true

    /** Prueba un acceso escrito en Ajustes; lo guarda si funciona. */
    suspend fun conectar(email: String, password: String): Boolean = false

    /** Olvida credenciales y sesión. */
    suspend fun desconectar() = Unit

    /** Fecha del dato más nuevo del archivo cargado (ISO), si se conoce. */
    suspend fun ultimaActualizacion(): String? = null

    /** Hora en que se generó el snapshot (ISO-8601), si el archivo la trae. */
    suspend fun generadoEn(): String? = null

    suspend fun catalog(): StockCatalog

    suspend fun search(filters: StockFilters): StockResult

    /**
     * Variante con [force] para saltar la caché corta del modo en vivo.
     * Las fuentes sin caché pueden ignorarlo.
     */
    suspend fun search(filters: StockFilters, force: Boolean): StockResult =
        search(filters)

    /**
     * Resultado local/snapshot para pintar de inmediato mientras se pide la
     * versión en vivo. Las fuentes sin snapshot pueden devolver lo mismo que
     * [search].
     */
    suspend fun searchLocal(filters: StockFilters): StockResult = search(filters)

    /**
     * Consulta en vivo. Devuelve null cuando la fuente no tiene modo remoto
     * (por ejemplo, sólo una marca: se resuelve con el snapshot).
     */
    suspend fun searchLive(
        filters: StockFilters,
        force: Boolean,
        onProgress: (loaded: Int, total: Int) -> Unit = { _, _ -> },
    ): StockResult? = null

    /**
     * Cruce de los negativos con la OSA de la última visita.
     *
     * Es una segunda fase: la búsqueda ya mostró el stock y esto completa los
     * badges sin bloquear la pantalla. Devuelve null cuando la fuente no puede
     * cruzar (snapshot/offline) o no hay negativos.
     */
    suspend fun completarOsa(filtros: StockFilters, resultado: StockResult): StockResult? = null

    /** Vacía la caché de consultas en vivo, si la fuente tiene una. */
    fun invalidarCache() = Unit
}

/**
 * Datos de la muestra local (9 locales exportados de KPI One).
 * Se elimina cuando el proxy esté conectado.
 */
@Singleton
class DemoStockRepository private constructor(
    private val carga: Lazy<StockSnapshot>,
) : StockRepository {

    /** Producción: el snapshot se lee la primera vez que se necesita, no al crear el singleton. */
    @Inject
    constructor(cargador: StockSnapshotLoader) : this(
        lazy(LazyThreadSafetyMode.SYNCHRONIZED) { cargador.cargar() },
    )

    constructor(data: DemoStockData, origen: StockOrigin = StockOrigin.ASSET) :
        this(lazyOf(StockSnapshot(data, origen)))

    /** Datos ya filtrados y fechas derivadas; se reemplaza entero en cada actualización. */
    private class Estado(
        val data: DemoStockData,
        val origin: StockOrigin,
        // Se descartan las marcas dadas de baja acá, en el único punto por donde
        // pasan catálogo y búsqueda: así también aplica a los snapshots nuevos que
        // lleguen por URL o KPI One, no sólo al JSON empaquetado.
        val items: List<StockItem>,
        val fecha: String?,
        val generado: String?,
    )

    private val inicial: Estado by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val snapshot = carga.value
        estadoDe(snapshot.data, snapshot.origen, snapshot.data.generatedAt)
    }

    @Volatile
    private var actualizado: Estado? = null

    private val estado: Estado get() = actualizado ?: inicial

    private val data: DemoStockData get() = estado.data
    private val items: List<StockItem> get() = estado.items

    /** Fuerza la lectura del snapshot; se llama fuera del hilo principal al arrancar. */
    fun precargar() {
        estado
    }

    override val isDemo: Boolean get() = estado.origin == StockOrigin.ASSET

    override val tieneDatos: Boolean get() = estado.items.isNotEmpty()

    val origen: StockOrigin get() = estado.origin

    private fun estadoDe(datos: DemoStockData, origen: StockOrigin, generado: String?) = Estado(
        data = datos,
        origin = origen,
        items = itemsFiltrados(datos),
        fecha = fechaMasNueva(datos),
        generado = generado,
    )

    /** Ítems sin las marcas ni los locales de rutas dadas de baja. */
    private fun itemsFiltrados(datos: DemoStockData): List<StockItem> {
        val excluidos = codigosExcluidos(datos)
        return datos.items.filterNot { item ->
            marcaExcluida(item.brand) || item.storeCode.trim().uppercase() in excluidos
        }
    }

    /** Locales que tocan alguna ruta excluida (PITUTO/PROPAL). */
    private fun codigosExcluidos(datos: DemoStockData): Set<String> =
        datos.locales
            .filter { local -> localExcluido(local.rutas) }
            .map { it.code.trim().uppercase() }
            .toSet()

    /** Reemplaza la muestra en memoria tras una actualización por URL o KPI One. */
    fun actualizarDatos(nuevos: DemoStockData, nuevoOrigen: StockOrigin = StockOrigin.KPI_ONE) {
        // El snapshot recién aplicado cuenta como generado ahora si el
        // archivo no traía su propio instante.
        actualizado = estadoDe(nuevos, nuevoOrigen, nuevos.generatedAt ?: Instant.now().toString())
    }

    override suspend fun ultimaActualizacion(): String? = estado.fecha

    override suspend fun generadoEn(): String? = estado.generado

    private fun fechaMasNueva(datos: DemoStockData): String? =
        datos.items.maxOfOrNull { it.snapshotDate }

    override suspend fun catalog(): StockCatalog {
        // Si data.locales esta vacio (por ejemplo, en tests o en el asset
        // empaquetado), se reconstruye a partir de los items cargados.
        // Los locales de rutas dadas de baja no llegan al selector.
        val excluidos = codigosExcluidos(data)
        val locales = if (data.locales.isNotEmpty()) {
            data.locales
                .map { StockLocal(it.code, it.name, rutasDeStock(it.rutas)) }
                .filterNot { it.code.trim().uppercase() in excluidos }
                .distinctBy { it.code }
                .sortedBy { it.code }
        } else {
            // Sin lista de locales no hay rutas que descartar; sólo marcas.
            items.map { StockLocal(it.storeCode, it.storeName) }
                .distinctBy { it.code }
                .sortedBy { it.code }
        }
        val marcas = data.marcas.filterNot { marcaExcluida(it) }
            .ifEmpty { items.map { it.brand }.distinct().sorted() }
        // Todas las rutas del rutero disponibles; sin alcance que las acote.
        val rutas = locales.flatMap { it.rutas }
            .distinct()
            .sorted()
        // Marcas que tienen stock en los locales de cada ruta: al elegir una ruta
        // el selector de marca se limita a las marcas realmente presentes.
        // Items agrupados por local UNA vez: antes cada ruta recorría los 13k
        // items completos (296 locales x 13.081 = millones de comparaciones en
        // cada apertura de la pestaña).
        val itemsPorLocal = items.groupBy { it.storeCode }
        val marcasPorRuta = locales.flatMap { local ->
            local.rutas.map { ruta -> normalizarRuta(ruta) to local.code }
        }.groupBy({ it.first }, { it.second }).mapValues { (_, codigos) ->
            codigos.asSequence()
                .flatMap { codigo -> itemsPorLocal[codigo].orEmpty().asSequence() }
                .map { it.brand }.distinct().sorted().toList()
        }
        // Conteo de locales por (ruta, marca) para mostrar en el combo.
        val localesPorRutaMarca = locales.flatMap { local ->
            val marcasLocal = itemsPorLocal[local.code].orEmpty().map { it.brand }.distinct()
            local.rutas.flatMap { ruta ->
                marcasLocal.map { marca -> Triple(normalizarRuta(ruta), marca, local.code) }
            }
        }.groupBy({ it.first to it.second }, { it.third })
            .mapValues { it.value.toSet().size }
            .entries.groupBy({ it.key.first }, { it.key.second to it.value })
            .mapValues { (_, v) -> v.toMap() }
        return StockCatalog(
            locales = locales.sortedBy { it.code },
            marcas = marcas,
            rutas = rutas,
            marcasPorRuta = marcasPorRuta,
            localesPorRutaMarca = localesPorRutaMarca,
        )
    }

    override suspend fun search(filters: StockFilters): StockResult {
        // Las consultas se normalizan UNA vez; cada fila sólo se normaliza
        // contra ellas (antes eran Normalizer por fila y por campo).
        val texto = normalizarStock(filters.sku)
        val marca = ConsultaStock(filters.marca)
        // Si el usuario eligió un local, el campo muestra "J521 · JUMBO ...".
        // Basta con lo que va antes del separador para identificar el código.
        val local = ConsultaStock(filters.local)
        val localCodigo = ConsultaStock(filters.local.substringBefore("·"))
        // La ruta viene del rutero: se resuelve a un conjunto de locales.
        val ruta = filters.ruta
        val codigosRuta: Set<String>? = if (ruta.isBlank()) {
            null
        } else {
            codigosDeRuta(data.locales, ruta)
        }
        val base = items.filter { item ->
            (codigosRuta == null || item.storeCode in codigosRuta) &&
                (local.vacia ||
                    (!localCodigo.vacia && localCodigo.coincide(item.storeCode)) ||
                    local.coincide(item.storeName)) &&
                (marca.vacia || marca.coincide(item.brand)) &&
                (texto.isEmpty() ||
                    normalizarStock(item.sku).contains(texto) ||
                    normalizarStock(item.product).contains(texto))
        }
        return construirStockResult(base, filters)
    }
}
