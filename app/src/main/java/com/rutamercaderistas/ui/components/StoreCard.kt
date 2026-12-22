package com.rutamercaderistas.ui.components

import com.rutamercaderistas.util.direccionParaMapas
import com.rutamercaderistas.util.comunaVisible
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import com.rutamercaderistas.BuildConfig
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import com.rutamercaderistas.R
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.domain.model.ClienteInfo
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource
import com.rutamercaderistas.ui.theme.rs
import com.rutamercaderistas.ui.theme.storeColor
import com.rutamercaderistas.ui.theme.storeSoftColor
import com.rutamercaderistas.ui.theme.MotionSprings

@Composable
fun StoreCard(
    local: LocalDelDia,
    marcaResaltada: String?,
    onBrandClick: (String) -> Unit,
    onAddressClick: (String) -> Unit,
    onShareLocal: (String) -> Unit = {},
    onCopyAddress: () -> Unit = {},
    index: Int = 0,
    modifier: Modifier = Modifier
) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    val cardPadding = if (dimens.isCompact) dimens.spacingMd else dimens.spacingLg
    val copyAddressLabel = stringResource(R.string.compartir_copiar_direccion)
    // Si el local no trae dirección, el pill muestra la comuna: la etiqueta
    // accesible debe nombrar lo mismo que se ve.
    val openMapsLabel = stringResource(
        R.string.abrir_maps_cd,
        local.direccion.ifBlank { local.comuna },
    )
    // Solo las primeras 8 tarjetas entran escalonadas; las demás nacen visibles
    // (antes cada tarjeta nueva al hacer scroll esperaba 320 ms en blanco).
    var visible by remember { mutableStateOf(index >= 8) }
    val reducedMotion = LocalReducedMotionEnabled.current
    val animAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reducedMotion) tween(150) else MotionSprings.default(),
        label = "storeCardAlpha",
    )
    val animOffsetY by animateDpAsState(
        targetValue = if (visible) 0.dp else 12.dp,
        animationSpec = if (reducedMotion) tween(150) else MotionSprings.default(),
        label = "storeCardOffset",
    )

    // El código vive en su propio chip junto al nombre; aquí solo van
    // rutero · cadena · formato para no duplicarlo.
    val identity = listOf(local.rutero, local.cadena, local.formato)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" · ")

    if (!visible) {
        LaunchedEffect(Unit) {
            if (!reducedMotion) delay(index * 40L)
            visible = true
        }
    }

    val expandedState = rememberSaveable(local.codigo, local.local) { mutableStateOf(false) }
    var expanded by expandedState

    val density = LocalDensity.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = animAlpha
                translationY = animOffsetY.value * density.density
            }
            // Solo táctil: TalkBack despliega desde la fila de marcas. Los hijos
            // clickeables (dirección, compartir) consumen su propio toque.
            .pointerInput(expandedState) {
                detectTapGestures { expandedState.value = !expandedState.value }
            },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = cardPadding, vertical = dimens.spacingMd)
        ) {
            // ── Header row ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(dimens.iconXl)
                        .clip(MaterialTheme.shapes.medium)
                        .background(storeSoftColor(local.local)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Store,
                        contentDescription = null,
                        tint = storeColor(local.local),
                        modifier = Modifier.size(dimens.iconSm)
                    )
                }

                Spacer(modifier = Modifier.width(dimens.spacingMd))

                Column(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = local.local.ifBlank { stringResource(R.string.sin_numero) },
                                style = if (dimens.isCompact) {
                                    MaterialTheme.typography.titleMedium
                                } else {
                                    MaterialTheme.typography.titleLarge
                                },
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .semantics { heading() },
                            )
                            if (local.codigo.isNotBlank()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                CodigoChip(codigo = local.codigo)
                            }
                        }

                        if (identity.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = identity,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (local.direccion.isNotBlank() || local.comuna.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))

                        // Botón-pill de dirección: tap abre Maps, long-press copia
                        // al portapapeles con toast. Mismo alto.
                        val addressPress = rememberPressInteractionSource()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                // Dirección = dato: neutro + icono índigo.
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .pressScale(addressPress)
                                .combinedClickable(
                                    interactionSource = addressPress,
                                    indication = LocalIndication.current,
                                    role = androidx.compose.ui.semantics.Role.Button,
                                    onClickLabel = openMapsLabel,
                                    onLongClickLabel = copyAddressLabel,
                                    onLongClick = {
                                        val addressText = buildString {
                                            append(local.direccion)
                                            if (local.comunaVisible.isNotBlank()) append(", ${local.comunaVisible}")
                                        }
                                        val cm = context.getSystemService(
                                            android.content.ClipboardManager::class.java
                                        )
                                        cm?.setPrimaryClip(
                                            android.content.ClipData.newPlainText(
                                                "Dirección",
                                                addressText,
                                            )
                                        )
                                        // La confirmación visual la dibuja el
                                        // DropletToast del padre (misma funcionalidad).
                                        onCopyAddress()
                                    },
                                    onClick = { onAddressClick(local.direccionParaMapas) },
                                )
                                .semantics {
                                    contentDescription = openMapsLabel
                                }
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (local.direccion.isNotBlank()) {
                                    Text(
                                        text = local.direccion,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (local.comunaVisible.isNotBlank()) {
                                    Text(
                                        text = local.comunaVisible,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(dimens.spacingSm))

                val shareContext = LocalContext.current
                val shareMarcasLabel = stringResource(R.string.share_marcas_count, local.totalClientes)
                var showShareSheet by remember { mutableStateOf(false) }
                val sharePress = rememberPressInteractionSource()
                Box(
                    modifier = Modifier
                        .size(dimens.touchMin)
                        .clip(CircleShape)
                        .pressScale(sharePress)
                        .clickable(
                            interactionSource = sharePress,
                            indication = LocalIndication.current,
                            onClick = { showShareSheet = true },
                            role = androidx.compose.ui.semantics.Role.Button,
                        )
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.compartir),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(dimens.iconSm),
                    )
                }
                if (showShareSheet) {
                    ShareSelectorSheet(
                        visible = true,
                        onDismiss = { showShareSheet = false },
                        onShare = { includeMaps ->
                            onShareLocal(
                                buildStoreShareText(
                                    local = local,
                                    marcasLabel = shareMarcasLabel,
                                    includeMapsLink = includeMaps,
                                ),
                            )
                        },
                    )
                }
            }

            // ── Divider ──
            Spacer(modifier = Modifier.height(10.dp * rs()))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            // ── Fila de marcas (acordeón) ──
            val prioritarias = local.clientes.count { it.esPrioritaria }
            val marcasTexto = pluralStringResource(
                R.plurals.marcas_count, local.totalClientes, local.totalClientes,
            )
            val prioritariasTexto = pluralStringResource(
                R.plurals.storecard_prioritarias, prioritarias, prioritarias,
            )
            val accion = stringResource(
                if (expanded) R.string.storecard_ocultar else R.string.storecard_ver,
            )
            val estado = stringResource(
                if (expanded) R.string.storecard_desplegado else R.string.storecard_contraido,
            )
            val giroFlecha by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = if (reducedMotion) snap() else tween(250),
                label = "storeCardArrow",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(
                        onClickLabel = accion,
                        role = androidx.compose.ui.semantics.Role.Button,
                    ) { expanded = !expanded }
                    .semantics {
                        contentDescription = if (prioritarias > 0) {
                            "$marcasTexto, $prioritariasTexto"
                        } else {
                            marcasTexto
                        }
                        stateDescription = estado
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = marcasTexto,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (prioritarias > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "$prioritarias",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = accion,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .size(dimens.iconSm)
                        .graphicsLayer { rotationZ = giroFlecha },
                )
            }

            // ── Brands ──
            AnimatedVisibility(
                visible = expanded,
                enter = if (reducedMotion) {
                    EnterTransition.None
                } else {
                    expandVertically(tween(250)) + fadeIn(tween(250))
                },
                exit = if (reducedMotion) {
                    ExitTransition.None
                } else {
                    shrinkVertically(tween(250)) + fadeOut(tween(250))
                },
            ) {
                Column {
                    local.clientes.forEach { cliente ->
                        BrandItem(
                            cliente = cliente,
                            isHighlighted = marcaResaltada != null &&
                                cliente.nombre.equals(marcaResaltada, ignoreCase = true),
                            onClick = { onBrandClick(cliente.nombre) }
                        )
                        Spacer(modifier = Modifier.height(4.dp * rs()))
                    }
                }
            }
        }
    }
}

