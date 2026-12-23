package com.rutamercaderistas.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.R
import com.rutamercaderistas.pdf.PdfDocument
import com.rutamercaderistas.ui.components.PdfGridModal
import com.rutamercaderistas.ui.components.ScreenHeader
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import com.rutamercaderistas.ui.theme.MotionSprings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

private const val NO_PAGE = -1
private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val MIN_RENDER_WIDTH_PX = 1440
private const val MAX_RENDER_WIDTH_PX = 2560
// Quietud del gesto antes de renderizar la zona ampliada a resolución de pantalla.
private const val DETAIL_SETTLE_MS = 120L

private sealed interface PdfLoad {
    data object Loading : PdfLoad
    data class Ready(val document: PdfDocument) : PdfLoad
    data class Failed(@StringRes val message: Int) : PdfLoad
}

private sealed interface PageBitmap {
    data object Loading : PageBitmap
    data object Failed : PageBitmap
    data class Ready(val bitmap: Bitmap) : PageBitmap
}

/**
 * Visor de la ficha de una marca: [pageStart]..[pageEnd] (0-based, ambas
 * incluidas) del manual. Se desliza entre páginas, se amplía con pellizco o
 * doble toque y la cuadrícula salta a cualquiera de ellas. [prepareFile] deja
 * el PDF listo si aún no existe (primera apertura tras instalar o actualizar).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    pdfFile: File?,
    brandName: String?,
    pageStart: Int,
    pageEnd: Int,
    onClose: () -> Unit,
    prepareFile: (suspend () -> Unit)? = null,
) {
    val initial: PdfLoad = remember(pdfFile) {
        when {
            pdfFile == null -> PdfLoad.Failed(R.string.pdf_no_disponible)
            !pdfFile.exists() && prepareFile == null -> PdfLoad.Failed(R.string.pdf_archivo_no_encontrado)
            else -> PdfLoad.Loading
        }
    }
    val load by produceState(initial, pdfFile) {
        if (pdfFile == null || initial !is PdfLoad.Loading) return@produceState
        value = withContext(Dispatchers.IO) {
            // Se llama siempre: también reemplaza un manual de una versión anterior.
            prepareFile?.invoke()
            // La descarga bloquea: si mientras tanto se cerró el visor, no abrir el documento.
            ensureActive()
            if (!pdfFile.exists()) {
                PdfLoad.Failed(
                    if (prepareFile != null) R.string.pdf_manual_sin_conexion else R.string.pdf_archivo_no_encontrado,
                )
            } else {
                try {
                    PdfLoad.Ready(PdfDocument.open(pdfFile))
                } catch (e: Exception) {
                    Timber.e(e, "No se pudo abrir el manual de marcas")
                    PdfLoad.Failed(R.string.pdf_error_carga)
                }
            }
        }
    }
    // Se fija el valor: al cambiar de Loading a Ready el efecto anterior se limpia
    // con el estado ya nuevo, y no debe cerrar el documento recién abierto.
    val opened = (load as? PdfLoad.Ready)?.document
    DisposableEffect(opened) {
        onDispose { opened?.close() }
    }

    val title = brandName ?: stringResource(R.string.pdf_manual_marcas)
    // Primera vez: el manual aún se está bajando y conviene decirlo.
    val firstDownload = remember(pdfFile) { prepareFile != null && pdfFile?.exists() == false }
    when (val state = load) {
        is PdfLoad.Ready -> PdfReader(state.document, title, pageStart, pageEnd, onClose)
        else -> Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            ScreenHeader(title = title, onBack = onClose)
            Box(modifier = Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state is PdfLoad.Failed) {
                    PdfMessage(state.message)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PdfLoading()
                        if (firstDownload) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.pdf_descargando_manual),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfReader(
    document: PdfDocument,
    title: String,
    pageStart: Int,
    pageEnd: Int,
    onClose: () -> Unit,
) {
    val first = pageStart.coerceIn(0, document.pageCount - 1)
    val last = pageEnd.coerceIn(first, document.pageCount - 1)
    val count = last - first + 1
    val pagerState = rememberPagerState(pageCount = { count })
    val scope = rememberCoroutineScope()
    var zoomedPage by remember { mutableIntStateOf(NO_PAGE) }
    var showGrid by rememberSaveable { mutableStateOf(false) }
    val renderWidth = (LocalWindowInfo.current.containerSize.width * 2)
        .coerceIn(MIN_RENDER_WIDTH_PX, MAX_RENDER_WIDTH_PX)

    val haptics = LocalHapticFeedback.current
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.drop(1).collect {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    BackHandler(enabled = showGrid) { showGrid = false }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenHeader(
                title = title,
                onBack = onClose,
                trailingContent = {
                    if (count > 1) {
                        Text(
                            text = stringResource(R.string.pdf_pagina_formato, pagerState.currentPage + 1, count),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(onClick = { showGrid = true }) {
                            Icon(
                                imageVector = Icons.Filled.Apps,
                                contentDescription = stringResource(R.string.pdf_vista_cuadricula_cd),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    ),
                // Las vecinas se renderizan antes de llegar a ellas.
                beyondViewportPageCount = 1,
                // Con zoom, arrastrar mueve la página en vez de cambiarla.
                userScrollEnabled = zoomedPage == NO_PAGE,
                key = { first + it },
            ) { page ->
                PdfPage(
                    document = document,
                    pageIndex = first + page,
                    renderWidth = renderWidth,
                    onZoomedChange = { isZoomed ->
                        if (isZoomed) zoomedPage = page else if (zoomedPage == page) zoomedPage = NO_PAGE
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showGrid,
            enter = scaleIn(initialScale = 0.9f) + fadeIn(),
            exit = scaleOut(targetScale = 0.9f) + fadeOut(),
        ) {
            PdfGridModal(
                brandName = title,
                document = document,
                pages = first..last,
                currentPage = first + pagerState.currentPage,
                onPageSelected = { docPage ->
                    showGrid = false
                    scope.launch { pagerState.scrollToPage(docPage - first) }
                },
                onDismiss = { showGrid = false },
            )
        }
    }
}

@Composable
private fun PdfPage(
    document: PdfDocument,
    pageIndex: Int,
    renderWidth: Int,
    onZoomedChange: (Boolean) -> Unit,
) {
    val page by produceState<PageBitmap>(PageBitmap.Loading, document, pageIndex, renderWidth) {
        value = try {
            PageBitmap.Ready(document.page(pageIndex, renderWidth))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "No se pudo renderizar la página %d", pageIndex)
            PageBitmap.Failed
        }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val state = page) {
            PageBitmap.Loading -> PdfLoading()
            PageBitmap.Failed -> PdfMessage(R.string.pdf_error_carga)
            is PageBitmap.Ready -> ZoomableBox(
                aspectRatio = state.bitmap.width.toFloat() / state.bitmap.height,
                baseWidthPx = state.bitmap.width,
                onZoomedChange = onZoomedChange,
                renderDetail = { r -> document.region(pageIndex, r.pageWidthPx, r.x, r.y, r.width, r.height) },
            ) {
                val image = remember(state.bitmap) { state.bitmap.asImageBitmap() }
                Image(
                    bitmap = image,
                    contentDescription = stringResource(R.string.pdf_pagina_cd, pageIndex + 1),
                    contentScale = ContentScale.Fit,
                    // Mipmaps al reducir el bitmap (2x la pantalla) a tamaño de pantalla: texto sin dientes.
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Recorte de la página ya renderizado a resolución de pantalla, listo para dibujar sobre el bitmap base. */
private class Detail(val region: DetailRegion, val image: ImageBitmap)

