package com.rutamercaderistas.ui.screens.stock

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Badge
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.R
import com.rutamercaderistas.data.stock.StockCatalog
import com.rutamercaderistas.data.stock.StockFilters
import com.rutamercaderistas.data.stock.search.StockSugerencia
import com.rutamercaderistas.data.stock.search.StockBusquedas
import com.rutamercaderistas.data.stock.search.TipoBusquedaStock
import com.rutamercaderistas.data.stock.search.usosPorTipo
import com.rutamercaderistas.data.stock.search.opcionesDeLocales
import com.rutamercaderistas.data.stock.StockMode
import com.rutamercaderistas.data.stock.conLocal
import com.rutamercaderistas.data.stock.conRuta
import com.rutamercaderistas.data.stock.limpiar
import com.rutamercaderistas.data.stock.activos
import com.rutamercaderistas.data.stock.normalizarRuta
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppFilterChip
import com.rutamercaderistas.ui.theme.AccentGreen
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource

/**
 * Barra de búsqueda del encabezado: acepta producto, SKU o EAN (escrito o
 * escaneado). Queda fija bajo el banner, fuera del scroll de la lista.
 */
@Composable
internal fun StockSearchBar(
    modifier: Modifier = Modifier,
    value: String,
    onValueChange: (String) -> Unit,
    onScan: () -> Unit,
) {
    val dimens = LocalAppDimens.current
    val scanCd = stringResource(R.string.escanear_codigo_barras)
    val buscarCd = stringResource(R.string.buscar_cd)
    val limpiarCd = stringResource(R.string.limpiar_cd)
    val placeholder = stringResource(R.string.stock_buscar_placeholder)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            leadingIcon = {
                Icon(Icons.Outlined.Search, contentDescription = buscarCd)
            },
            trailingIcon = {
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.semantics { contentDescription = limpiarCd },
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = null)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        // Botón de escaneo: mismo estilo que el de Cód. EAN.
        val press = rememberPressInteractionSource()
        Box(
            modifier = Modifier
                .size(dimens.touchMin)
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
                .pressScale(press)
                .clickable(
                    interactionSource = press,
                    indication = LocalIndication.current,
                    onClick = onScan,
                    role = Role.Button,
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

// ── Filtros ────────────────────────────────────────────────────────

/**
 * Segmento Local | Ruta. Mientras el usuario no tocó el control, manda el
 * alcance activo; si lo tocó, manda su elección. Así se puede saltar de un
 * alcance al otro sin tener que limpiar el filtro anterior.
 */
internal fun segmentoAlcance(filtros: StockFilters, ultimo: Boolean?): Boolean =
    ultimo ?: (filtros.ruta.isNotBlank() && filtros.local.isBlank())

@Composable
internal fun StockScopeRow(
    catalog: StockCatalog,
    filters: StockFilters,
    historial: StockBusquedas,
    marcasRuta: List<String>,
    onFilter: ((StockFilters) -> StockFilters) -> Unit,
    onElegirLocal: (String) -> Unit,
    onElegirRuta: (String) -> Unit,
) {
    val dimens = LocalAppDimens.current
    // El segmentado tiene estado propio: si el usuario lo tocó, su elección manda
    // y se puede saltar de Local a Ruta sin limpiar el filtro anterior. Sólo
    // cuando no lo tocó (pantalla recién abierta o pref restaurado) manda el
    // alcance activo.
    var ultimoSegmento by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val enRuta = segmentoAlcance(filters, ultimoSegmento)
    var sheetAbierto by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimens.spacingSm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm),
        ) {
            SegmentoAlcance(
                enRuta = enRuta,
                onElegir = { ruta -> ultimoSegmento = ruta },
                modifier = Modifier.weight(1f),
            )
            StockFiltrosBoton(
                activos = filters.activos,
                onClick = { sheetAbierto = true },
            )
        }

        if (enRuta) {
            val localesPorRuta = remember(catalog.locales) {
                catalog.locales.flatMap { it.rutas }.groupingBy { it }.eachCount()
            }
            StockCombo(
                label = "Ruta",
                texto = filters.ruta,
                placeholder = "EMU-3",
                opciones = catalog.rutas
                    .sortedByDescending { localesPorRuta[it] ?: 0 }
                    .map { ruta ->
                        StockSugerencia(
                            valor = ruta,
                            etiqueta = ruta + " · " + (localesPorRuta[ruta] ?: 0),
                            claves = ruta + " " + normalizarRuta(ruta) + " " +
                                ruta.replace("-", " "),
                        )
                    },
                recientes = historial.rutas,
                usos = usosPorTipo(historial, TipoBusquedaStock.RUTA),
                onTexto = { texto -> onFilter { it.conRuta(texto) } },
                onElegir = { opcion -> onElegirRuta(opcion.valor) },
            )
        } else {
            // El campo muestra lo que realmente se busca (código o texto); el
            // nombre del local va debajo.
            val localElegido = catalog.locales.firstOrNull { it.code == filters.local }
            StockCombo(
                label = "Local",
                texto = filters.local,
                detalle = localElegido?.nombreCorto,
                placeholder = "Código o nombre",
                opciones = opcionesDeLocales(catalog.locales),
                recientes = historial.locales,
                usos = usosPorTipo(historial, TipoBusquedaStock.LOCAL),
                onTexto = { texto -> onFilter { it.conLocal(texto) } },
                onElegir = { opcion -> onElegirLocal(opcion.valor) },
            )
        }
    }

    if (sheetAbierto) {
        StockFiltrosSheet(
            catalog = catalog,
            filters = filters,
            historial = historial,
            marcasRuta = marcasRuta,
            onAplicar = { marca, modo ->
                onFilter { it.copy(marca = marca, modo = modo) }
                sheetAbierto = false
            },
            onDismiss = { sheetAbierto = false },
        )
    }
}

