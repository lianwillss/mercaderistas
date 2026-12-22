package com.rutamercaderistas.ui.screens

import com.rutamercaderistas.util.direccionParaMapas
import com.rutamercaderistas.util.comunaVisible
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.rutamercaderistas.ui.theme.MotionSprings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import com.rutamercaderistas.ui.components.MatchedBrandLine
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.delay
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.semantics.heading
import com.rutamercaderistas.domain.model.DiaSemana
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.rutamercaderistas.R
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.ui.components.AppFilterChip
import com.rutamercaderistas.ui.components.CodigoChip
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource
import com.rutamercaderistas.util.matchedBrands
import com.rutamercaderistas.domain.model.diasLabel
import com.rutamercaderistas.domain.model.diasVisita
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.rs
import com.rutamercaderistas.ui.theme.storeColor
import androidx.compose.ui.platform.LocalContext
import com.rutamercaderistas.ui.theme.storeSoftColor

@Composable
internal fun AnimatedLocaleCard(
    index: Int,
    local: LocalDelDia,
    selected: Boolean,
    onClick: () -> Unit,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit = {},
    searchQuery: String = "",
    onBrandSearch: (String) -> Unit = {},
    focusBrand: String? = null,
) {
    // Solo las primeras 8 tarjetas entran escalonadas; las demás nacen visibles.
    var visible by remember { mutableStateOf(index >= 8) }
    val reducedMotion = LocalReducedMotionEnabled.current
    val animAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reducedMotion) tween(150) else MotionSprings.default(),
        label = "localeCardAlpha",
    )
    val animOffsetY by animateDpAsState(
        targetValue = if (visible) 0.dp else 12.dp,
        animationSpec = if (reducedMotion) tween(150) else MotionSprings.default(),
        label = "localeCardOffset",
    )
    if (!visible) {
        LaunchedEffect(Unit) {
            if (!reducedMotion) delay(index * 40L)
            visible = true
        }
    }
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = animAlpha
                translationY = animOffsetY.value * density.density
            },
    ) {
        LocaleCard(
            local = local,
            selected = selected,
            onClick = onClick,
            onAddressClick = onAddressClick,
            onCopyAddress = onCopyAddress,
            searchQuery = searchQuery,
            onBrandSearch = onBrandSearch,
            focusBrand = focusBrand,
        )
    }
}

@Composable
private fun LocaleCard(
    local: LocalDelDia,
    selected: Boolean,
    onClick: () -> Unit,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit = {},
    searchQuery: String = "",
    onBrandSearch: (String) -> Unit = {},
    focusBrand: String? = null,
) {
    val localSeleccionadoCd = if (selected) stringResource(R.string.local_seleccionado_cd, local.local.ifBlank { stringResource(R.string.sin_numero) }) else ""
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClick = onClick,
                role = Role.Button,
                onClickLabel = stringResource(R.string.busqueda_ver_detalle, local.local.ifBlank { stringResource(R.string.sin_numero) }),
            )
            .semantics {
                stateDescription = localSeleccionadoCd
            },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            // La selección de un local es secundaria: superficie neutra y
            // borde índigo, no una tarjeta entera lavanda.
            containerColor = if (selected) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        LocaleCardContent(
            local = local,
            onAddressClick = onAddressClick,
            onCopyAddress = onCopyAddress,
            searchQuery = searchQuery,
            onBrandSearch = onBrandSearch,
            focusBrand = focusBrand,
        )
    }
}

