package com.rutamercaderistas.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.rutamercaderistas.data.jumbo.JumboOfertasStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Cargador mínimo de miniaturas de jumbo.cl (250 px): caché en memoria y sin librerías extra. */
private object JumboImagenes {
    private val http by lazy { JumboOfertasStore.clienteHttp() }
    private val cache = LruCache<String, ImageBitmap>(160)

    fun enCache(url: String): ImageBitmap? = cache.get(url)

    suspend fun cargar(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        cache.get(url)?.let { return@withContext it }
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                val bytes = r.takeIf { it.isSuccessful }?.body?.bytes() ?: return@use null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }.getOrNull()?.also { cache.put(url, it) }
    }
}

@Composable
fun JumboImagen(url: String, contentDescription: String?, modifier: Modifier = Modifier) {
    val imagen by produceState(initialValue = JumboImagenes.enCache(url), url) {
        if (value == null && url.isNotBlank()) value = JumboImagenes.cargar(url)
    }
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        imagen?.let {
            Image(
                bitmap = it,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}
