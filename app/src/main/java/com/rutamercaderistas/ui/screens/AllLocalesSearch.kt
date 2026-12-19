package com.rutamercaderistas.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.hilt.navigation.compose.hiltViewModel
import com.rutamercaderistas.viewmodel.UiPrefsViewModel
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.rutamercaderistas.ui.theme.MotionSprings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.delay
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import com.rutamercaderistas.domain.model.DiaSemana
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.rutamercaderistas.R
import com.rutamercaderistas.domain.model.LocalDelDia
import androidx.compose.foundation.lazy.grid.GridItemSpan
import com.rutamercaderistas.util.brandSections
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.rutamercaderistas.ui.theme.AppDimens
import com.rutamercaderistas.ui.theme.ComponentShapes
import com.rutamercaderistas.ui.theme.rs
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

@Composable
internal fun SearchBarContent(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    dimens: AppDimens,
    searchHistory: List<String> = emptyList(),
    onHistoryClick: (String) -> Unit = {},
) {
    val uiPrefs: UiPrefsViewModel = hiltViewModel()
    var historyExpanded by remember { mutableStateOf(false) }
    val matchingHistory = remember(searchHistory, searchQuery) {
        if (searchQuery.isBlank()) searchHistory
        else searchHistory.filter { it.contains(searchQuery, ignoreCase = true) }
    }
    val buscarLocalesCd = stringResource(R.string.buscar_locales_cd)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.spacingMd, vertical = dimens.spacingXs),
    ) {
    TextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        label = { Text(stringResource(R.string.buscar_local_placeholder)) },
        placeholder = { Text(stringResource(R.string.buscar_local_placeholder)) },
        supportingText = {
            if (searchQuery.isNotEmpty() && searchQuery.length < 2) {
                Text(
                    text = stringResource(R.string.buscar_min_chars),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        isError = searchQuery.length == 1,
        leadingIcon = {
            Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.buscar_cd), modifier = Modifier.size(18.dp))
        },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                val limpiarBusquedaCd = stringResource(R.string.limpiar_busqueda_cd)
                IconButton(
                    onClick = { onSearchChange("") },
                    modifier = Modifier.semantics { contentDescription = limpiarBusquedaCd }
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        },
        singleLine = true,
        shape = ComponentShapes.textField,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = buscarLocalesCd
            }
            .onFocusChanged { historyExpanded = it.isFocused },
    )
    DropdownMenu(
        expanded = historyExpanded && matchingHistory.isNotEmpty(),
        onDismissRequest = { historyExpanded = false },
        modifier = Modifier.fillMaxWidth(),
    ) {
        matchingHistory.take(5).forEach { query ->
            DropdownMenuItem(
                text = { Text(query, maxLines = 1) },
                leadingIcon = {
                    Icon(Icons.Outlined.History, contentDescription = null)
                },
                onClick = {
                    onHistoryClick(query)
                    historyExpanded = false
                },
            )
        }
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(R.string.limpiar_historial),
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            onClick = {
                uiPrefs.clearSearchHistory()
                historyExpanded = false
            },
        )
    }
    }
}