// ── Compartir ──────────────────────────────────────────────────

private fun buildStoreShareText(
    local: LocalDelDia,
    marcasLabel: String,
    includeMapsLink: Boolean = true,
): String {
    return buildString {
        appendLine("*\uD83C\uDFEA ${local.local.ifBlank { "S/N" }}*")
        if (local.direccion.isNotBlank()) appendLine("\uD83D\uDCCD ${local.direccion}")
        if (local.comuna.isNotBlank()) appendLine("\uD83C\uDFD9\uFE0F ${local.comuna}")
        if (includeMapsLink && local.direccion.isNotBlank()) {
            val mapsLink = "https://www.google.com/maps/search/?api=1&query=${local.direccionParaMapas.replace(" ", "+")}"
            appendLine(mapsLink)
        }
        appendLine()
        if (local.clientes.isNotEmpty()) {
            appendLine("*${marcasLabel}*")
            local.clientes.forEach { c ->
                appendLine("  \u2022 ${c.nombre}")
            }
        }
    }
}

// ── Preview ────────────────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun StoreCardPreview() {
    if (BuildConfig.DEBUG) {
        StoreCardPreviewContent()
    }
}

@Composable
private fun StoreCardPreviewContent() {
    com.rutamercaderistas.ui.theme.MercaderistasTheme {
        StoreCard(
            local = LocalDelDia(
                codigo = "001",
                local = "Local de prueba",
                direccion = "Av. Siempre Viva 123",
                cadena = "Jumbo",
                formato = "",
                region = "",
                comuna = "Santiago",
                clientes = listOf(
                    ClienteInfo("Marca A", true, 3),
                    ClienteInfo("Marca B", false, 0),
                ),
            ),
            marcaResaltada = null,
            onBrandClick = {},
            onAddressClick = {},
        )
    }
}