/** Encabezado de sección de marca: nombre + locales + días (union). */
@Composable
internal fun BrandSectionHeader(
    brand: String,
    count: Int,
    days: Set<DiaSemana>,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$brand · ${pluralStringResource(R.plurals.brand_locales_count, count, count)}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        if (days.isNotEmpty()) {
            Text(
                text = diasLabel(days),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Filtro "¿dónde la veo el día X?": Todos + 7 días. */
@Composable
internal fun DayFilterChips(
    selectedDay: DiaSemana?,
    onDaySelected: (DiaSemana?) -> Unit,
) {
    val filtrarPorDiaCd = stringResource(R.string.filtrar_por_dia_cd)
    val todasLosDiasCd = stringResource(R.string.todas_los_dias_cd)
    val todasCd = stringResource(R.string.todas_cd)
    val diaSeleccionadoCd = stringResource(R.string.dia_seleccionado_cd)
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "day_all") {
            Box(modifier = Modifier.heightIn(min = 48.dp)) {
                AppFilterChip(
                    selected = selectedDay == null,
                    onClick = { onDaySelected(null) },
                    label = { Text(stringResource(R.string.todas)) },
                    modifier = Modifier
                        .semantics {
                            contentDescription = filtrarPorDiaCd
                            stateDescription = if (selectedDay == null) todasLosDiasCd else todasCd
                        }
                )
            }
        }
        items(DiaSemana.todos(), key = { it.name }) { dia ->
            val diaSeleccionadoStr = stringResource(R.string.dia_seleccionado_cd, dia.nombreCompleto)
            Box(modifier = Modifier.heightIn(min = 48.dp)) {
                AppFilterChip(
                    selected = selectedDay == dia,
                    onClick = { onDaySelected(if (selectedDay == dia) null else dia) },
                    label = { Text(dia.abreviacion) },
                    modifier = Modifier
                        .semantics {
                            contentDescription = filtrarPorDiaCd
                            stateDescription = if (selectedDay == dia) diaSeleccionadoStr else dia.nombreCompleto
                        }
                )
            }
        }
    }
}

/** Copia "dirección, comuna" al portapapeles (sin toast: lo pone el llamador). */
internal fun copyAddressToClipboard(context: android.content.Context, local: LocalDelDia) {
    val addressText = buildString {
        append(local.direccion)
        if (local.comunaVisible.isNotBlank()) append(", ${local.comunaVisible}")
    }
    context.getSystemService(android.content.ClipboardManager::class.java)
        ?.setPrimaryClip(android.content.ClipData.newPlainText("Dirección", addressText))
}

@Composable
internal fun LocaleCardContent(
    local: LocalDelDia,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit = {},
    searchQuery: String = "",
    onBrandSearch: (String) -> Unit = {},
    focusBrand: String? = null,
) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    // Todas las coincidencias para poder avisar cuántas marcas quedan fuera
    // de la tarjeta; en la sección de una marca solo interesa esa marca.
    val allMatched = remember(local, searchQuery) {
        matchedBrands(local, searchQuery, limit = Int.MAX_VALUE)
    }
    val matched = remember(allMatched, focusBrand) {
        if (focusBrand != null) allMatched.filter { it.nombre == focusBrand }
        else allMatched.take(2)
    }
    val hiddenBrands = if (focusBrand != null) 0
    else (allMatched.size - matched.size).coerceAtLeast(0)
    val dias = remember(local) { local.diasVisita() }
    val diasTexto = diasLabel(dias)
    // La tarjeta completa es clickeable (abre el detalle): se deja que TalkBack
    // lea sus textos y que la dirección/copiar sigan siendo nodos aparte, en
    // vez de fusionar todo en un contentDescription que los tapaba.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(dimens.iconLg)
                .clip(RoundedCornerShape(8.dp))
                .background(storeSoftColor(local.local)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Store,
                contentDescription = null,
                tint = storeColor(local.local),
                modifier = Modifier.size(14.dp * rs())
            )
        }

        Spacer(modifier = Modifier.width(10.dp * rs()))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = local.local.ifBlank { stringResource(R.string.sin_numero) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val marcasCount = remember(local) { local.clientes.distinctBy { it.nombre }.size }
            if (local.codigo.isNotBlank() || marcasCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (local.codigo.isNotBlank()) {
                        CodigoChip(codigo = local.codigo)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    BrandCountChip(count = marcasCount)
                }
            }
            // Días en que se visita el local dentro de la ruta actual
            // (unión de los días de sus marcas; vacío si no hay datos).
            if (dias.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = diasTexto,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            matched.forEach { cliente ->
                MatchedBrandLine(
                    cliente = cliente,
                    daysLabel = diasLabel(local.marcasDias[cliente.nombre].orEmpty()),
                    query = searchQuery,
                    onBrandSearch = onBrandSearch,
                )
            }
            if (hiddenBrands > 0) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = pluralStringResource(
                        R.plurals.locales_mas_marcas,
                        hiddenBrands,
                        hiddenBrands,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (local.direccion.isNotBlank() || local.comuna.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                val addressPress = rememberPressInteractionSource()
                val addressText = buildString {
                    if (local.direccion.isNotBlank()) append(local.direccion)
                    if (local.comunaVisible.isNotBlank()) {
                        if (isNotEmpty()) append(", ")
                        append(local.comunaVisible)
                    }
                }
                val abrirMapsCd = stringResource(R.string.abrir_maps_cd, addressText)
                val copiarDireccionCd = stringResource(R.string.copiar_direccion_cd)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        // La dirección es dato: superficie neutra con el
                        // icono en índigo, no una superficie lavanda.
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .heightIn(min = 48.dp)
                        .pressScale(addressPress)
                        .combinedClickable(
                            interactionSource = addressPress,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClickLabel = abrirMapsCd,
                            onLongClickLabel = stringResource(R.string.compartir_copiar_direccion),
                            onLongClick = {
                                copyAddressToClipboard(context, local)
                                onCopyAddress()
                            },
                            onClick = { onAddressClick(local.direccionParaMapas) },
                        )
                        .semantics {
                            contentDescription = abrirMapsCd
                        }
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = addressText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            copyAddressToClipboard(context, local)
                            onCopyAddress()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .semantics { contentDescription = copiarDireccionCd },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Afordancia de que la tarjeta abre el detalle (decorativa).
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(dimens.iconSm),
        )
    }
}

/** Chip pequeño con el conteo de marcas distintas del local. Se muestra en la
 * fila del código (o de los días) sin agrandar la tarjeta ni tapar la dirección. */
@Composable
private fun BrandCountChip(count: Int) {
    val text = when {
        count == 0 -> stringResource(R.string.local_sin_marcas)
        else -> pluralStringResource(R.plurals.local_marca_count, count, count)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Category,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