@Composable
internal fun CountAndGrid(
    locales: List<LocalDelDia>,
    searchQuery: String,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit = {},
    onBrandSearch: (String) -> Unit = {},
    dimens: AppDimens,
    modifier: Modifier = Modifier,
    routeName: String? = null,
    onLocaleClick: (LocalDelDia) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.locales_count, locales.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = dimens.spacingLg, vertical = dimens.spacingXs)
        )
        if (!routeName.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.locale_ruta_actual, routeName),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = dimens.spacingLg)
            )
        }
        var selectedDay by remember { mutableStateOf<DiaSemana?>(null) }
        LaunchedEffect(searchQuery) { selectedDay = null }
        val sections = remember(searchQuery, locales, selectedDay) {
            brandSections(searchQuery, locales, selectedDay)
        }
        if (sections.isNotEmpty()) {
            DayFilterChips(selectedDay = selectedDay, onDaySelected = { selectedDay = it })
        }
        if (locales.isEmpty() && searchQuery.isNotBlank()) {
            EmptyLocales(query = searchQuery, modifier = Modifier.weight(1f))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 340.dp),
                contentPadding = PaddingValues(
                    start = dimens.spacingMd,
                    end = dimens.spacingMd,
                    top = dimens.spacingXs,
                    bottom = dimens.scrollBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp * rs()),
                horizontalArrangement = Arrangement.spacedBy(10.dp * rs()),
                modifier = Modifier.weight(1f),
            ) {
            if (sections.isNotEmpty()) {
                sections.forEach { section ->
                    item(
                        key = "brand_${section.brand}",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "brand_header",
                    ) {
                        BrandSectionHeader(
                            brand = section.brand,
                            count = section.locales.size,
                            days = section.locales
                                .flatMap { it.marcasDias[section.brand].orEmpty() }
                                .toSet(),
                        )
                    }
                    itemsIndexed(
                        items = section.locales,
                        key = { _, local -> "brand_${section.brand}|${local.codigo}|${local.local}" },
                        contentType = { _, _ -> "locale" },
                    ) { _, local ->
                        val verDetalleCd = stringResource(
                            R.string.busqueda_ver_detalle,
                            local.local.ifBlank { stringResource(R.string.sin_numero) },
                        )
                        Card(
                            modifier = Modifier
                                .animateItem()
                                .fillMaxWidth()
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = verDetalleCd,
                                    onClick = { onLocaleClick(local) },
                                ),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            LocaleCardContent(
                                local = local,
                                onAddressClick = onAddressClick,
                                onCopyAddress = onCopyAddress,
                                searchQuery = searchQuery,
                                onBrandSearch = onBrandSearch,
                                focusBrand = section.brand,
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = locales,
                    key = { _, local -> local.codigo + "|" + local.local },
                    contentType = { _, _ -> "locale" },
                ) { index, local ->
                    // Solo las primeras 8 tarjetas entran escalonadas; las demás nacen visibles.
                    var visible by remember { mutableStateOf(index >= 8) }
                    val reducedMotion = LocalReducedMotionEnabled.current
                    val animAlpha by animateFloatAsState(
                        targetValue = if (visible) 1f else 0f,
                        animationSpec = if (reducedMotion) tween(150) else MotionSprings.default(),
                        label = "gridLocaleAlpha",
                    )
                    val animOffsetY by animateDpAsState(
                        targetValue = if (visible) 0.dp else 12.dp,
                        animationSpec = if (reducedMotion) tween(150) else MotionSprings.default(),
                        label = "gridLocaleOffset",
                    )
                    if (!visible) {
                        LaunchedEffect(Unit) {
                            if (!reducedMotion) delay(index * 40L)
                            visible = true
                        }
                    }
                    val density = LocalDensity.current
                    val verDetalleCd = stringResource(
                        R.string.busqueda_ver_detalle,
                        local.local.ifBlank { stringResource(R.string.sin_numero) },
                    )

                    Card(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clickable(
                                role = Role.Button,
                                onClickLabel = verDetalleCd,
                                onClick = { onLocaleClick(local) },
                            )
                            .graphicsLayer {
                                alpha = animAlpha
                                translationY = animOffsetY.value * density.density
                            },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        LocaleCardContent(
                            local = local,
                            onAddressClick = onAddressClick,
                            onCopyAddress = onCopyAddress,
                            searchQuery = searchQuery,
                            onBrandSearch = onBrandSearch,
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
internal fun EmptyLocales(query: String, modifier: Modifier = Modifier) {
    Box(
        modifier = Modifier
            .then(modifier)
            .fillMaxWidth()
            .fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Store,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.sin_resultados_para, query),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.ean_no_results_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
