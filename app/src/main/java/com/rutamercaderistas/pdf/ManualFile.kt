package com.rutamercaderistas.pdf

import android.content.Context
import com.rutamercaderistas.R
import timber.log.Timber
import java.io.File

/**
 * Copia de trabajo del manual en `filesDir` (PdfRenderer necesita un archivo,
 * no un recurso). Se borra en cada actualización de la app para recoger el
 * manual que traiga la versión nueva.
 */
object ManualFile {
    const val NAME = "manual_marcas.pdf"

    fun file(context: Context): File = File(context.filesDir, NAME)

    /**
     * Deja el manual listo y devuelve el archivo, o null si no se pudo copiar.
     * Bloquea (~14 MB): llamar fuera del hilo principal. Copia a un temporal y
     * renombra, así una copia cortada nunca queda como si fuera el manual.
     */
    fun ensure(context: Context): File? {
        val dest = file(context)
        if (dest.length() > 0) return dest
        val tmp = File(context.filesDir, "$NAME.tmp")
        return try {
            context.resources.openRawResource(R.raw.manual_marcas).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (!tmp.renameTo(dest)) error("No se pudo renombrar ${tmp.name}")
            Timber.d("Manual copiado desde raw: %d bytes", dest.length())
            dest
        } catch (e: Exception) {
            Timber.e(e, "Error copiando el manual desde raw")
            tmp.delete()
            null
        }
    }
}
