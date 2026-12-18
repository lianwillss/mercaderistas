package com.rutamercaderistas.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.R
import com.rutamercaderistas.data.local.BrandCountResult
import com.rutamercaderistas.data.local.CajaCountResult
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppFilterChip
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource

@Composable
internal fun EanCatalogEmptyContent(onReload: () -> Unit) {
    val dimens = LocalAppDimens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(dimens.spacingXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.ean_empty_catalog),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(dimens.spacingMd))
        AppButton(
            text = stringResource(R.string.ean_reload_catalog),
            onClick = onReload,
        )
    }
}

@Composable
internal fun EanFiltersEmptyContent(onClear: () -> Unit) {
    val dimens = LocalAppDimens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(dimens.spacingXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.sin_resultados),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(dimens.spacingMd))
        AppButton(
            text = stringResource(R.string.ean_clear_filters),
            onClick = onClear,
        )
    }
}

@Composable
internal fun EanSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onScan: () -> Unit,
    onShowFlejes: () -> Unit,
) {
    val dimens = LocalAppDimens.current
    var searchFocused by remember { mutableStateOf(false) }
    val searchPill = RoundedCornerShape(28.dp)
    val searchBorder by animateColorAsState(
        targetValue = if (searchFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "eanSearchBorder",
    )
    val searchElevation by animateDpAsState(
        targetValue = if (searchFocused) 8.dp else 2.dp,
        label = "eanSearchElevation",
    )
    val scanCd = stringResource(R.string.escanear_codigo_barras)
    val flejesCd = stringResource(R.string.flejes_button_cd)
    val tfColors = TextFieldDefaults.colors(
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedIndicatorColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        cursorColor = MaterialTheme.colorScheme.primary,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                label = {
                    Text(
                        text = stringResource(R.string.ean_search_label),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.ean_search_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.buscar_cd),
                        tint = if (searchFocused) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = onClear) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.limpiar_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                singleLine = true,
                colors = tfColors,
                shape = searchPill,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = dimens.touchMin)
                    .onFocusChanged { searchFocused = it.isFocused }
                    .shadow(searchElevation, searchPill)
                    .border(1.5.dp, searchBorder, searchPill),
            )
        }
        Spacer(modifier = Modifier.width(dimens.spacingSm))
        // Botón Flejes: código estático para imprimir/etiquetar. Brillo pulsante
        // estático si hay movimiento reducido.
        val flejesGlow: Float = if (LocalReducedMotionEnabled.current) {
            0.7f
        } else {
            val flejesInfinite = rememberInfiniteTransition(label = "flejesGlow")
            flejesInfinite.animateFloat(
                initialValue = 0.45f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
                label = "flejesGlow",
            ).value
        }
        val flejesPress = rememberPressInteractionSource()
        Box(
            modifier = Modifier
                .size(48.dp)
                .shadow(10.dp * flejesGlow, CircleShape, clip = false)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f + 0.25f * flejesGlow),
                    CircleShape,
                )
                .pressScale(flejesPress)
                .clickable(
                    interactionSource = flejesPress,
                    indication = LocalIndication.current,
                    onClick = onShowFlejes,
                    role = Role.Button,
                    onClickLabel = flejesCd,
                )
                .semantics { contentDescription = flejesCd },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Print,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = 1f + 0.06f * flejesGlow
                        scaleY = 1f + 0.06f * flejesGlow
                    },
            )
        }
        Spacer(modifier = Modifier.width(dimens.spacingSm))
        val scanPress = rememberPressInteractionSource()
        Box(
            modifier = Modifier
                .size(52.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary,
                        ),
                    ),
                )
                .pressScale(scanPress)
                .clickable(
                    interactionSource = scanPress,
                    indication = LocalIndication.current,
                    onClick = onScan,
                    role = Role.Button,
                    onClickLabel = scanCd,
                )
                .semantics { contentDescription = scanCd },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_barcode),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * Chips de filtro alimentados por las facetas SQL: los conteos y las opciones
 * corresponden al resultado real, y al tocar se re-consulta en SQL (no se
 * filtra la página ya cargada).
 */
@Composable
internal fun EanFilterChips(
    brandFacets: List<BrandCountResult>,
    cajaFacets: List<CajaCountResult>,
    brandFilter: String?,
    cajaFilter: String?,
    onBrandFilter: (String?) -> Unit,
    onCajaFilter: (String?) -> Unit,
) {
    val dimens = LocalAppDimens.current
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = dimens.spacingXs),
        horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm),
    ) {
        if (brandFacets.size > 1) {
            item(key = "ean_brand_all") {
                Box(modifier = Modifier.heightIn(min = dimens.touchMin)) {
                    AppFilterChip(
                        selected = brandFilter == null,
                        onClick = { onBrandFilter(null) },
                        label = { Text(stringResource(R.string.todas)) },
                    )
                }
            }
            items(brandFacets, key = { "ean_brand_${it.marca}" }) { facet ->
                Box(modifier = Modifier.heightIn(min = dimens.touchMin)) {
                    AppFilterChip(
                        selected = brandFilter == facet.marca,
                        onClick = { onBrandFilter(facet.marca) },
                        label = {
                            Text(
                                if (facet.marca.isBlank()) stringResource(R.string.ean_sin_marca)
                                else "${facet.marca} · ${facet.count}",
                            )
                        },
                    )
                }
            }
        }
        if (cajaFacets.isNotEmpty()) {
            item(key = "ean_caja_all") {
                Box(modifier = Modifier.heightIn(min = dimens.touchMin)) {
                    AppFilterChip(
                        selected = cajaFilter == null,
                        onClick = { onCajaFilter(null) },
                        label = { Text(stringResource(R.string.todas_cajas)) },
                    )
                }
            }
            items(cajaFacets, key = { "ean_caja_${it.conversion}" }) { facet ->
                Box(modifier = Modifier.heightIn(min = dimens.touchMin)) {
                    AppFilterChip(
                        selected = cajaFilter == facet.conversion,
                        onClick = { onCajaFilter(facet.conversion) },
                        label = { Text("CAJA ×${facet.conversion} · ${facet.count}") },
                    )
                }
            }
        }
    }
}
