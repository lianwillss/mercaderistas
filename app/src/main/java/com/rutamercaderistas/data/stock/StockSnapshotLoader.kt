package com.rutamercaderistas.data.stock

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Snapshot de stock con su procedencia. */
class StockSnapshot(val data: DemoStockData, val origen: StockOrigin)

/**
 * Lee el snapshot de stock del disco: el archivo generado por la app manda
 * sobre el asset empaquetado. Hace I/O y parsea ~13k filas, así que nunca debe
 * llamarse en el hilo principal; `DemoStockRepository` lo invoca una sola vez y
 * la `Application` lo dispara en segundo plano al arrancar.
 */
@Singleton
class StockSnapshotLoader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun cargar(): StockSnapshot {
        val archivo = File(context.filesDir, "stock/stock.json")
        if (archivo.exists()) {
            val datos = runCatching { StockDemoData.parse(archivo.readText()) }
                .getOrNull()
                ?.takeIf { it.items.isNotEmpty() }
            if (datos != null) return StockSnapshot(datos, origenDelArchivo())
        }
        return StockSnapshot(StockDemoData.load(context), origenInicial())
    }

    private fun origenInicial(): StockOrigin =
        if (File(context.filesDir, "stock/stock.json").exists()) origenDelArchivo() else StockOrigin.ASSET

    private fun origenDelArchivo(): StockOrigin {
        val meta = File(context.filesDir, "stock/stock-meta.json")
        val source = if (meta.exists()) {
            runCatching { StockFileCodec.decodeMeta(meta.readText())?.source }.getOrNull()
        } else {
            null
        }
        return if (source == "drive") StockOrigin.DRIVE else StockOrigin.KPI_ONE
    }
}
