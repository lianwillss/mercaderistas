package com.rutamercaderistas

object Constants {
    // Respaldo: stock.json ya procesado (catálogo + filas). La vía principal
    // es StockBulkSync dentro de la app; esto se usa si KPI One falla.
    // Ejemplo Drive: https://drive.usercontent.google.com/download?id=<ID>&export=download
    const val STOCK_JSON_URL =
        "https://drive.usercontent.google.com/download?id=1_LRvsIM_gzsaACGfmdNaZkNNEET1dyXz&export=download"

    const val DRIVE_EXPORT_URL = "https://docs.google.com/spreadsheets/d/18PejQq99XzNyTDf0fFku0hHwMs2sG1X5/export?format=xlsx"

    // Presencia anónima (tools/presencia/Code.gs en el repo iOS). Vacíos = no se envía nada.
    // El token solo permite registrar latidos; el de lectura no está en ningún repo.
    const val PRESENCIA_URL =
        "https://script.google.com/macros/s/AKfycbz_-xAE3dWLWcNi2M_EO2HaUT3nC2_wUYlDq4HDvQZI2MUWKj0B_7tmIyQiWoAp0-7_/exec"
    const val PRESENCIA_TOKEN = "f3a5b473f68542278f6d86afb7e9788c"

    // Manual de marcas: no va en el APK, se descarga una vez (ver pdf/ManualFile).
    // La URL apunta a un commit fijo para que cada versión reciba exactamente su manual.
    // Si cambia manual/manual_marcas.pdf, actualizar URL, tamaño y SHA-256 (ManualFileTest lo exige).
    const val MANUAL_URL =
        "https://raw.githubusercontent.com/lianwillss/mercaderistas/53bc4adefc100e4024fc347a16ec90f42b5f4257/app/src/main/res/raw/manual_marcas.pdf"
    const val MANUAL_BYTES = 14_430_596L
    const val MANUAL_SHA256 = "503271674c3cb5ad93799dbcdc662ef191706c3f4d644444bda83e0a0204b1ea"

    const val CONNECT_TIMEOUT_MS = 30_000
    const val READ_TIMEOUT_MS = 60_000
    const val MAX_RETRIES = 3
    const val RETRY_BACKOFF_MS = 1_000L

    // Intervalo mínimo entre auto-chequeos del rutero al abrir la app.
    const val AUTO_SYNC_MIN_INTERVAL_MS = 15 * 60 * 1000L

    const val UPDATE_SUPPRESS_DAYS_MS = 86_400_000L
}
