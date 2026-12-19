package com.rutamercaderistas.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.rutamercaderistas.R
import com.rutamercaderistas.data.local.BrandCountResult
import com.rutamercaderistas.data.local.EanProductEntity
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.IosModal
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import com.rutamercaderistas.ui.theme.MotionSprings
import com.rutamercaderistas.ui.theme.rs
import com.rutamercaderistas.util.ShareImageGenerator
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

@Composable
internal fun EanResultsList(
    modifier: Modifier = Modifier,
    rows: List<EanResultRow>,
    query: String,
    onBarcodeClick: (EanProductEntity) -> Unit,
    selectionMode: Boolean = false,
    selectedEans: Set<String> = emptySet(),
    onProductSelect: (EanProductEntity, Boolean) -> Unit = { _, _ -> },
) {
    val dimens = LocalAppDimens.current
    val density = LocalDensity.current
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 0.dp,
            end = 0.dp,
            top = dimens.spacingSm,
            bottom = dimens.scrollBottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp * rs()),
    ) {
        itemsIndexed(
            items = rows,
            key = { _, row ->
                when (row) {
                    is EanResultRow.BrandHeader -> "brand_${row.brand}"
                    is EanResultRow.Product -> row.product.id
                }
            },
            contentType = { _, row ->
                when (row) {
                    is EanResultRow.BrandHeader -> "brand_header"
                    is EanResultRow.Product -> "product"
                }
            },
        ) { index, row ->
            // Solo las primeras 8 filas entran escalonadas; las demás nacen visibles.
            var visible by remember { mutableStateOf(index >= 8) }
            // Springs (parten del valor en pantalla, interrumpibles); el stagger
            // vive en el disparo, no en la curva. Reducido: solo cross-fade.
            val reducedMotion = LocalReducedMotionEnabled.current
            val animAlpha by animateFloatAsState(
                targetValue = if (visible) 1f else 0f,
                animationSpec = if (reducedMotion) tween(150) else MotionSprings.default(),
                label = "eanRowAlpha",
            )
            val animOffsetY by animateDpAsState(
                targetValue = if (visible) 0.dp else 12.dp,
                animationSpec = if (reducedMotion) tween(150) else MotionSprings.default(),
                label = "eanRowOffset",
            )
            if (!visible) {
                LaunchedEffect(Unit) {
                    if (!reducedMotion) delay(index * 40L)
                    visible = true
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = animAlpha
                        translationY = animOffsetY.value * density.density
                    },
            ) {
                when (row) {
                    is EanResultRow.BrandHeader -> EanBrandHeader(
                        title = if (row.brand.isBlank()) stringResource(R.string.ean_sin_marca)
                        else row.brand,
                    )
                    is EanResultRow.Product -> EanProductCard(
                        product = row.product,
                        query = query,
                        onBarcodeClick = onBarcodeClick,
                        selectionMode = selectionMode,
                        selected = selectedEans.contains(row.product.eanPrincipal),
                        onSelectChange = { checked -> onProductSelect(row.product, checked) },
                    )
                }
            }
        }
    }
}

/**
 * Pie con versión del catálogo y atajos de marca. Tocar una marca aplica el
 * filtro exacto (no escribe su nombre en el buscador).
 */
