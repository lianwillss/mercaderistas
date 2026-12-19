package com.rutamercaderistas.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Un PDF abierto con [PdfRenderer]. El renderer solo admite una página abierta
 * a la vez, así que todo acceso (el visor, las miniaturas de la cuadrícula y el
 * precargado de las vecinas) pasa por un único lock. Las páginas a pantalla y
 * las miniaturas viven en cachés separadas: una miniatura de 150 px nunca se
 * reutiliza como si fuera la página completa.
 */
class PdfDocument private constructor(
    private val fd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) {
    val pageCount: Int = renderer.pageCount

    private val lock = Any()
    private var closed = false

    private val pages = bitmapCache(PAGE_CACHE_BYTES)
    private val thumbnails = bitmapCache(THUMBNAIL_CACHE_BYTES)

    /** Página [index] (0-based) de al menos [widthPx] de ancho. */
    suspend fun page(index: Int, widthPx: Int): Bitmap =
        withContext(Dispatchers.IO) { render(index, widthPx, pages) }

    /** Miniatura de la página [index] (0-based). */
    suspend fun thumbnail(index: Int): Bitmap =
        withContext(Dispatchers.IO) { render(index, THUMBNAIL_WIDTH_PX, thumbnails) }

    /**
     * Recorte nítido de la página [index] (0-based): el rectángulo de [width] x [height] px
     * que empieza en ([x], [y]) sobre la página completa dibujada a [pageWidthPx] de ancho.
     * El visor lo usa con zoom, para no ampliar un bitmap de resolución fija. Sin caché:
     * depende del zoom y de la zona visible.
     */
    suspend fun region(index: Int, pageWidthPx: Int, x: Int, y: Int, width: Int, height: Int): Bitmap =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                check(!closed) { "El PDF ya está cerrado" }
                renderer.openPage(index).use { page ->
                    val bitmap = createBitmap(width, height).apply { eraseColor(Color.WHITE) }
                    // La transformación va de puntos de página a píxeles del bitmap.
                    val k = pageWidthPx / page.width.toFloat()
                    val transform = Matrix().apply {
                        setScale(k, k)
                        postTranslate(-x.toFloat(), -y.toFloat())
                    }
                    page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }

    private fun render(index: Int, widthPx: Int, cache: LruCache<Int, Bitmap>): Bitmap =
        synchronized(lock) {
            check(!closed) { "El PDF ya está cerrado" }
            cache.get(index)?.takeIf { it.width >= widthPx }?.let { return it }
            renderer.openPage(index).use { page ->
                val height = (widthPx * page.height / page.width.toFloat()).roundToInt().coerceAtLeast(1)
                // PdfRenderer no limpia el destino: sin fondo, un slide transparente sale negro.
                val bitmap = createBitmap(widthPx, height).apply { eraseColor(Color.WHITE) }
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                cache.put(index, bitmap)
                bitmap
            }
        }

    /**
     * Cierra el documento sin bloquear al llamador: espera en un hilo de IO a
     * que termine el render en curso (cerrarlo a medias hace fallar al renderer).
     */
    fun close() {
        closer.launch {
            synchronized(lock) {
                if (closed) return@launch
                closed = true
                pages.evictAll()
                thumbnails.evictAll()
                renderer.close()
                fd.close()
            }
        }
    }

    companion object {
        private const val PAGE_CACHE_BYTES = 40 * 1024 * 1024
        private const val THUMBNAIL_CACHE_BYTES = 8 * 1024 * 1024
        private const val THUMBNAIL_WIDTH_PX = 240

        private val closer = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Abre [file]; lanza si no es un PDF legible. Bloquea: llamar fuera del hilo principal. */
        fun open(file: File): PdfDocument {
            val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return try {
                PdfDocument(fd, PdfRenderer(fd))
            } catch (e: Exception) {
                fd.close()
                throw e
            }
        }

        private fun bitmapCache(maxBytes: Int) = object : LruCache<Int, Bitmap>(maxBytes) {
            override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
        }
    }
}
