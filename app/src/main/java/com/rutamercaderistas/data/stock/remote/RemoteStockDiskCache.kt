package com.rutamercaderistas.data.stock.remote

import com.rutamercaderistas.data.stock.OsaRespuesta
import com.rutamercaderistas.data.stock.StockItem
import com.rutamercaderistas.data.stock.StockStorage
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Caché en disco de las búsquedas en vivo: serializa/deserializa las
 * entradas de [RemoteStockRepository] sin que el repositorio conozca el
 * formato del archivo.
 */
internal class RemoteStockDiskCache(private val storage: StockStorage) {

    /** DTOs para serialización de la caché en disco. */
    @Serializable
    private data class RemoteCacheDto(
        val v: Int = 1,
        val entries: List<RemoteCacheEntryDto> = emptyList(),
    )

    @Serializable
    private data class RemoteCacheEntryDto(
        val key: String,
        val items: List<StockItemDto>,
        val codigos: List<String>,
        val total: Int,
        val truncated: Boolean,
        val at: Long,
        val osaConsultada: Boolean = false,
    )

    @Serializable
    private data class StockItemDto(
        val productId: Int?,
        val sku: String,
        val product: String,
        val brand: String,
        val storeCode: String,
        val storeName: String,
        val stockUnits: Double,
        val transitUnits: Double?,
        val snapshotDate: String,
        val quiebre: Boolean,
        val daysOfInventory: Int?,
        val saleLastWeek: Int?,
        val saleLast4w: Int?,
        val storeId: Int?,
        val osa: OsaRespuestaDto?,
    )

    @Serializable
    private data class OsaRespuestaDto(
        val estaEnGondola: Boolean,
        val fecha: String,
        val visitaFecha: String,
        val motivo: String?,
        val stockContado: Double?,
        val stockB2bVisita: Double?,
    )

    private val diskJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
    
    /** Convierte CacheEntry a DTO para guardar en disco. */
    private fun RemoteStockRepository.CacheEntry.toDto(key: String): RemoteCacheEntryDto =
        RemoteCacheEntryDto(
            key = key,
            items = items.map { it.toDto() },
            codigos = codigos,
            total = total,
            truncated = truncated,
            at = at,
            osaConsultada = osaConsultada,
        )

    /** Convierte StockItem a DTO. */
    private fun StockItem.toDto(): StockItemDto = StockItemDto(
        productId = productId,
        sku = sku,
        product = product,
        brand = brand,
        storeCode = storeCode,
        storeName = storeName,
        stockUnits = stockUnits,
        transitUnits = transitUnits,
        snapshotDate = snapshotDate,
        quiebre = quiebre,
        daysOfInventory = daysOfInventory,
        saleLastWeek = saleLastWeek,
        saleLast4w = saleLast4w,
        storeId = storeId,
        osa = osa?.let { it.toDto() },
    )

    /** Convierte OsaRespuesta a DTO. */
    private fun OsaRespuesta.toDto(): OsaRespuestaDto = OsaRespuestaDto(
        estaEnGondola = estaEnGondola,
        fecha = fecha,
        visitaFecha = visitaFecha,
        motivo = motivo,
        stockContado = stockContado,
        stockB2bVisita = stockB2bVisita,
    )

    /** Convierte DTO a CacheEntry. */
    private fun RemoteCacheEntryDto.toEntry(): RemoteStockRepository.CacheEntry =
        RemoteStockRepository.CacheEntry(
            items = items.map { it.toItem() },
            codigos = codigos,
            total = total,
            truncated = truncated,
            at = at,
            osaConsultada = osaConsultada,
        )

    /** Convierte DTO a StockItem. */
    private fun StockItemDto.toItem(): StockItem = StockItem(
        storeCode = storeCode,
        storeName = storeName,
        brand = brand,
        product = product,
        sku = sku,
        stockUnits = stockUnits,
        transitUnits = transitUnits,
        snapshotDate = snapshotDate,
        quiebre = quiebre,
        daysOfInventory = daysOfInventory,
        saleLastWeek = saleLastWeek,
        saleLast4w = saleLast4w,
        storeId = storeId,
        productId = productId,
        osa = osa?.let { it.toRespuesta() },
    )

    /** Convierte DTO a OsaRespuesta. */
    private fun OsaRespuestaDto.toRespuesta(): OsaRespuesta = OsaRespuesta(
        estaEnGondola = estaEnGondola,
        fecha = fecha,
        visitaFecha = visitaFecha,
        motivo = motivo,
        stockContado = stockContado,
        stockB2bVisita = stockB2bVisita,
    )

    /** Carga la caché desde disco (filtra entradas >24h). */
    fun cargar(): Map<String, RemoteStockRepository.CacheEntry> = runCatching {
        val texto = storage.read(DISK_CACHE_FILE) ?: return@runCatching emptyMap()
        val dto = diskJson.decodeFromString<RemoteCacheDto>(texto)
        val ahora = System.currentTimeMillis()
        dto.entries
            .filter { ahora - it.at < 24 * 60 * 60_000L }
            .associate { it.key to it.toEntry() }
    }.getOrDefault(emptyMap())

    /** Guarda la caché en disco (async, no bloquea). */
    fun guardar(entries: Map<String, RemoteStockRepository.CacheEntry>) = runCatching {
        val dto = RemoteCacheDto(entries = entries.map { (k, v) -> v.toDto(k) })
        storage.writeAtomic(DISK_CACHE_FILE, diskJson.encodeToString(dto))
    }

    companion object {
        const val DISK_CACHE_FILE = "remote-stock-cache.json"
    }
}