/** Segmentado Local | Ruta: elige el alcance principal de la búsqueda. */
@Composable
private fun SegmentoAlcance(
    enRuta: Boolean,
    onElegir: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val localLabel = stringResource(R.string.stock_segmento_local)
    val rutaLabel = stringResource(R.string.stock_segmento_ruta)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(false to localLabel, true to rutaLabel).forEach { (esRuta, etiqueta) ->
            val activo = esRuta == enRuta
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (activo) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                contentColor = if (activo) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                border = BorderStroke(
                    1.dp,
                    if (activo) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .selectable(
                        selected = activo,
                        role = Role.Tab,
                        onClick = { if (!activo) onElegir(esRuta) },
                    ),
            ) {
                Text(
                    text = etiqueta,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                )
            }
        }
    }
}

/** Botón Filtros con la cuenta de filtros activos. */
@Composable
private fun StockFiltrosBoton(
    activos: Int,
    onClick: () -> Unit,
) {
    val filtrosLabel = stringResource(R.string.stock_filtros)
    Box {
        AppFilterChip(
            selected = activos > 0,
            onClick = onClick,
            label = { Text(filtrosLabel) },
            leadingIcon = {
                Icon(
                    Icons.Outlined.FilterList,
                    contentDescription = null,
                    Modifier.size(18.dp),
                )
            },
        )
        if (activos > 0) {
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Text(
                    text = activos.toString(),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/**
 * Bottom sheet de Filtros: Marca y agrupación. Los cambios se aplican sólo
 * con "Aplicar"; el "Limpiar" global vive en la fila de orden.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockFiltrosSheet(
    catalog: StockCatalog,
    filters: StockFilters,
    historial: StockBusquedas,
    marcasRuta: List<String>,
    onAplicar: (marca: String, modo: StockMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val dimens = LocalAppDimens.current
    var marca by rememberSaveable { mutableStateOf(filters.marca) }
    var modoNombre by rememberSaveable { mutableStateOf(filters.modo.name) }
    val modo = runCatching { StockMode.valueOf(modoNombre) }
        .getOrDefault(StockMode.POR_LOCAL)
    val hayRuta = filters.ruta.isNotBlank()
    val localesPorMarca = if (hayRuta) {
        catalog.localesPorRutaMarca[normalizarRuta(filters.ruta)].orEmpty()
    } else {
        emptyMap()
    }

    val filtrosLabel = stringResource(R.string.stock_filtros)
    val agruparLabel = stringResource(R.string.stock_agrupar_por)
    val porLocalLabel = stringResource(R.string.stock_por_local)
    val porMarcaLabel = stringResource(R.string.stock_por_marca)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .padding(horizontal = dimens.spacingLg)
                .padding(bottom = dimens.spacingXxl),
            verticalArrangement = Arrangement.spacedBy(dimens.spacingMd),
        ) {
            Text(
                text = filtrosLabel,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            StockCombo(
                label = "Marca",
                texto = marca,
                placeholder = "Marca",
                opciones = marcasRuta.map { nombre ->
                    StockSugerencia(
                        valor = nombre,
                        // El conteo de locales sólo tiene sentido con ruta.
                        etiqueta = if (hayRuta) {
                            nombre + " · " + (localesPorMarca[nombre] ?: 0)
                        } else {
                            nombre
                        },
                        claves = nombre,
                    )
                },
                recientes = historial.marcas,
                usos = usosPorTipo(historial, TipoBusquedaStock.MARCA),
                onTexto = { marca = it },
                onElegir = { opcion -> marca = opcion.valor },
            )
            Text(
                text = agruparLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppFilterChip(
                    selected = modo == StockMode.POR_LOCAL,
                    onClick = { modoNombre = StockMode.POR_LOCAL.name },
                    label = { Text(porLocalLabel) },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Storefront,
                            contentDescription = null,
                            Modifier.size(18.dp),
                        )
                    },
                )
                AppFilterChip(
                    selected = modo == StockMode.POR_MARCA,
                    onClick = { modoNombre = StockMode.POR_MARCA.name },
                    label = { Text(porMarcaLabel) },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Inventory2,
                            contentDescription = null,
                            Modifier.size(18.dp),
                        )
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Spacer(Modifier.weight(1f))
                AppButton(
                    text = "Aplicar",
                    onClick = { onAplicar(marca, modo) },
                )
            }
        }
    }
}

/** Punto verde que late: marca que el filtro está activo. */
@Composable
internal fun PuntoActivo(modifier: Modifier = Modifier) {
    val reducir = LocalReducedMotionEnabled.current
    val alfa = if (reducir) {
        1f
    } else {
        val transicion = rememberInfiniteTransition(label = "puntoActivo")
        transicion.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "alfaPunto",
        ).value
    }
    Box(modifier = modifier.size(12.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(AccentGreen.copy(alpha = alfa * 0.35f), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(AccentGreen.copy(alpha = alfa), CircleShape),
        )
    }
}

/** Estado accesible de una tarjeta-filtro: se anuncia seleccionada o no. */
internal fun Modifier.filtroSemantica(
    etiqueta: String,
    valor: Int,
    seleccionada: Boolean,
    alClic: () -> Unit,
): Modifier = semantics(mergeDescendants = true) {
    role = Role.Button
    selected = seleccionada
    stateDescription = if (seleccionada) "Filtro activo" else "Filtro inactivo"
    contentDescription = etiqueta + ", " + valor + " productos" +
        if (seleccionada) ", filtro activo" else ""
    // Sin esto, el nodo fusionado anuncia el botón pero TalkBack no lo activa.
    onClick(label = if (seleccionada) "Quitar filtro" else "Filtrar") {
        alClic()
        true
    }
}