/**
 * Pellizco para ampliar, arrastre para mover (solo con zoom) y doble toque para
 * alternar. Con zoom 1 un dedo no se consume, así el pager sigue deslizando.
 *
 * Ampliar solo estira el bitmap base ([baseWidthPx] de ancho), que se pixela. Por eso,
 * cuando el gesto se quieta, [renderDetail] vuelve a renderizar la zona visible a la
 * resolución real de pantalla y se dibuja encima; el base queda debajo para que nunca
 * se vea el fondo vacío mientras llega (ni si el recorte falla).
 */
@Composable
private fun ZoomableBox(
    aspectRatio: Float,
    baseWidthPx: Int,
    onZoomedChange: (Boolean) -> Unit,
    renderDetail: suspend (DetailRegion) -> Bitmap,
    content: @Composable () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val reducedMotion = LocalReducedMotionEnabled.current
    val currentOnZoomedChange by rememberUpdatedState(onZoomedChange)
    val currentRenderDetail by rememberUpdatedState(renderDetail)
    val scope = rememberCoroutineScope()
    var zoomAnimation by remember { mutableStateOf<Job?>(null) }
    var detail by remember { mutableStateOf<Detail?>(null) }

    LaunchedEffect(scale > 1f) { currentOnZoomedChange(scale > 1f) }
    LaunchedEffect(aspectRatio, baseWidthPx) {
        snapshotFlow { Triple(scale, offset, boxSize) }.collectLatest { (s, o, size) ->
            // collectLatest cancela este bloque en cada cambio: el delay lo vuelve un "esperar a que se quiete".
            delay(DETAIL_SETTLE_MS)
            val region = detailRegion(size.width, size.height, aspectRatio, s, o.x, o.y, baseWidthPx)
            if (region == null) {
                detail = null
                return@collectLatest
            }
            val tight = detailRegion(size.width, size.height, aspectRatio, s, o.x, o.y, baseWidthPx, margin = 0f)
            if (tight != null && detail?.region?.covers(tight) == true) return@collectLatest
            detail = try {
                Detail(region, currentRenderDetail(region).asImageBitmap())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "No se pudo renderizar el detalle de la página")
                null
            } catch (e: OutOfMemoryError) {
                Timber.w(e, "Sin memoria para el detalle de la página")
                null
            }
        }
    }
    // Si la página sale de composición con zoom, el pager no puede quedar bloqueado.
    DisposableEffect(Unit) { onDispose { currentOnZoomedChange(false) } }

    // Con el pivote al centro, lo máximo que se puede mover es lo que sobra de la página
    // ya ajustada a la caja y ampliada; si cabe entera en un eje, ese eje no se mueve.
    fun clamped(value: Offset, forScale: Float): Offset {
        val fitWidth = minOf(boxSize.width.toFloat(), boxSize.height * aspectRatio)
        val fitHeight = minOf(boxSize.height.toFloat(), boxSize.width / aspectRatio)
        val maxX = maxOf(0f, (fitWidth * forScale - boxSize.width) / 2f)
        val maxY = maxOf(0f, (fitHeight * forScale - boxSize.height) / 2f)
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    // Desplazamiento tras cambiar el zoom dejando fijo el punto bajo [focus] (relativo al centro).
    fun zoomAround(focus: Offset, newScale: Float, pan: Offset): Offset =
        focus - (focus - offset) * (newScale / scale) + pan

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .clipToBounds()
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val target = if (scale > 1f) 1f else DOUBLE_TAP_ZOOM
                        val focus = tap - Offset(boxSize.width / 2f, boxSize.height / 2f)
                        val fromScale = scale
                        val fromOffset = offset
                        val toOffset = if (target == 1f) {
                            Offset.Zero
                        } else {
                            clamped(zoomAround(focus, target, Offset.Zero), target)
                        }
                        zoomAnimation?.cancel()
                        zoomAnimation = scope.launch {
                            animate(
                                initialValue = 0f,
                                targetValue = 1f,
                                animationSpec = if (reducedMotion) snap() else MotionSprings.default(),
                            ) { t, _ ->
                                scale = fromScale + (target - fromScale) * t
                                offset = fromOffset + (toOffset - fromOffset) * t
                            }
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    zoomAnimation?.cancel()
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers >= 2 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val centroid = event.calculateCentroid()
                            // Con un dedo que se levanta o dos encima, el centroide/zoom puede salir NaN.
                            if (zoom.isFinite() && centroid.isSpecified) {
                                val newScale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
                                val focus = centroid - Offset(boxSize.width / 2f, boxSize.height / 2f)
                                val moved = zoomAround(focus, newScale, event.calculatePan())
                                offset = if (newScale == 1f) Offset.Zero else clamped(moved, newScale)
                                scale = newScale
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    ) {
        content()
        detail?.let { d ->
            Canvas(modifier = Modifier.fillMaxSize()) {
                // El recorte está en píxeles de la página ampliada a pageWidthPx; la capa lo escala al zoom actual.
                val fitWidth = minOf(size.width, size.height * aspectRatio)
                val fitHeight = fitWidth / aspectRatio
                val zoomAtRender = d.region.pageWidthPx / fitWidth
                withTransform({
                    translate(
                        left = (size.width - fitWidth) / 2f + d.region.x / zoomAtRender,
                        top = (size.height - fitHeight) / 2f + d.region.y / zoomAtRender,
                    )
                    scale(1f / zoomAtRender, 1f / zoomAtRender, pivot = Offset.Zero)
                }) { drawImage(d.image) }
            }
        }
    }
}

@Composable
internal fun PdfLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Sin animaciones del sistema, un ícono quieto en vez del indicador en loop.
        if (LocalReducedMotionEnabled.current) {
            Icon(
                imageVector = Icons.Outlined.PictureAsPdf,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun PdfMessage(@StringRes message: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = Icons.Outlined.PictureAsPdf,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
        )
    }
}