@Composable
internal fun EanCatalogFooter(
    catalogMeta: Pair<Int, Int>?,
    catalogBrands: List<BrandCountResult>,
    onBrandClick: (String) -> Unit,
) {
    val dimens = LocalAppDimens.current
    val meta = catalogMeta ?: return
    val (version, count) = meta
    val shortcuts = remember(catalogBrands) {
        catalogBrands
            .filter { it.marca.isNotBlank() }
            .sortedByDescending { it.count }
            .take(8)
    }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = dimens.spacingXs),
        contentPadding = PaddingValues(horizontal = dimens.spacingMd),
        horizontalArrangement = Arrangement.spacedBy(
            dimens.spacingSm,
            Alignment.CenterHorizontally,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "ean_meta") {
            Text(
                text = stringResource(R.string.ean_catalog_meta, version, count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (shortcuts.size > 1) {
            items(shortcuts, key = { "ean_shortcut_${it.marca}" }) { facet ->
                AssistChip(
                    onClick = { onBrandClick(facet.marca) },
                    label = { Text("${facet.marca} · ${facet.count}") },
                )
            }
        }
    }
}

@Composable
internal fun EanBarcodeZoom(
    product: EanProductEntity,
    onDismiss: () -> Unit,
) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    // Entrada tipo container-transform (el Dialog es otra ventana: sharedElement
    // real no es posible, se emula con spring + fade).
    var zoomVisible by remember(product.eanPrincipal) { mutableStateOf(false) }
    val zoomScale by animateFloatAsState(
        targetValue = if (zoomVisible) 1f else 0.88f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 350f),
        label = "eanZoomScale",
    )
    val zoomAlpha by animateFloatAsState(
        targetValue = if (zoomVisible) 1f else 0f,
        animationSpec = tween(200),
        label = "eanZoomAlpha",
    )
    LaunchedEffect(product.eanPrincipal) { zoomVisible = true }
    IosModal(
        visible = true,
        onDismiss = onDismiss,
        title = product.descripcionProducto.ifBlank { product.eanPrincipal },
        subtitle = product.eanPrincipal,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    alpha = zoomAlpha
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EanBarcodeView(
                ean = product.eanPrincipal,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp),
            )
            Spacer(modifier = Modifier.height(dimens.spacingSm))
            Text(
                text = stringResource(R.string.ean_barcode_zoom_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(dimens.spacingMd))
            AppButton(
                text = stringResource(R.string.ean_copy_cd),
                onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(
                        android.content.ClipData.newPlainText("EAN", product.eanPrincipal),
                    )
                    Toast.makeText(context, R.string.ean_copied, Toast.LENGTH_SHORT).show()
                },
            )
            Spacer(modifier = Modifier.height(dimens.spacingSm))
            AppButton(
                text = stringResource(R.string.ean_share_image),
                onClick = {
                    try {
                        val file = ShareImageGenerator.generateForEanProduct(
                            context = context,
                            productName = product.descripcionProducto,
                            ean = product.eanPrincipal,
                        )
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(
                                shareIntent,
                                context.getString(R.string.ean_share_image),
                            ),
                        )
                    } catch (_: Exception) {
                        Toast.makeText(context, R.string.ean_share_error, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

@Composable
internal fun EanFlejesDialog(onDismiss: () -> Unit) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    // Brillo al máximo mientras se muestra el código: los lectores láser leen la
    // pantalla mucho mejor con brillo alto. Se restaura al cerrar.
    LaunchedEffect(Unit) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val previous = window.attributes.screenBrightness
        window.attributes = window.attributes.apply { screenBrightness = 1f }
        try {
            awaitCancellation()
        } finally {
            window.attributes = window.attributes.apply { screenBrightness = previous }
        }
    }
    val glow: Float = if (LocalReducedMotionEnabled.current) {
        0.65f
    } else {
        rememberInfiniteTransition(label = "flejesBarcodeGlow").animateFloat(
            initialValue = 0.35f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
            label = "flejesBarcodeGlow",
        ).value
    }
    IosModal(
        visible = true,
        onDismiss = onDismiss,
        title = stringResource(R.string.flejes_barcode_title),
        subtitle = null,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(18.dp * glow, RoundedCornerShape(16.dp), clip = false)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(12.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.img_flejes_barcode),
                    contentDescription = stringResource(R.string.flejes_barcode_cd),
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                )
            }
            Spacer(modifier = Modifier.height(dimens.spacingSm))
            Text(
                text = stringResource(R.string.flejes_barcode_title),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
