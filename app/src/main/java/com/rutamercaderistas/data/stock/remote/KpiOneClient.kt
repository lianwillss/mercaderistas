package com.rutamercaderistas.data.stock.remote

import com.rutamercaderistas.BuildConfig
import com.rutamercaderistas.data.novedades.Novedad
import com.rutamercaderistas.data.stock.OsaRespuestaRemota
import com.rutamercaderistas.data.stock.StockItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Catálogo de KPI One: códigos de local, marcas y nombres. */
data class KpiCatalog(
    val codes: List<String>,
    val brands: List<String>,
    val names: Map<String, String>,
)

/** Una página de inventario. */
data class InventoryPage(
    val items: List<StockItem>,
    val total: Int,
)

class KpiHttpException(val statusCode: Int, message: String) : IOException(message)

class SessionExpiredException : Exception("La sesión de KPI One expiró")

/**
 * Cliente único contra KPI One. Lo usan la búsqueda en vivo
 * ([RemoteStockRepository]) y la descarga masiva ([StockBulkSync]).
 *
 * Sin servidor intermedio: login por cookie, catálogo y
 * `inventory-browse` paginado. Los reintentos y el re-login viven acá
 * para que ambos caminos se comporten igual.
 */
class KpiOneClient(
    private val session: KpiSessionStore,
    baseUrl: String = BASE_URL,
    private val http: OkHttpClient = defaultHttpClient(session),
    private val buildCredentials: () -> Pair<String, String>? = {
        val email = BuildConfig.KP_EMAIL
        val password = BuildConfig.KP_PASSWORD
        if (email.isBlank() || password.isBlank()) null else email to password
    },
) {
    private val base = baseUrl.trimEnd('/')

    /** Dirección de KPI One (para abrir un comunicado en el navegador). */
    val urlBase: String get() = base
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var catalogCache: KpiCatalog? = null

    @Volatile
    private var catalogLoadedAt: Long = 0L

    fun hasSession(): Boolean = !session.cookie().isNullOrBlank()

    /** ¿Hay cookie, credenciales guardadas o credenciales de build para intentar? */
    fun puedeEntrar(): Boolean =
        hasSession() ||
            session.hayCredenciales() ||
            (session.autoLoginPermitido() && buildCredentials() != null)

    suspend fun ensureSession(): Boolean = withContext(Dispatchers.IO) {
        if (hasSession()) return@withContext true
        loginAutomatico()
    }

    suspend fun login(email: String, password: String): Boolean =
        withContext(Dispatchers.IO) { loginBlocking(email.trim(), password) }

    fun logout() = session.borrarSesion()

    fun clearCatalogCache() {
        catalogCache = null
        catalogLoadedAt = 0L
    }

    suspend fun catalog(force: Boolean = false): KpiCatalog = withContext(Dispatchers.IO) {
        val cache = catalogCache
        val edad = System.currentTimeMillis() - catalogLoadedAt
        if (!force && cache != null && edad < CATALOG_TTL_MS) return@withContext cache

        val opciones = getJson("/api/b2b-reports/terreno/inventory-filter-options").jsonObject
        val codigos = opciones["storeCodes"]?.jsonArray.orEmpty()
            .mapNotNull { it.texto() }
            .distinct()
        val marcas = opciones["brands"]?.jsonArray.orEmpty()
            .mapNotNull { it.texto() }
            .distinct()
            .sorted()
        // El maestro de nombres es cosmético: si falla, seguimos con el código.
        val nombres = runCatching { nombresDeLocales() }.getOrDefault(emptyMap())
        val resultado = KpiCatalog(codigos, marcas, nombres)
        catalogCache = resultado
        catalogLoadedAt = System.currentTimeMillis()
        resultado
    }

    suspend fun fetchInventory(
        storeCodes: List<String>,
        brand: String? = null,
        query: String = "",
        offset: Int = 0,
        limit: Int = LIMIT,
    ): InventoryPage = withContext(Dispatchers.IO) {
        val url = buildString {
            append("/api/b2b-reports/terreno/inventory-browse?")
            if (storeCodes.isNotEmpty()) {
                append("storeCodes=").append(encode(storeCodes.joinToString(","))).append("&")
            }
            if (!brand.isNullOrBlank()) {
                append("brands=").append(encode(brand)).append("&")
            }
            if (query.isNotBlank()) {
                append("q=").append(encode(query)).append("&")
            }
            append("limit=").append(limit).append("&offset=").append(offset)
        }
        val root = getJson(url).jsonObject
        val items = root["items"]?.jsonArray.orEmpty().mapNotNull { it.aItem() }
        val total = root["pagination"]?.jsonObject?.get("total")?.numero()?.toInt() ?: items.size
        InventoryPage(items, total)
    }

    /**
     * OSA de la última visita de un local+marca dentro de la ventana.
     *
     * KPI One no expone un endpoint plano de respuestas: la respuesta OSA vive
     * dentro del survey de una visita ("¿El producto está presente en
     * góndola?"). Se buscan las fotos/visitas del par y se baja el survey de la
     * más reciente. Sin visita en la ventana devuelve lista vacía (no es error).
     */
    suspend fun fetchOsaReciente(
        storeCode: String,
        brand: String,
        desde: LocalDate,
        hasta: LocalDate,
    ): List<OsaRespuestaRemota> = withContext(Dispatchers.IO) {
        val visita = buscarVisitaReciente(storeCode, brand, desde, hasta)
            ?: return@withContext emptyList()
        descargarOsa(storeCode, visita)
    }

    /**
     * Comunicados de KPI One (`anteriores` suma los que ya no están vigentes). Solo lectura: la app nunca llama
     * `POST /api/circulares/:id/vista` (leída/entendido), eso marcaría el comunicado en KPI One.
     */
    suspend fun novedades(anteriores: Boolean = false): Novedad.Respuesta = withContext(Dispatchers.IO) {
        Novedad.leer(getJson("/api/circulares/novedades" + if (anteriores) "?anteriores=1" else ""))
    }

    /** Adjunto de una novedad: la ruta puede ser relativa a KPI One; la cookie solo viaja a ese host. */
    suspend fun datosAdjunto(ruta: String): ByteArray = withContext(Dispatchers.IO) {
        val url = if (ruta.startsWith("http")) ruta else base + (if (ruta.startsWith("/")) ruta else "/$ruta")
        val propio = url.toHttpUrl().host == base.toHttpUrl().host
        val pedido = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        // El cliente de KPI One agrega la cookie a todo: un host ajeno usa uno limpio.
        val respuesta = if (propio) executeWithRetry(pedido) else clienteExterno.newCall(pedido).execute()
        respuesta.use { r ->
            if (!r.isSuccessful) throw KpiHttpException(r.code, "")
            r.body?.bytes() ?: ByteArray(0)
        }
    }

    // ── Internos ───────────────────────────────────────────────────

    private val clienteExterno by lazy { OkHttpClient() }

    private fun loginAutomatico(): Boolean {
        val credenciales = session.credenciales()
            ?: (if (session.autoLoginPermitido()) buildCredentials() else null)
            ?: return false
        return loginBlocking(credenciales.first, credenciales.second)
    }

    private fun loginBlocking(email: String, password: String): Boolean {
        if (email.isBlank() || password.isBlank()) return false
        // Un login fallido no debe dejar viva una cookie vieja.
        session.borrarSesion()
        val cuerpo = buildJsonObject {
            put("email", email)
            put("password", password)
        }.toString()
        val request = Request.Builder()
            .url(base + "/api/auth/login")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .post(cuerpo.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return runCatching {
            http.newCall(request).execute().use { respuesta ->
                val cookie = respuesta.headers("Set-Cookie")
                    .mapNotNull { header ->
                        header.substringBefore(";").takeIf { it.contains("=") }
                    }
                    .joinToString("; ")
                respuesta.body?.close()
                if (!respuesta.isSuccessful || cookie.isBlank()) return@use false
                // Si el Keystore no puede cifrar, no damos la sesión por buena.
                session.guardarCookie(cookie) && !session.cookie().isNullOrBlank()
            }
        }.getOrDefault(false)
    }

    /**
     * GET con cookie. Si KPI One devuelve 401/403 o HTML (sesión vencida),
     * borra la cookie, hace un login automático y reintenta una sola vez.
     */
    private fun getJson(path: String): JsonElement {
        var reingreso = false
        while (true) {
            val request = Request.Builder()
                .url(if (path.startsWith("http")) path else base + path)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .build()
            var reintentar = false
            executeWithRetry(request).use { respuesta ->
                val cuerpo = respuesta.body?.string().orEmpty()
                val esHtml = cuerpo.trimStart().startsWith("<")
                val sinSesion = respuesta.code == 401 || respuesta.code == 403 ||
                    (respuesta.isSuccessful && esHtml)
                if (sinSesion) {
                    session.borrarSesion()
                    if (!reingreso && loginAutomatico()) {
                        reingreso = true
                        reintentar = true
                    } else {
                        throw SessionExpiredException()
                    }
                } else {
                    if (!respuesta.isSuccessful) {
                        throw KpiHttpException(respuesta.code, cuerpo.take(200))
                    }
                    return json.parseToJsonElement(cuerpo)
                }
            }
            if (!reintentar) throw IllegalStateException("No se pudo completar la solicitud")
        }
    }

    private fun executeWithRetry(request: Request): Response {
        var intento = 0
        while (true) {
            try {
                val respuesta = http.newCall(request).execute()
                if (respuesta.code == 429 || respuesta.code >= 500) {
                    // El reporte "ocupado" del servidor tarda ~30 s por intento:
                    // reintentarlo 3 veces dejaba la búsqueda colgada minuto y
                    // medio antes de caer al snapshot. Un solo reintento.
                    val max = if (reporteOcupado(respuesta)) MAX_REINTENTOS_OCUPADO else MAX_REINTENTOS
                    if (intento >= max) return respuesta
                    val espera = respuesta.header("Retry-After")
                        ?.toLongOrNull()
                        ?.times(1_000)
                        ?: BACKOFF_MS[intento.coerceAtMost(BACKOFF_MS.lastIndex)]
                    respuesta.close()
                    Thread.sleep(espera)
                    intento++
                    continue
                }
                return respuesta
            } catch (e: IOException) {
                if (intento >= MAX_REINTENTOS) throw e
                Thread.sleep(BACKOFF_MS[intento.coerceAtMost(BACKOFF_MS.lastIndex)])
                intento++
            }
        }
    }

    /**
     * KPI One responde 503 con "El reporte está temporalmente ocupado" cuando la
     * consulta es grande y el servidor está cargado. Se detecta sin consumir el
     * cuerpo para poder avisar distinto y no reintentar de más.
     */
    private fun reporteOcupado(respuesta: Response): Boolean =
        respuesta.code == 503 && runCatching {
            respuesta.peekBody(256).string().contains("ocupado", ignoreCase = true)
        }.getOrDefault(false)

    private fun nombresDeLocales(): Map<String, String> {
        val salida = linkedMapOf<String, String>()
        var offset = 0
        var paginas = 0
        while (paginas < MAX_PAGINAS_STORES) {
            val lista = getJson("/api/stores?limit=500&offset=$offset").jsonArray
            if (lista.isEmpty()) break
            lista.forEach { elemento ->
                val obj = elemento.jsonObject
                val codigo = obj["storeCode"]?.texto() ?: return@forEach
                val nombre = obj["name"]?.texto() ?: return@forEach
                salida[codigo] = nombre
            }
            if (lista.size < 500) break
            offset += 500
            paginas++
        }
        return salida
    }

    private fun JsonElement?.texto(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonElement?.numero(): Double? =
        (this as? JsonPrimitive)?.content?.toDoubleOrNull()

    private fun JsonElement?.entero(): Int? =
        (this as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

    private fun JsonElement.aItem(): StockItem? {
        val obj = this as? JsonObject ?: return null
        val codigo = obj["store_code"]?.texto() ?: return null
        return StockItem(
            storeCode = codigo,
            storeName = obj["store_name"]?.texto().orEmpty(),
            brand = obj["brand_raw"]?.texto().orEmpty(),
            product = obj["product_desc_raw"]?.texto().orEmpty(),
            sku = obj["sku_b2b_raw"]?.texto().orEmpty(),
            stockUnits = obj["stock_units"]?.numero() ?: 0.0,
            transitUnits = obj["transit_units"]?.numero(),
            snapshotDate = obj["snapshot_date"]?.texto().orEmpty(),
            quiebre = obj["quiebre"]?.entero() == 1,
            daysOfInventory = obj["days_of_inventory"]?.entero(),
            // La venta viene en la misma respuesta que el stock: sirve para la
            // cobertura desde la primera sincronización, sin pedir nada extra.
            saleLastWeek = obj["sale_last_week"]?.entero(),
            saleLast4w = obj["sale_last_4w"]?.entero(),
            // IDs internos: la OSA se cruza por store_id/product_id y no por
            // texto, que puede venir con descripciones distintas.
            storeId = obj["store_id"]?.entero(),
            productId = obj["product_id"]?.entero(),
        )
    }

    private data class FotoVisita(
        val id: Int,
        val fecha: String,
    )

    /**
     * Visita (foto) más reciente del local+marca. El browse de KPI One viene
     * ordenado de más nueva a más vieja: con limit=1 alcanza.
     */
    private fun buscarVisitaReciente(
        storeCode: String,
        brand: String,
        desde: LocalDate,
        hasta: LocalDate,
    ): FotoVisita? {
        val url = buildString {
            append("/api/admin/photos/browse?storeCodes=").append(encode(storeCode))
            if (brand.isNotBlank()) append("&brands=").append(encode(brand))
            append("&startDate=").append(desde)
            append("&endDate=").append(hasta)
            append("&limit=1&page=1")
        }
        val root = getJson(url).jsonObject
        val registro = root["records"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        val id = registro["id"]?.entero() ?: return null
        val fecha = registro["date"]?.texto()
            ?: registro["uploadDate"]?.texto()
            ?: return null
        return FotoVisita(id, fecha)
    }

    /** Respuestas OSA (sí/no) dentro del survey de una visita. */
    private fun descargarOsa(
        storeCode: String,
        visita: FotoVisita,
    ): List<OsaRespuestaRemota> {
        val root = getJson("/api/admin/photos/survey-data/" + visita.id).jsonObject
        val respuestas = root["osa"]?.jsonObject?.get("responses")?.jsonArray
            ?: return emptyList()
        return respuestas.mapNotNull { elemento ->
            val obj = elemento as? JsonObject ?: return@mapNotNull null
            val answer = obj["answer"]?.texto()?.lowercase()
            if (answer != "si" && answer != "no") return@mapNotNull null
            OsaRespuestaRemota(
                storeCode = storeCode,
                productId = obj["productId"]?.entero(),
                sku = obj["productSku"]?.texto().orEmpty(),
                respuesta = answer == "si",
                fecha = obj["respondedAt"]?.texto().orEmpty(),
                visitaFecha = visita.fecha,
                motivo = obj["notes"]?.texto()?.takeIf(String::isNotBlank),
                stockContado = obj["finalStock"]?.numero(),
                stockB2bVisita = obj["b2bStock"]?.numero(),
            )
        }
    }

    private fun encode(valor: String): String = URLEncoder.encode(valor, "UTF-8")

    companion object {
        const val BASE_URL = "https://kpione-app-production.up.railway.app"
        const val LIMIT = 500
        private const val CATALOG_TTL_MS = 60 * 60 * 1000L
        private const val MAX_REINTENTOS = 3
        /** Un reintento extra cuando el server avisa "reporte ocupado". */
        private const val MAX_REINTENTOS_OCUPADO = 1
        private const val MAX_PAGINAS_STORES = 10
        private val BACKOFF_MS = longArrayOf(800L, 2_000L, 4_000L)
        private const val USER_AGENT = "RutaMercaderistas/" + BuildConfig.VERSION_NAME + " (Android)"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(session: KpiSessionStore): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                // Techo total por request: si el servidor gotea, el readTimeout
                // se renueva en cada byte y la búsqueda queda colgada. Con el
                // callTimeout cae al snapshot en lugar de no terminar nunca.
                .callTimeout(90, TimeUnit.SECONDS)
                // HTTP/2 + Connection pooling: reusa conexiones TLS,
                // evita handshake en cada request (KPI One en Railway soporta h2).
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
                .addInterceptor { chain ->
                    val cookie = session.cookie()
                    val builder = chain.request().newBuilder()
                    // No fijar "Accept-Encoding": OkHttp agrega "gzip" y
                    // descomprime la respuesta él mismo. Si el interceptor lo
                    // ponía a mano, el servidor comprimía igual y el cuerpo
                    // llegaba comprimido: json.parseToJsonElement fallaba con
                    // los bytes 1f 8b de gzip y la búsqueda caía al snapshot.
                    if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
                    chain.proceed(builder.build())
                }
                .build()
    }
}
