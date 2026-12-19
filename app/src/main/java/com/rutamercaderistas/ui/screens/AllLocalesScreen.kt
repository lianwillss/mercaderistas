package com.rutamercaderistas.ui.screens

import android.widget.Toast
import androidx.hilt.navigation.compose.hiltViewModel
import com.rutamercaderistas.viewmodel.UiPrefsViewModel
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import com.rutamercaderistas.ui.theme.MotionSprings
import androidx.compose.foundation.background
import com.rutamercaderistas.ui.components.DropletToast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import com.rutamercaderistas.domain.model.DiaSemana
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.rutamercaderistas.R
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.ui.components.GlobalSearchAction
import com.rutamercaderistas.util.brandSections
import com.rutamercaderistas.ui.components.ScreenHeader
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.rutamercaderistas.ui.theme.AppWindowWidth
import com.rutamercaderistas.ui.theme.appWindowWidth
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.rs
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rutamercaderistas.util.fuzzyMatches
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllLocalesScreen(
    locales: List<LocalDelDia>,
    onClose: () -> Unit,
    onAddressClick: (String) -> Unit,
    initialSearch: String = "",
    onGlobalSearch: () -> Unit = {},
    routeName: String? = null,
) {
    var searchQuery by rememberSaveable { mutableStateOf(initialSearch) }
    val dimens = LocalAppDimens.current
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())
    val context = LocalContext.current
    val uiPrefs: UiPrefsViewModel = hiltViewModel()
    val searchHistory by uiPrefs.searchHistory.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank() && searchQuery.length >= 2) {
            kotlinx.coroutines.delay(800)
            if (searchQuery.isNotBlank()) {
                uiPrefs.addSearch(searchQuery)
            }
        }
    }

    LaunchedEffect(initialSearch) {
        if (initialSearch.isNotBlank()) searchQuery = initialSearch
    }

    val filteredLocales by remember(locales, searchQuery) {
        derivedStateOf {
            if (searchQuery.isBlank()) locales
            else {
                locales.filter { local ->
                    fuzzyMatches(
                        searchQuery,
                        buildString {
                            append(local.local).append(' ')
                            append(local.codigo).append(' ')
                            append(local.direccion).append(' ')
                            append(local.comuna)
                            if (local.clientes.isNotEmpty()) {
                                append(' ')
                                append(local.clientes.joinToString(" ") { it.nombre })
                            }
                        },
                    )
                }
            }
        }
    }

    // Toast-gota de copiado: hermano en Box (nunca hijo de un Column con peso).
    var copyToast by remember { mutableStateOf<String?>(null) }
    // Detalle en teléfono: la tarjeta abre una hoja con todas las marcas.
    var detailLocal by remember { mutableStateOf<LocalDelDia?>(null) }
    val copiedMessage = stringResource(R.string.direccion_copiada)
    // maxWidth del contenedor en lugar de screenWidthDp: en ventana dividida o
    // plegables el ancho disponible es el que decide una o dos columnas.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = appWindowWidth(maxWidth) == AppWindowWidth.Expanded
        if (isWide) {
            AllLocalesTwoPane(
                locales = filteredLocales,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                onClose = onClose,
                onAddressClick = onAddressClick,
                onCopyAddress = { copyToast = copiedMessage },
                onBrandSearch = { searchQuery = it },
                onGlobalSearch = onGlobalSearch,
                searchHistory = searchHistory,
                onHistoryClick = { searchQuery = it },
                routeName = routeName,
            )
        } else {
            AllLocalesSinglePane(
                locales = filteredLocales,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                onClose = onClose,
                onAddressClick = onAddressClick,
                onCopyAddress = { copyToast = copiedMessage },
                onBrandSearch = { searchQuery = it },
                onGlobalSearch = onGlobalSearch,
                scrollBehavior = scrollBehavior,
                searchHistory = searchHistory,
                onHistoryClick = { searchQuery = it },
                routeName = routeName,
                onLocaleClick = { detailLocal = it },
            )
        }
        DropletToast(
            message = copyToast,
            onTimeout = { copyToast = null },
        )
    }

    detailLocal?.let { local ->
        LocaleDetailSheet(
            local = local,
            searchQuery = searchQuery,
            onDismiss = { detailLocal = null },
            onAddressClick = onAddressClick,
            // La hoja es otra ventana: el DropletToast de la pantalla queda
            // detrás del scrim, así que la confirmación va como Toast del sistema.
            onCopyAddress = {
                Toast.makeText(context, R.string.direccion_copiada, Toast.LENGTH_SHORT).show()
            },
            onBrandSearch = { brand ->
                // Tocar una marca en el detalle filtra la lista y cierra la hoja.
                searchQuery = brand
                detailLocal = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllLocalesSinglePane(
    locales: List<LocalDelDia>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onClose: () -> Unit,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit = {},
    onBrandSearch: (String) -> Unit = {},
    onGlobalSearch: () -> Unit,
    scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior,
    searchHistory: List<String> = emptyList(),
    onHistoryClick: (String) -> Unit = {},
    routeName: String? = null,
    onLocaleClick: (LocalDelDia) -> Unit = {},
) {
    val dimens = LocalAppDimens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) {
        ScreenHeader(
            onBack = onClose,
            title = stringResource(R.string.todos_locales),
            scrollBehavior = scrollBehavior,
            trailingContent = { GlobalSearchAction(onGlobalSearch) },
        )
        SearchBarContent(
            searchQuery = searchQuery,
            onSearchChange = onSearchChange,
            dimens = dimens,
            searchHistory = searchHistory,
            onHistoryClick = onHistoryClick,
        )
        CountAndGrid(
            locales = locales,
            searchQuery = searchQuery,
            onAddressClick = onAddressClick,
            onCopyAddress = onCopyAddress,
            onBrandSearch = onBrandSearch,
            dimens = dimens,
            modifier = Modifier.weight(1f),
            routeName = routeName,
            onLocaleClick = onLocaleClick,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllLocalesTwoPane(
    locales: List<LocalDelDia>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onClose: () -> Unit,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit = {},
    onBrandSearch: (String) -> Unit = {},
    onGlobalSearch: () -> Unit,
    searchHistory: List<String> = emptyList(),
    onHistoryClick: (String) -> Unit = {},
    routeName: String? = null,
) {
    val dimens = LocalAppDimens.current
    var selected by remember { mutableStateOf<LocalDelDia?>(null) }
    // Si el filtro deja fuera el local seleccionado, el panel derecho vuelve al
    // placeholder en vez de mostrar un detalle que ya no está en la lista.
    LaunchedEffect(locales) {
        val current = selected ?: return@LaunchedEffect
        if (locales.none { it.codigo == current.codigo && it.local == current.local }) {
            selected = null
        }
    }
    Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Column(modifier = Modifier.fillMaxHeight().fillMaxWidth(0.5f)) {
            ScreenHeader(
                onBack = onClose,
                title = stringResource(R.string.todos_locales),
                trailingContent = { GlobalSearchAction(onGlobalSearch) },
            )
            SearchBarContent(
                searchQuery = searchQuery,
                onSearchChange = onSearchChange,
                dimens = dimens,
                searchHistory = searchHistory,
                onHistoryClick = onHistoryClick,
            )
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
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = dimens.spacingMd,
                        end = dimens.spacingMd,
                        top = dimens.spacingXs,
                        bottom = dimens.scrollBottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp * rs()),
                    modifier = Modifier.weight(1f),
                ) {
                    if (sections.isNotEmpty()) {
                        var inicio = 0
                        sections.forEach { section ->
                            val base = inicio
                            inicio += section.locales.size
                            item(
                                key = "brand_${section.brand}",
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
                                section.locales,
                                key = { _, local -> "brand_${section.brand}|${local.codigo}|${local.local}" },
                                contentType = { _, _ -> "locale" },
                            ) { index, local ->
                                AnimatedLocaleCard(
                                    index = base + index,
                                    local = local,
                                    selected = selected == local,
                                    onClick = { selected = local },
                                    onAddressClick = onAddressClick,
                                    onCopyAddress = onCopyAddress,
                                    searchQuery = searchQuery,
                                    onBrandSearch = onBrandSearch,
                                    focusBrand = section.brand,
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            locales,
                            key = { _, local -> local.codigo + "|" + local.local },
                            contentType = { _, _ -> "locale" },
                        ) { index, local ->
                            AnimatedLocaleCard(
                                index = index,
                                local = local,
                                selected = selected == local,
                                onClick = { selected = local },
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
        HorizontalDivider(
            modifier = Modifier.fillMaxHeight().width(DividerDefaults.Thickness),
            color = DividerDefaults.color,
        )
        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(0.5f)) {
            key(selected?.codigo) {
                var detailVisible by remember { mutableStateOf(false) }
                val detailAlpha by animateFloatAsState(
                    targetValue = if (detailVisible) 1f else 0f,
                    animationSpec = MotionSprings.bouncy(),
                    label = "detailAlpha",
                )
                val detailOffsetX by animateDpAsState(
                    targetValue = if (detailVisible) 0.dp else 24.dp,
                    animationSpec = MotionSprings.bouncy(),
                    label = "detailOffset",
                )
                LaunchedEffect(Unit) { detailVisible = true }
                val density = LocalDensity.current
                selected?.let { local ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = detailAlpha
                                translationX = detailOffsetX.value * density.density
                            },
                    ) {
                        LocaleDetailPane(
                            local = local,
                            onAddressClick = onAddressClick,
                            onCopyAddress = onCopyAddress,
                            searchQuery = searchQuery,
                            onBrandSearch = onBrandSearch,
                        )
                    }
                }
            }
            if (selected == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.locale_detail_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}
