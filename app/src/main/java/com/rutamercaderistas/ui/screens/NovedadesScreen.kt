package com.rutamercaderistas.ui.screens

import android.content.ClipData
import androidx.core.net.toUri
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rutamercaderistas.data.novedades.Novedad
import com.rutamercaderistas.data.novedades.textoCompartirNovedad
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppButtonVariant
import com.rutamercaderistas.ui.components.DropletToast
import com.rutamercaderistas.ui.components.ScreenHeader
import com.rutamercaderistas.ui.theme.AccentBlueSoft
import com.rutamercaderistas.ui.theme.AccentBlueText
import com.rutamercaderistas.ui.theme.AccentGreenText
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.RedSoft
import com.rutamercaderistas.viewmodel.NovedadesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FORMATO_FECHA: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es-CL")).withZone(ZoneId.systemDefault())

private fun fechaNovedad(n: Novedad): String? = n.desde?.let { FORMATO_FECHA.format(Instant.ofEpochMilli(it)) }

/** Comunicados de KPI One. Solo lectura: nunca se marca "entendido" desde la app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovedadesScreen(
    onBack: () -> Unit,
    viewModel: NovedadesViewModel = hiltViewModel(),
) {
    val dimens = LocalAppDimens.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var seleccionadaId by rememberSaveable { mutableStateOf<String?>(null) }
    var verAnteriores by rememberSaveable { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { viewModel.alAbrir() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.alAbrir() }

    val seleccionada = seleccionadaId?.let { id ->
        (ui.vigentes + ui.anteriores).firstOrNull { it.id == id }
    }
    BackHandler(enabled = seleccionada != null) { seleccionadaId = null }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
        ) {
            ScreenHeader(
                title = if (seleccionada != null) "Novedad" else "Novedades KPI One",
                onBack = { if (seleccionada != null) seleccionadaId = null else onBack() },
            )
            when {
                seleccionada != null -> DetalleNovedad(
                    n = seleccionada,
                    urlBase = viewModel.urlBase,
                    datosAdjunto = viewModel::datosAdjunto,
                    onToast = { toast = it },
                )
                ui.sinAcceso -> Estado("Falta el acceso a KPI One. Ingresa tus credenciales en Ajustes para ver las novedades.")
                else -> PullToRefreshBox(
                    isRefreshing = ui.cargando,
                    onRefresh = viewModel::actualizar,
                    modifier = Modifier.weight(1f),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = dimens.spacingLg, end = dimens.spacingLg, top = dimens.spacingSm,
                            bottom = dimens.scrollBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(dimens.spacingSm),
                    ) {
                        item(key = "resumen", contentType = "resumen") {
                            Text(
                                text = if (ui.pendientes == 0) "Al día" else
                                    "${ui.pendientes} pendiente${if (ui.pendientes == 1) "" else "s"} en KPI One",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (ui.pendientes == 0) AccentGreenText else AccentBlueText,
                            )
                        }
                        ui.error?.let { e ->
                            item(key = "error", contentType = "aviso") { Aviso(e, MaterialTheme.colorScheme.error, RedSoft) }
                        }
                        if (ui.vigentes.isEmpty() && !ui.cargando && ui.error == null) {
                            item(key = "vacio", contentType = "aviso") {
                                Text("No hay novedades vigentes.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        items(ui.vigentes, key = { "v" + it.id }, contentType = { "novedad" }) { n ->
                            FilaNovedad(n) { seleccionadaId = n.id }
                        }
                        item(key = "anteriores", contentType = "boton") {
                            AppButton(
                                text = if (verAnteriores) "Ocultar novedades anteriores" else "Ver novedades anteriores",
                                variant = AppButtonVariant.Text,
                                onClick = {
                                    verAnteriores = !verAnteriores
                                    if (verAnteriores && ui.anteriores.isEmpty()) viewModel.cargarAnteriores()
                                },
                            )
                        }
                        if (verAnteriores) {
                            if (ui.cargandoAnteriores) {
                                item(key = "cargando-ant", contentType = "aviso") {
                                    Text("Cargando…", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            items(ui.anteriores, key = { "a" + it.id }, contentType = { "novedad" }) { n ->
                                FilaNovedad(n) { seleccionadaId = n.id }
                            }
                        }
                    }
                }
            }
        }
        DropletToast(message = toast, onTimeout = { toast = null })
    }
}

@Composable
private fun Estado(texto: String) {
    val dimens = LocalAppDimens.current
    Text(
        text = texto,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(dimens.spacingLg),
    )
}

@Composable
private fun Aviso(texto: String, color: Color, fondo: Color) {
    val dimens = LocalAppDimens.current
    Text(
        text = texto,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(fondo)
            .padding(dimens.spacingMd),
    )
}

@Composable
private fun Etiqueta(n: Novedad) {
    val (texto, color, fondo) = when {
        n.anterior -> Triple("Anterior", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
        n.entendido -> Triple("Entendido", AccentGreenText, MaterialTheme.colorScheme.surfaceVariant)
        else -> Triple("Pendiente", AccentBlueText, AccentBlueSoft)
    }
    Text(
        text = texto,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(fondo)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun FilaNovedad(n: Novedad, onClick: () -> Unit) {
    val dimens = LocalAppDimens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchMin)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(dimens.spacingXs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm)) {
            Text(
                n.titulo,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
            Etiqueta(n)
        }
        Text(
            listOfNotNull(n.alcance, fechaNovedad(n)).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (n.cuerpo.isNotEmpty()) {
            Text(n.cuerpo, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        }
    }
}

@Composable
private fun DetalleNovedad(
    n: Novedad,
    urlBase: String,
    datosAdjunto: suspend (String) -> ByteArray,
    onToast: (String) -> Unit,
) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    val texto = textoCompartirNovedad(n, fechaNovedad(n))
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(dimens.spacingMd),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm)) {
            Text(n.titulo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Etiqueta(n)
        }
        Text(
            listOfNotNull(n.alcance, fechaNovedad(n)).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (n.cuerpo.isNotEmpty()) {
            SelectionContainer { Text(n.cuerpo, style = MaterialTheme.typography.bodyMedium) }
        }
        n.adjuntos.forEach { a ->
            if (a.tipo == Novedad.Adjunto.Tipo.IMAGEN) {
                AdjuntoImagen(a, datosAdjunto)
            } else {
                val destino = if (a.url.startsWith("http")) a.url else urlBase + a.url
                Text(
                    text = a.nombre,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AccentBlueText,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .heightIn(min = dimens.touchMin)
                        .clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, destino.toUri()))
                            }
                        }
                        .padding(vertical = dimens.spacingSm),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm)) {
            AppButton(
                text = "Compartir",
                icon = Icons.Outlined.Share,
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, texto)
                    }
                    context.startActivity(Intent.createChooser(intent, "Compartir novedad"))
                },
            )
            AppButton(
                text = "Copiar",
                icon = Icons.Outlined.ContentCopy,
                variant = AppButtonVariant.Tonal,
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Novedad", texto))
                    onToast("Texto copiado")
                },
            )
        }
        if (n.pendiente) {
            Text(
                "Solo lectura: la app no marca la novedad como entendida. Ábrela en KPI One para confirmarla.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppButton(
                text = "Abrir KPI One",
                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                variant = AppButtonVariant.Outlined,
                onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, urlBase.toUri())) }
                },
            )
        }
    }
}

@Composable
private fun AdjuntoImagen(a: Novedad.Adjunto, datosAdjunto: suspend (String) -> ByteArray) {
    val anchoMax = LocalResources.current.displayMetrics.widthPixels
    val imagen by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, a.url, anchoMax) {
        value = runCatching {
            withContext(Dispatchers.IO) { decodificarAdjunto(datosAdjunto(a.url), anchoMax) }
        }.getOrNull()
    }
    imagen?.let {
        Image(
            bitmap = it,
            contentDescription = a.nombre,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
        )
    }
}

/**
 * Decodifica el adjunto sin pasar del ancho de pantalla (muestreo por potencias
 * de 2): una foto de varios MP no necesita su resolución completa en memoria.
 */
private fun decodificarAdjunto(bytes: ByteArray, anchoMax: Int): androidx.compose.ui.graphics.ImageBitmap? {
    val bordes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bordes)
    var muestra = 1
    while (bordes.outWidth / (muestra * 2) >= anchoMax) muestra *= 2
    val opciones = BitmapFactory.Options().apply { inSampleSize = muestra }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opciones)?.asImageBitmap()
}
