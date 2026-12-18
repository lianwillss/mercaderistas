package com.rutamercaderistas.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.rutamercaderistas.R
import com.rutamercaderistas.data.local.BrandCountResult
import com.rutamercaderistas.data.local.EanProductEntity
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppButtonVariant
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource
import com.rutamercaderistas.util.ShareImageGenerator
import com.rutamercaderistas.util.buildEanListShareText
import com.rutamercaderistas.viewmodel.EanSearchUiState
import com.rutamercaderistas.viewmodel.EanSearchViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Contenido de la pantalla en estado Ready. La lista, los chips, el conteo y
 * el "compartir" salen del mismo resultado paginado que ordena SQL: no se
 * reagrupa ni se filtra en memoria (eso rompía el ranking y la paginación).
 */
@Composable
internal fun EanSearchContent(
    state: EanSearchUiState.Ready,
    viewModel: EanSearchViewModel,
    catalogMeta: Pair<Int, Int>?,
    catalogBrands: List<BrandCountResult>,
    onScan: () -> Unit,
    onShowFlejes: () -> Unit,
    onBarcodeClick: (EanProductEntity) -> Unit,
) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    val lazyItems = state.pagingFlow.collectAsLazyPagingItems()
    val itemCount = lazyItems.itemCount
    val total = state.totalCount
    val refreshing = lazyItems.loadState.refresh is LoadState.Loading
    val browsing = state.query.isBlank()
    val hasFilters = state.brandFilter != null || state.cajaFilter != null

    // Selección en lotes: se mantiene mientras el usuario navega el catálogo.
    // Se usan var delegados a mutableStateOf para que reasignar el conjunto
    // (no mutar el set interno) disponga recomposición.
    var selectionMode by remember { mutableStateOf(false) }
    var selectedEans by remember { mutableStateOf(emptySet<String>()) }
    var compartiendo by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val selectPress = rememberPressInteractionSource()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = dimens.spacingMd, vertical = dimens.spacingSm),
    ) {
        EanSearchBar(
            query = state.query,
            onQueryChange = viewModel::onQueryChange,
            onClear = viewModel::clearQuery,
            onScan = onScan,
            onShowFlejes = onShowFlejes,
        )

        when {
            browsing && !hasFilters && total == 0 && itemCount == 0 ->
                Box(modifier = Modifier.weight(1f)) {
                    EanCatalogEmptyContent(onReload = viewModel::forceReload)
                }
            browsing && !hasFilters && itemCount == 0 && total == null && !refreshing ->
                Box(modifier = Modifier.weight(1f)) {
                    EanCatalogEmptyContent(onReload = viewModel::forceReload)
                }
            // Sin texto pero con filtro activo: el catálogo no está vacío, el
            // filtro no tiene coincidencias (p. ej. tras un reimport).
            browsing && hasFilters && total == 0 -> Box(modifier = Modifier.weight(1f)) {
                EanFiltersEmptyContent(onClear = viewModel::clearFilters)
            }
            !browsing && total == 0 -> Box(modifier = Modifier.weight(1f)) {
                EanEmptyState(query = state.query, onClear = viewModel::clearQuery)
            }
            else -> {
                if (state.brandFacets.size > 1 || state.cajaFacets.isNotEmpty()) {
                    EanFilterChips(
                        brandFacets = state.brandFacets,
                        cajaFacets = state.cajaFacets,
                        brandFilter = state.brandFilter,
                        cajaFilter = state.cajaFilter,
                        onBrandFilter = viewModel::onBrandFilter,
                        onCajaFilter = viewModel::onCajaFilter,
                    )
                }

                val snapshot = lazyItems.itemSnapshotList
                // Las filas se derivan del snapshot (orden SQL intacto). La clave
                // del remember es el snapshot completo: con solo lazyItems no se
                // recalculaba al llegar páginas nuevas y la lista se quedaba corta.
                val rows = remember(snapshot, browsing) {
                    buildEanRows(snapshot.items, showBrandHeaders = browsing)
                }
                val shareCd = stringResource(R.string.ean_share_list_cd)
                val selectCd = stringResource(R.string.ean_seleccionar_cd)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selectionMode) {
                        Text(
                            text = stringResource(R.string.ean_seleccionados, selectedEans.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = dimens.spacingXs)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        Spacer(modifier = Modifier.width(dimens.spacingSm))
                        val visibleEans = rows.filterIsInstance<EanResultRow.Product>()
                            .map { it.product.eanPrincipal }
                            .toSet()
                        AppButton(
                            text = stringResource(R.string.ean_seleccionar_todo),
                            onClick = { selectedEans = visibleEans },
                            variant = AppButtonVariant.Text,
                        )
                        Spacer(modifier = Modifier.width(dimens.spacingXs))
                        AppButton(
                            text = stringResource(R.string.ean_deseleccionar_todo),
                            onClick = { selectedEans = emptySet() },
                            variant = AppButtonVariant.Text,
                        )
                        Spacer(modifier = Modifier.width(dimens.spacingSm))
                        IconButton(
                            onClick = { selectionMode = false; selectedEans = emptySet() },
                            modifier = Modifier.size(dimens.touchMin),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cerrar_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.ean_results_count, total ?: itemCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = dimens.spacingXs)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        Spacer(modifier = Modifier.width(dimens.spacingSm))
                        Box(
                            modifier = Modifier
                                .size(dimens.touchMin)
                                .pressScale(selectPress)
                                .clickable(
                                    interactionSource = selectPress,
                                    indication = LocalIndication.current,
                                    onClick = { selectionMode = true },
                                    role = Role.Button,
                                    onClickLabel = selectCd,
                                )
                                .semantics { contentDescription = selectCd },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckBox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(dimens.spacingSm))
                        IconButton(
                            onClick = {
                                val products = rows.filterIsInstance<EanResultRow.Product>()
                                    .map { it.product }
                                val q = state.query.trim()
                                val title = if (q.isBlank()) {
                                    context.getString(R.string.ean_share_catalog_title, products.size)
                                } else {
                                    context.getString(R.string.ean_share_list_title, q, products.size)
                                }
                                val text = buildEanListShareText(
                                    title = title,
                                    products = products,
                                ) { n ->
                                    context.getString(R.string.ean_share_more, n)
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(
                                    Intent.createChooser(intent, context.getString(R.string.compartir)),
                                )
                            },
                            modifier = Modifier.size(dimens.touchMin),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = shareCd,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                EanResultsList(
                    modifier = Modifier.weight(1f),
                    rows = rows,
                    query = state.query,
                    onBarcodeClick = onBarcodeClick,
                    selectionMode = selectionMode,
                    selectedEans = selectedEans,
                    onProductSelect = { product, checked ->
                        if (product.eanPrincipal.isNotBlank()) {
                            if (checked) selectedEans = selectedEans + product.eanPrincipal
                            else selectedEans = selectedEans - product.eanPrincipal
                        }
                    },
                )

                if (selectionMode && selectedEans.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimens.spacingMd, vertical = dimens.spacingXs),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppButton(
                                text = stringResource(
                                    R.string.ean_compartir_seleccionados,
                                    selectedEans.size,
                                ),
                                onClick = {
                                    scope.launch {
                                        compartiendo = true
                                        try {
                                            val productosVisibles = rows
                                                .filterIsInstance<EanResultRow.Product>()
                                                .map { it.product }
                                            val productos = selectedEans.mapNotNull { ean ->
                                                productosVisibles.firstOrNull { it.eanPrincipal == ean }
                                            }
                                            val faltantes = selectedEans.count { ean ->
                                                productosVisibles.none { it.eanPrincipal == ean }
                                            }
                                            val archivos = runCatching {
                                                withContext(Dispatchers.IO) {
                                                    ShareImageGenerator.generateForEanProducts(
                                                        context = context,
                                                        products = productos,
                                                    )
                                                }
                                            }.getOrNull()
                                            if (archivos.isNullOrEmpty()) {
                                                Toast.makeText(
                                                    context,
                                                    R.string.ean_share_error,
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                                return@launch
                                            }
                                            if (faltantes > 0) {
                                                Toast.makeText(
                                                    context,
                                                    context.resources.getQuantityString(
                                                        R.plurals.ean_share_faltantes,
                                                        faltantes,
                                                        faltantes,
                                                    ),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                            val uris = archivos.map { archivo ->
                                                FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    archivo,
                                                )
                                            }
                                            val intent = if (uris.size == 1) {
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "image/png"
                                                    putExtra(Intent.EXTRA_STREAM, uris.first())
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                            } else {
                                                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                                    type = "image/png"
                                                    putParcelableArrayListExtra(
                                                        Intent.EXTRA_STREAM,
                                                        ArrayList(uris),
                                                    )
                                                    clipData = ClipData.newUri(
                                                        context.contentResolver,
                                                        "ean",
                                                        uris.first(),
                                                    ).apply {
                                                        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                                                    }
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                            }
                                            context.startActivity(
                                                Intent.createChooser(
                                                    intent,
                                                    context.getString(R.string.compartir),
                                                ),
                                            )
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            Toast.makeText(
                                                context,
                                                R.string.ean_share_error,
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        } finally {
                                            compartiendo = false
                                        }
                                    }
                                },
                                enabled = !compartiendo,
                            )
                            AppButton(
                                text = stringResource(
                                    R.string.ean_copiar_seleccionados,
                                    selectedEans.size,
                                ),
                                onClick = {
                                    val eans = selectedEans.sorted().joinToString("\n")
                                    val cm = context.getSystemService(
                                        ClipboardManager::class.java,
                                    )
                                    cm?.setPrimaryClip(
                                        android.content.ClipData.newPlainText(
                                            "EANs seleccionados",
                                            eans,
                                        ),
                                    )
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.ean_copied),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            )
                        }
                        if (compartiendo) {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.height(dimens.spacingXs))
                                Text(
                                    text = stringResource(R.string.ean_share_loading),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        EanCatalogFooter(
            catalogMeta = catalogMeta,
            catalogBrands = catalogBrands,
            onBrandClick = viewModel::onBrandFilter,
        )
    }
}
