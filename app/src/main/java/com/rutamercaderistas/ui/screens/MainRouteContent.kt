package com.rutamercaderistas.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.LocalDate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.rutamercaderistas.R
import com.rutamercaderistas.domain.model.DiaSemana
import com.rutamercaderistas.domain.model.diasDeVisita
import com.rutamercaderistas.ui.components.DaySelector
import com.rutamercaderistas.ui.components.HeaderSection
import com.rutamercaderistas.ui.components.rememberHeaderCollapseState
import com.rutamercaderistas.ui.components.RouteSearchBar
import com.rutamercaderistas.ui.components.UpdateCard
import com.rutamercaderistas.ui.components.ShimmerDaySelector
import com.rutamercaderistas.ui.components.ShimmerLoadingContent
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import com.rutamercaderistas.ui.theme.MotionSprings
import com.rutamercaderistas.ui.theme.AppWindowWidth
import com.rutamercaderistas.ui.theme.appWindowWidth
import com.rutamercaderistas.ui.theme.rs
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.rutamercaderistas.viewmodel.RouteUiState
import com.rutamercaderistas.viewmodel.SyncUiState
import com.rutamercaderistas.viewmodel.UpdateState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainRouteContent(
    routeState: RouteUiState,
    syncState: SyncUiState,
    onCheckUpdate: () -> Unit,
    onNavigateToManual: () -> Unit,
    onSetCurrentDay: (DiaSemana?) -> Unit,
    onSelectRoute: (String) -> Unit,
    onInitialSync: () -> Unit,
    onHeaderRefresh: () -> Unit,
    onPullRefresh: () -> Unit,
    onExportRoute: () -> Unit,
    onBrandClick: (String) -> Unit,
    onAddressClick: (String) -> Unit,
    onShareLocal: (String) -> Unit,
    onGlobalSearch: () -> Unit = {},
    onDismissSyncChanges: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    novedadesPendientes: Int = 0,
    onOpenNovedades: () -> Unit = {},
    onOpenCodProv: () -> Unit = {},
    onRefreshPositioned: (Offset) -> Unit = {},
    showUpdateBanner: Boolean = false,
    updateCardState: UpdateState? = null,
    onUpdateNow: () -> Unit = {},
    onUpdateLater: () -> Unit = {},
    onCancelUpdate: () -> Unit = {},
    onRetryUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onRetryInstall: () -> Unit = {},
    onCancelInstall: () -> Unit = {},
) {
    val entries = routeState.entries
    val selectedRoute = routeState.selectedRoute
    val routes = routeState.routes
    val stats = routeState.stats
    val activeDays = routeState.activeDays
    val recentRoutes = routeState.recentRoutes
    val isDataLoaded = routeState.isDataLoaded && !routeState.isRouteLoading
    val isSyncing = syncState.isSyncing

    var searchActive by remember { mutableStateOf(false) }

    val activeDayNumbers by remember(activeDays) {
        derivedStateOf { activeDays.map { day -> diaDelMes(day) } }
    }

    // Locales distintos por día (misma agrupación que la lista del día).
    val dayCounts = remember(routeState.entries, activeDays) {
        activeDays.map { dia ->
            routeState.entries
                .filter { dia in diasDeVisita(it) }
                .distinctBy { it.codigo.uppercase() + it.local.uppercase() }
                .size
        }
    }
    val pagerState = rememberPagerState(pageCount = { activeDays.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()
    val s = rs()
    val dimens = LocalAppDimens.current
    // El header sigue al dedo; la conexión de nestedScroll vive en la grilla
    // del día (DayContent) para que el pull-to-refresh no se coma la expansión.
    val headerState = rememberHeaderCollapseState()
    LaunchedEffect(selectedRoute) {
        headerState.expandir()
    }

    LaunchedEffect(entries) {
        if (entries.isNotEmpty() && routeState.selectedRoute == null) {
            val lastRoute = routeState.routes.firstOrNull()
            if (lastRoute != null) onSelectRoute(lastRoute)
        }
    }

    LaunchedEffect(routeState.needsInitialLoad) {
        if (routeState.needsInitialLoad) {
            onInitialSync()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWide = appWindowWidth(maxWidth) != AppWindowWidth.Compact
        var selectedDayIndex by rememberSaveable { mutableIntStateOf(0) }
        val currentDay = if (isWide) {
            activeDays.getOrNull(selectedDayIndex) ?: activeDays.firstOrNull()
        } else {
            activeDays.getOrNull(pagerState.currentPage) ?: activeDays.firstOrNull()
        }

        // Fecha de hoy; se refresca al volver a primer plano para que, si la app
        // quedó abierta de un día para otro, el rutero salte al día nuevo.
        var hoy by remember { mutableStateOf(LocalDate.now()) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hoy = LocalDate.now() }

        // Una sola vez por (ruta, fecha): estaciona el rutero en el día de hoy.
        // Los refrescos de datos de la misma ruta no mueven lo que el usuario eligió.
        var estacionadoEn by rememberSaveable { mutableStateOf<String?>(null) }
        LaunchedEffect(routeState.isRouteLoading, selectedRoute, activeDays, hoy) {
            if (routeState.isRouteLoading) {
                estacionadoEn = null
                selectedDayIndex = 0
                pagerState.scrollToPage(0)
                return@LaunchedEffect
            }
            val clave = "$selectedRoute|$hoy"
            if (activeDays.isEmpty() || estacionadoEn == clave) return@LaunchedEffect
            val dia = DiaSemana.todos()[hoy.dayOfWeek.value - 1]
            // Si hoy no hay visitas, el próximo día con visitas; si no, el primero.
            val indice = activeDays.indexOf(dia).takeIf { it >= 0 }
                ?: activeDays.indexOfFirst { it.ordinal > dia.ordinal }.takeIf { it >= 0 }
                ?: 0
            estacionadoEn = clave
            selectedDayIndex = indice
            pagerState.scrollToPage(indice)
        }

        LaunchedEffect(currentDay, routeState.isRouteLoading) {
            if (!routeState.isRouteLoading) {
                onSetCurrentDay(currentDay)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HeaderSection(
                isOnline = syncState.isOnline,
                lastSyncRelative = routeState.lastSyncRelative,
                onRefresh = onHeaderRefresh,
                estado = headerState,
                onOpenManual = onNavigateToManual,
                onShare = onExportRoute,
                onCheckUpdate = onCheckUpdate,
                onGlobalSearch = onGlobalSearch,
                onOpenSettings = onOpenSettings,
                novedadesPendientes = novedadesPendientes,
                onOpenNovedades = onOpenNovedades,
                onOpenCodProv = onOpenCodProv,
                onRefreshPositioned = onRefreshPositioned,
            )

            if (isSyncing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
                syncState.syncPhase?.let { phase ->
                    Text(
                        text = phase,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimens.spacingLg, vertical = dimens.spacingXs)
                            // La fase cambia mientras se sincroniza; se anuncia sin
                            // robar foco (antes solo era visible).
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }

            // El banner anima su tamaño para no saltar el layout al aparecer.
            AnimatedVisibility(
                visible = showUpdateBanner,
                enter = if (LocalReducedMotionEnabled.current) {
                    fadeIn(animationSpec = tween(150))
                } else {
                    expandVertically(animationSpec = MotionSprings.default()) + fadeIn()
                },
                exit = if (LocalReducedMotionEnabled.current) {
                    fadeOut(animationSpec = tween(150))
                } else {
                    shrinkVertically(animationSpec = MotionSprings.default()) + fadeOut()
                },
            ) {
                updateCardState?.let { card ->
                    UpdateCard(
                        state = card,
                        onUpdate = onUpdateNow,
                        onLater = onUpdateLater,
                        onCancel = onCancelUpdate,
                        onRetry = onRetryUpdate,
                        onInstall = onInstallUpdate,
                        onRetryInstall = onRetryInstall,
                        onCancelInstall = onCancelInstall,
                        modifier = Modifier.padding(
                            horizontal = dimens.spacingLg,
                            vertical = dimens.spacingXs,
                        ),
                    )
                }
            }

            if (syncState.syncError != null && !isSyncing) {
                SyncErrorBanner(
                    message = syncState.syncError!!,
                    onRetry = onHeaderRefresh,
                )
            }

            if (syncState.syncChanges != null && !syncState.syncChanges!!.isEmpty && !isSyncing) {
                SyncChangesBanner(
                    changes = syncState.syncChanges!!,
                    onDismiss = onDismissSyncChanges,
                )
            }

            Spacer(modifier = Modifier.height(dimens.spacingXs))

            if (isDataLoaded) {
                RouteSearchBar(
                    routes = routes,
                    recentRoutes = recentRoutes,
                    selectedRoute = selectedRoute,
                    onRouteSelected = onSelectRoute,
                    onSearchActiveChanged = { searchActive = it },
                )
            }

            if (isDataLoaded && recentRoutes.isNotEmpty() && !searchActive) {
                RecentRoutesRow(
                    routes = recentRoutes.take(5),
                    selectedRoute = selectedRoute,
                    onRouteSelected = onSelectRoute,
                )
            }

            if (isDataLoaded) {
                if (!isWide && activeDays.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(dimens.spacingMd))
                    DaySelector(
                        days = activeDays,
                        dayNumbers = activeDayNumbers,
                        counts = dayCounts,
                        selectedIndex = pagerState.currentPage,
                        onDaySelected = { scope.launch { pagerState.animateScrollToPage(it) } },
                    )
                    Spacer(modifier = Modifier.height(dimens.spacingSm))
                }
            } else if (isSyncing) {
                Spacer(modifier = Modifier.height(dimens.spacingMd))
                ShimmerDaySelector()
            }
        }

        if (isDataLoaded && activeDays.isNotEmpty()) {
            if (isWide) {
                Row(modifier = Modifier.weight(1f)) {
                    DayList(
                        days = activeDays,
                        dayNumbers = activeDayNumbers,
                        counts = dayCounts,
                        selectedIndex = selectedDayIndex,
                        onDaySelected = { selectedDayIndex = it },
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                            DayContent(
                                routeState = routeState,
                                syncState = syncState,
                                isSyncing = isSyncing,
                                headerState = headerState,
                                onPullRefresh = onPullRefresh,
                            onBrandClick = onBrandClick,
                            onAddressClick = onAddressClick,
                            onShareLocal = onShareLocal,
                        )
                    }
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.weight(1f),
                ) {
                    DayContent(
                        routeState = routeState,
                        syncState = syncState,
                        isSyncing = isSyncing,
                        headerState = headerState,
                        onPullRefresh = onPullRefresh,
                        onBrandClick = onBrandClick,
                        onAddressClick = onAddressClick,
                        onShareLocal = onShareLocal,
                    )
                }
            }
        } else if (routeState.isRouteLoading) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.cargando),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (!isDataLoaded) {
            Box(modifier = Modifier.weight(1f)) {
                if (isSyncing) {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = dimens.scrollBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(dimens.spacingLg),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item { ShimmerLoadingContent() }
                    }
                } else {
                    FirstLaunchEmptyState(
                        isOffline = !syncState.isOnline,
                        onSync = onInitialSync,
                        onOpenManual = onNavigateToManual,
                    )
                }
            }
        }
        }
    }
}
