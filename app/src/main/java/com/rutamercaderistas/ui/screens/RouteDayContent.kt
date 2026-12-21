package com.rutamercaderistas.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import com.rutamercaderistas.ui.theme.AccentGreenSoft
import com.rutamercaderistas.ui.theme.AccentGreenText
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.R
import com.rutamercaderistas.domain.model.DiaSemana
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppButtonVariant
import com.rutamercaderistas.ui.components.HeaderCollapseState
import com.rutamercaderistas.ui.components.InfoTooltip
import com.rutamercaderistas.ui.components.StoreCard
import com.rutamercaderistas.ui.components.DropletToast
import com.rutamercaderistas.ui.theme.LocalAppDimens
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.rutamercaderistas.viewmodel.RouteUiState
import com.rutamercaderistas.viewmodel.SyncUiState
import java.time.LocalDate

@Composable
internal fun FirstLaunchEmptyState(
    isOffline: Boolean,
    onSync: () -> Unit,
    onOpenManual: () -> Unit = {},
) {
    val dimens = LocalAppDimens.current
    val cd = stringResource(R.string.empty_state_cd)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(dimens.spacingLg)
            .semantics { contentDescription = cd },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isOffline) Icons.Outlined.CloudOff else Icons.Outlined.CloudDownload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
        }
        Spacer(modifier = Modifier.height(dimens.spacingLg))
        Text(
            text = stringResource(R.string.empty_state_titulo),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(dimens.spacingXs))
        if (isOffline) {
            Text(
                text = stringResource(R.string.empty_state_offline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.empty_state_subtitulo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                InfoTooltip(
                    helper = {
                        Text(
                            text = stringResource(R.string.ayuda_planilla),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(dimens.spacingLg))
        AppButton(
            text = stringResource(R.string.empty_state_accion),
            onClick = onSync,
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Outlined.Sync,
        )
        Spacer(modifier = Modifier.height(dimens.spacingSm))
        AppButton(
            text = stringResource(R.string.header_manual_usuario),
            onClick = onOpenManual,
            variant = AppButtonVariant.Text,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayContent(
    routeState: RouteUiState,
    syncState: SyncUiState,
    isSyncing: Boolean,
    headerState: HeaderCollapseState,
    onPullRefresh: () -> Unit,
    onBrandClick: (String) -> Unit,
    onAddressClick: (String) -> Unit,
    onShareLocal: (String) -> Unit,
) {
    val dimens = LocalAppDimens.current
    val gridState = rememberLazyGridState()
    // El selector de días es fijo: cuando la grilla ya está scrolleada, el
    // contenido se cortaba seco contra su borde. Un fade corto bajo el
    // selector suaviza el corte y desaparece al volver al tope.
    val topFade by animateFloatAsState(
        targetValue = if (gridState.canScrollBackward) 1f else 0f,
        animationSpec = tween(180),
        label = "dayTopFade",
    )
    val fadeColor = MaterialTheme.colorScheme.background
    val scrollProgress by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            val visible = info.visibleItemsInfo
            if (total <= 0 || visible.isEmpty()) 0f
            else {
                val last = visible.lastOrNull()?.index ?: 0
                ((last + 1).toFloat() / total.toFloat()).coerceIn(0f, 1f)
            }
        }
    }
    val showScrollProgress = routeState.currentDayLocales.size > 4
    // Toast-gota de "dirección copiada" (lo dispara StoreCard por long-press).
    var copyToast by remember { mutableStateOf<String?>(null) }
    val copiedMessage = stringResource(R.string.direccion_copiada)

    // El toast-gota flota SOBRE la lista: va como hermano del contenido
    // (hijo directo de este Box), nunca dentro del Column — un fillMaxSize
    // dentro del Column le robaba todo el alto a la grilla (lista en blanco).
    Box(modifier = Modifier.fillMaxSize()) {
    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = onPullRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (showScrollProgress) {
                LinearProgressIndicator(
                    progress = { scrollProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = dimens.routeGridMinWidth),
                contentPadding = PaddingValues(bottom = dimens.scrollBottomPadding),
                verticalArrangement = Arrangement.spacedBy(dimens.spacingLg),
                horizontalArrangement = Arrangement.spacedBy(dimens.spacingLg),
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    // El header se colapsa/expande desde la grilla, no desde
                    // el Column externo: así el gesto de bajar en el tope
                    // expande el header antes de que PullToRefresh lo tome.
                    .nestedScroll(headerState.nestedScrollConnection)
                    // El fade vive dentro de la grilla: queda debajo del
                    // selector y del progreso, sin robar alto ni toques.
                    .drawWithCache {
                        val fadeBrush = Brush.verticalGradient(
                            colors = listOf(fadeColor, fadeColor.copy(alpha = 0f)),
                            startY = 0f,
                            endY = dimens.spacingMd.toPx(),
                        )
                        onDrawWithContent {
                            drawContent()
                            if (topFade > 0.01f) {
                                drawRect(brush = fadeBrush, alpha = topFade)
                            }
                        }
                    },
            ) {
            val locales = routeState.currentDayLocales
            if (locales.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(dimens.spacingSection),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.sin_visitas_dia),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                if (!syncState.isOnline) {
                    item(key = "offline_badge", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dimens.spacingXxl),
                        ) {
                            val sinConexionCd = stringResource(R.string.sin_conexion_cd)
                            Box(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.sin_conexion_datos),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.semantics { contentDescription = sinConexionCd },
                                    )
                                }
                            }
                        }
                    }
                }
                items(
                    count = locales.size,
                    key = { index -> "${locales[index].codigo}|${locales[index].local}" },
                    contentType = { "locale" },
                ) { index ->
                    val local = locales[index]
                    StoreCard(
                        local = local,
                        index = index,
                        marcaResaltada = null,
                        onBrandClick = onBrandClick,
                        onAddressClick = onAddressClick,
                        onShareLocal = onShareLocal,
                        onCopyAddress = { copyToast = copiedMessage },
                        // Sin spring de reubicación: las tarjetas vecinas siguen
                        // cuadro a cuadro al acordeón y no lo tapan.
                        modifier = Modifier
                            .animateItem(placementSpec = null)
                            .padding(horizontal = dimens.cardPaddingH),
                    )
                }
                }
            }
        }
    }
    DropletToast(
        message = copyToast,
        onTimeout = { copyToast = null },
    )
    }
}

