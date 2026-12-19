package com.rutamercaderistas.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

import androidx.lifecycle.compose.currentStateAsState
import com.rutamercaderistas.BuildConfig
import com.rutamercaderistas.R

import com.rutamercaderistas.ui.theme.AccentGreen
import com.rutamercaderistas.ui.theme.HeaderDeepIndigo
import com.rutamercaderistas.ui.theme.HeaderIndigo
import com.rutamercaderistas.ui.theme.HeaderMidIndigo
import com.rutamercaderistas.ui.theme.HeaderViolet
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import com.rutamercaderistas.ui.theme.OfflineRed
import com.rutamercaderistas.ui.theme.Wave1Indigo
import com.rutamercaderistas.ui.theme.Wave2Violet
import com.rutamercaderistas.ui.theme.Wave3Lavender
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val TWO_PI = (2 * PI).toFloat()

// Alfas según el colapso (0 = expandido, 1 = colapsado). Se leen en layout o
// dibujo (graphicsLayer, Canvas) y no en composición: así el gesto no
// recompone el header en cada frame.
private val HeaderCollapseState.bigAlpha: Float
    get() = (1f - fraction * 1.6f).coerceIn(0f, 1f)
private val HeaderCollapseState.compactAlpha: Float
    get() = ((fraction - 0.35f) * 2.2f).coerceIn(0f, 1f)
private val HeaderCollapseState.extraAlpha: Float
    get() = ((0.72f - fraction) / 0.72f).coerceIn(0f, 1f)

// ── Métricas del header ──────────────────────────────────────────────
// El header colapsa por scroll: [HeaderTopRowHeight] siempre se ve (título +
// acciones de 48 dp) y las líneas de estado/fecha/banner quedan debajo,
// recortadas cuando el alto baja. El alto lo manda el gesto, no una animación:
// el estado sigue al dedo y el scroll se consume para que la lista no salte.
private val HeaderTopPadding = 6.dp
private val HeaderTopRowHeight = 56.dp
private val HeaderGap = 6.dp
private val HeaderBottomPadding = 10.dp
private val HeaderExpandedSlack = 2.dp

@Stable
class HeaderCollapseState internal constructor(
    private var expandedPx: Float,
    private var collapsedPx: Float,
) {
    var heightPx by mutableFloatStateOf(expandedPx)
        private set

    /** 0 = expandido; 1 = colapsado. */
    val fraction: Float
        get() = if (expandedPx <= collapsedPx) {
            1f
        } else {
            ((expandedPx - heightPx) / (expandedPx - collapsedPx)).coerceIn(0f, 1f)
        }

    fun reconfigurar(expanded: Float, collapsed: Float) {
        val nuevoColapsado = collapsed.coerceAtLeast(0f)
        val nuevoExpandido = expanded.coerceAtLeast(nuevoColapsado)
        val estabaExpandido = heightPx >= expandedPx - 0.5f
        val estabaColapsado = heightPx <= collapsedPx + 0.5f
        expandedPx = nuevoExpandido
        collapsedPx = nuevoColapsado
        heightPx = when {
            estabaExpandido -> expandedPx
            estabaColapsado -> collapsedPx
            else -> heightPx.coerceIn(collapsedPx, expandedPx)
        }
    }

    fun expandir() {
        heightPx = expandedPx
    }

    fun colapsar() {
        heightPx = collapsedPx
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        // Bajar en la lista (dedo hacia arriba: y < 0) encoge el header y ese
        // alto se descuenta del scroll: el contenido no salta.
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y >= 0f) return Offset.Zero
            return desplazar(available.y)
        }

        // Subir: el sobrante que la lista no pudo consumir (ya está arriba)
        // devuelve el alto al header.
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (available.y <= 0f) return Offset.Zero
            return desplazar(available.y)
        }
    }

    private fun desplazar(delta: Float): Offset {
        val objetivo = (heightPx + delta).coerceIn(collapsedPx, expandedPx)
        val consumido = objetivo - heightPx
        if (consumido != 0f) heightPx = objetivo
        return Offset(0f, consumido)
    }
}

/**
 * Alto expandido = lo que miden las líneas de estado/fecha con la tipografía
 * actual (respeta zoom). El colapsado es la fila de título + acciones. Se
 * recalcula si cambia la tipografía.
 */
@Composable
fun rememberHeaderCollapseState(): HeaderCollapseState {
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val lineas = with(density) {
        typography.bodyMedium.lineHeight.toDp() + typography.labelLarge.lineHeight.toDp()
    }
    val base = HeaderTopPadding + HeaderTopRowHeight + HeaderGap
    val expanded = base + lineas + HeaderBottomPadding + HeaderExpandedSlack
    val expandedPx = with(density) { expanded.toPx() }
    val collapsedPx = with(density) { base.toPx() }
    val state = remember { HeaderCollapseState(expandedPx, collapsedPx) }
    LaunchedEffect(expandedPx, collapsedPx) {
        state.reconfigurar(expandedPx, collapsedPx)
    }
    return state
}