@Composable
internal fun DayList(
    days: List<DiaSemana>,
    dayNumbers: List<Int>,
    counts: List<Int>,
    selectedIndex: Int,
    onDaySelected: (Int) -> Unit,
) {
    val dimens = LocalAppDimens.current
    val selectedDay = days.getOrNull(selectedIndex)
    val selectedNumber = dayNumbers.getOrNull(selectedIndex)
    // Ancla de encabezado para TalkBack: en tablet el riel de días es el
    // título de la sección; sin esto la navegación por encabezados salta del
    // header a cada local, sin decir qué día se está viendo.
    val dayTitle = selectedDay?.let {
        if (selectedNumber != null) "Día ${it.nombreCompleto} $selectedNumber"
        else "Día ${it.nombreCompleto}"
    }
    LazyColumn(
        contentPadding = PaddingValues(
            start = dimens.spacingMd,
            top = dimens.spacingMd,
            end = dimens.spacingMd,
            bottom = dimens.scrollBottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(dimens.spacingSm),
        modifier = Modifier
            .fillMaxHeight()
            .width(180.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .semantics {
                heading()
                if (dayTitle != null) contentDescription = dayTitle
            },
    ) {
        items(count = days.size, key = { days[it].name }, contentType = { "dia" }) { index ->
            val dia = days[index]
            val num = dayNumbers.getOrNull(index) ?: 0
            val isSelected = index == selectedIndex
            DayListChip(
                dia = dia,
                num = num,
                count = counts.getOrNull(index),
                isSelected = isSelected,
                onClick = { onDaySelected(index) },
            )
        }
    }
}

@Composable
private fun DayListChip(
    dia: DiaSemana,
    num: Int,
    count: Int?,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val dimens = LocalAppDimens.current
    val hoy = remember { DiaSemana.deFecha(LocalDate.now()) }
    val esHoy = dia == hoy
    val pasado = dia < hoy
    val interaction = rememberPressInteractionSource()
    val textColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val subColor = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
        else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (pasado && !isSelected) 0.55f else 1f)
            .pressScale(interaction)
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = "${dia.nombreCompleto} $num" +
                    (if (count != null) ", $count locales" else "") + (if (esHoy) ", hoy" else "")
            }
            .padding(horizontal = dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${dia.nombreCompleto} $num",
                style = MaterialTheme.typography.titleSmall,
                color = textColor,
            )
            if (count != null) {
                Text(text = "$count locales", style = MaterialTheme.typography.bodySmall, color = subColor)
            }
        }
        if (esHoy) {
            Text(
                text = "HOY",
                style = MaterialTheme.typography.labelSmall,
                color = AccentGreenText,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AccentGreenSoft)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