@Composable
private fun rememberFechaHoy(): String? {
    val formatter = remember {
        DateTimeFormatter.ofPattern("EEEE d", Locale.forLanguageTag("es-CL"))
    }
    return remember { LocalDate.now().format(formatter).replaceFirstChar { it.uppercase() } }
}

@Composable
fun HeaderSection(
    isOnline: Boolean,
    lastSyncRelative: String,
    onRefresh: () -> Unit,
    onOpenManual: () -> Unit,
    estado: HeaderCollapseState,
    modifier: Modifier = Modifier,
    onShare: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    onGlobalSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    novedadesPendientes: Int = 0,
    onOpenNovedades: () -> Unit = {},
    onOpenCodProv: () -> Unit = {},
    onRefreshPositioned: (Offset) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val dimens = LocalAppDimens.current
    val themeBackground = MaterialTheme.colorScheme.background
    val syncCd = stringResource(R.string.header_sincronizar_cd)
    val searchCd = stringResource(R.string.header_buscar_cd)
    val menuCd = stringResource(R.string.header_menu_cd)
    val fechaHoy = rememberFechaHoy()

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // El alto y los alfas siguen al dedo en cada frame: se leen en layout y
    // dibujo (layout { }, graphicsLayer { }, Canvas), no aquí. En composición
    // solo entran los umbrales, que cambian rara vez. Las dos versiones del
    // título se cruzan mientras el header baja; el estado/fecha se van antes
    // de quedar recortados.
    val showExtras by remember(estado) { derivedStateOf { estado.fraction < 0.72f } }
    val showBigTitle by remember(estado) { derivedStateOf { estado.fraction <= 0.5f } }
    val casiColapsado by remember(estado) { derivedStateOf { estado.fraction >= 0.98f } }

    // La onda solo corre con la pantalla activa. Al abrir Marcas o Stock el
    // MainRoute queda en STARTED: la transición infinita se dispone y no
    // sigue gastando frames fuera de pantalla. También se apaga al colapsar
    // el header y con movimiento reducido.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val headerOnScreen = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val reducedMotion = LocalReducedMotionEnabled.current
    val animateWaves = !reducedMotion && headerOnScreen && !casiColapsado
    val phaseState: State<Float> = if (animateWaves) {
        val transition = rememberInfiniteTransition(label = "headerWave")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = TWO_PI,
            animationSpec = infiniteRepeatable(
                animation = tween(8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "headerWavePhase",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val fondo = remember(themeBackground) {
        Brush.verticalGradient(
            0.0f to HeaderDeepIndigo,
            0.42f to HeaderMidIndigo,
            0.72f to HeaderIndigo,
            0.93f to HeaderViolet,
            1.0f to themeBackground,
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                // El alto lo manda el gesto: se lee en layout, no en composición.
                val h = (estado.heightPx + statusTop.toPx()).roundToInt()
                    .coerceIn(constraints.minHeight, constraints.maxHeight)
                val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .clipToBounds(),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // Fase y colapso se leen aquí (dibujo): cada frame redibuja la onda
            // sin recomponer el header.
            val phase = phaseState.value
            val waveAlpha = estado.bigAlpha

            drawRect(brush = fondo)

            if (waveAlpha > 0.01f) {
                val path1 = Path().apply {
                    moveTo(0f, h * 0.72f)
                    for (x in 0..w.toInt() step 4) {
                        val y = h * 0.72f + sin(x * 0.008f + phase) * 8f + sin(x * 0.015f + phase * 1.3f) * 4f
                        lineTo(x.toFloat(), y)
                    }
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path1, Wave1Indigo.copy(alpha = 0.25f * waveAlpha))

                val path2 = Path().apply {
                    moveTo(0f, h * 0.82f)
                    for (x in 0..w.toInt() step 4) {
                        val y = h * 0.82f + sin(x * 0.012f - phase * 0.7f) * 6f + sin(x * 0.02f + phase) * 3f
                        lineTo(x.toFloat(), y)
                    }
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path2, Wave2Violet.copy(alpha = 0.18f * waveAlpha))

                val path3 = Path().apply {
                    moveTo(0f, h * 0.62f)
                    for (x in 0..w.toInt() step 4) {
                        val y = h * 0.62f + sin(x * 0.005f + phase * 0.5f) * 4f
                        lineTo(x.toFloat(), y)
                    }
                    lineTo(w, h * 0.9f)
                    lineTo(0f, h * 0.9f)
                    close()
                }
                drawPath(path3, Wave3Lavender.copy(alpha = 0.12f * waveAlpha))

                val dotPositions = (0..8).map { i ->
                    val x = w * (i + 1) / 10f
                    val y = h * 0.35f + sin(x * 0.025f + phase * 0.4f + i * 0.5f) * 10f
                    Offset(x, y)
                }
                for (i in 0 until dotPositions.lastIndex) {
                    drawLine(
                        Color.White.copy(alpha = 0.05f * waveAlpha),
                        dotPositions[i],
                        dotPositions[i + 1],
                        strokeWidth = 1.2f,
                    )
                }
                dotPositions.forEach { pos ->
                    drawCircle(Color.White.copy(alpha = 0.12f * waveAlpha), radius = 2f, center = pos)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    start = dimens.spacingSection,
                    end = dimens.spacingSection,
                    top = HeaderTopPadding,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HeaderTopRowHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // Título expandido (34 sp): se apaga mientras baja.
                    Row(
                        modifier = Modifier
                            .graphicsLayer { alpha = estado.bigAlpha }
                            .then(
                                if (showBigTitle) Modifier
                                else Modifier.clearAndSetSemantics { },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.header_rutero),
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { heading() },
                        )
                        Spacer(Modifier.width(8.dp))
                        OnlineDot(isOnline)
                    }
                    // Título compacto (17 sp): aparece cuando la fila de 56 dp
                    // ya no alcanza para el de 34 sp.
                    Row(
                        modifier = Modifier
                            .graphicsLayer { alpha = estado.compactAlpha }
                            .then(
                                if (showBigTitle) Modifier.clearAndSetSemantics { }
                                else Modifier,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.header_rutero),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { heading() },
                        )
                        Spacer(Modifier.width(8.dp))
                        OnlineDot(isOnline)
                    }
                }

                Spacer(Modifier.width(8.dp))
                HeaderAction(
                    icon = Icons.Outlined.Refresh,
                    description = syncCd,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRefresh()
                    },
                    modifier = Modifier.onGloballyPositioned { coordinates ->
                        onRefreshPositioned(coordinates.boundsInWindow().center)
                    },
                )
                Spacer(Modifier.width(8.dp))
                HeaderAction(
                    icon = Icons.Filled.Search,
                    description = searchCd,
                    onClick = onGlobalSearch,
                )
                Spacer(Modifier.width(8.dp))
                HeaderAction(
                    icon = Icons.Outlined.Campaign,
                    description = if (novedadesPendientes > 0) "Novedades KPI One ($novedadesPendientes pendientes)"
                    else "Novedades KPI One",
                    onClick = {
                        expanded = false
                        onOpenNovedades()
                    },
                    badge = novedadesPendientes > 0,
                )
                Spacer(Modifier.width(8.dp))
                HeaderAction(
                    icon = Icons.Outlined.MoreVert,
                    description = menuCd,
                    onClick = { expanded = true },
                )

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.header_compartir_ruta)) },
                        onClick = {
                            expanded = false
                            onShare()
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.header_compartir_ruta),
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.stats_cod_prov_label)) },
                        onClick = {
                            expanded = false
                            onOpenCodProv()
                        },
                        leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.header_manual_usuario)) },
                        onClick = {
                            expanded = false
                            onOpenManual()
                        },
                        leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.header_buscar_actualizacion)) },
                        onClick = {
                            expanded = false
                            onCheckUpdate()
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.SystemUpdate,
                                contentDescription = stringResource(R.string.header_buscar_actualizacion),
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.header_ajustes)) },
                        onClick = {
                            expanded = false
                            onOpenSettings()
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.header_ajustes),
                            )
                        },
                    )

                }
            }

            Spacer(Modifier.height(HeaderGap))

            if (showExtras) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = estado.extraAlpha },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isOnline) {
                                stringResource(R.string.header_en_linea, lastSyncRelative)
                            } else {
                                stringResource(R.string.header_sin_conexion)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    if (fechaHoy != null) {
                        Text(
                            text = fechaHoy,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(HeaderBottomPadding))
        }
    }
}

@Composable
private fun OnlineDot(isOnline: Boolean) {
    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (isOnline) AccentGreen else OfflineRed),
    )
}

@Composable
private fun HeaderAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
) {
    val touch = LocalAppDimens.current.touchMin
    val interaction = rememberPressInteractionSource()
    Box(
        modifier = modifier
            .size(touch)
            .pressScale(interaction)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.2f))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
        if (badge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HeaderSectionPreview() {
    if (BuildConfig.DEBUG) {
        com.rutamercaderistas.ui.theme.MercaderistasTheme {
            HeaderSection(
                isOnline = true,
                lastSyncRelative = "hace 2 min",
                onRefresh = {},
                onOpenManual = {},
                estado = rememberHeaderCollapseState(),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HeaderSectionPreviewOffline() {
    if (BuildConfig.DEBUG) {
        com.rutamercaderistas.ui.theme.MercaderistasTheme {
            HeaderSection(
                isOnline = false,
                lastSyncRelative = "hace 2 días",
                onRefresh = {},
                onOpenManual = {},
                estado = rememberHeaderCollapseState(),
            )
        }
    }
}