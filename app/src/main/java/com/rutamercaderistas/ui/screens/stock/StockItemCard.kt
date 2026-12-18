package com.rutamercaderistas.ui.screens.stock

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.data.stock.StockItem
import com.rutamercaderistas.data.stock.CoberturaTipo
import com.rutamercaderistas.data.stock.EstadoTipo
import com.rutamercaderistas.data.stock.ValidacionNegativo
import com.rutamercaderistas.data.stock.validacionNegativo
import com.rutamercaderistas.data.stock.coberturaDe
import com.rutamercaderistas.data.stock.estadoDe
import com.rutamercaderistas.ui.theme.AccentGreenSoft
import com.rutamercaderistas.ui.theme.NegativosBlack
import com.rutamercaderistas.ui.theme.NegativosNeon
import com.rutamercaderistas.ui.theme.AccentGreenText
import com.rutamercaderistas.ui.theme.UrgencyOrangeSoft
import com.rutamercaderistas.ui.theme.UrgencyOrangeText
import com.rutamercaderistas.ui.theme.DownloadNeonViolet
import com.rutamercaderistas.ui.theme.DownloadNeonGlow
import com.rutamercaderistas.ui.theme.DownloadNeonIconEdge
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.metricValue
import com.rutamercaderistas.ui.theme.metricLabel
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled

@Composable
internal fun StockItemCard(
    item: StockItem,
    mostrarLocal: Boolean,
    mostrarSinOsa: Boolean,
    fraccion: Float,
    onItemClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dimens = LocalAppDimens.current
    val estado = estadoDe(item)
    val transito = item.transitUnits ?: 0.0
    val validacion = validacionNegativo(item)
    val descripcion = remember(item, mostrarLocal, mostrarSinOsa) {
        buildString {
            append(item.product)
            append(", ").append(item.brand)
            append(", SKU ").append(item.sku)
            append(", ").append(item.stockLabel).append(" unidades")
            append(", ").append(estado.texto.lowercase())
            item.coberturaDias?.let { append(", cobertura ").append(it.toInt()).append(" días") }
            when (validacion) {
                ValidacionNegativo.CONTRADICE ->
                    append(", OSA dice que sí está en góndola: verificar el stock")
                ValidacionNegativo.CONFIRMADO -> append(", OSA confirma que no está en góndola")
                ValidacionNegativo.SIN_DATO -> if (mostrarSinOsa) append(", sin respuesta OSA")
            }
            if (mostrarLocal) append(", ").append(item.storeName)
            if (transito > 0.0) append(", tránsito ").append(item.transitLabel)
        }
    }

    Card(
        onClick = onItemClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        colors = CardDefaults.cardColors(containerColor = fondoTarjeta(estado)),
    ) {
        Column {
        Column(
            modifier = Modifier.padding(dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = item.product,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = item.stockLabel,
                        style = MaterialTheme.metricValue,
                        fontWeight = FontWeight.SemiBold,
                        color = when (estado) {
                            EstadoTipo.Quiebre -> MaterialTheme.colorScheme.error
                            EstadoTipo.Negativo -> NegativosBlack
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                    )
                    Text(
                        text = "unid.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // El chip de estado solo aparece cuando hay algo que marcar.
                if (estado != EstadoTipo.Disponible) {
                    BadgeEstado(estado)
                    Spacer(Modifier.width(6.dp))
                }
                if (item.coberturaDias != null) {
                    BadgeCobertura(item)
                    Spacer(Modifier.width(6.dp))
                }
                if (item.stockUnits < 0.0 && (item.osa != null || mostrarSinOsa)) {
                    BadgeOsa(item, mostrarSinOsa)
                    Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = buildString {
                        append("SKU ").append(item.sku)
                        if (transito > 0.0) {
                            append(" · tránsito ").append(item.transitLabel)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (transito > 0.0) {
                    Icon(
                        imageVector = Icons.Outlined.LocalShipping,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (validacion == ValidacionNegativo.CONTRADICE) {
                Text(
                    text = "OSA dice que está exhibido: el stock del portal puede no estar actualizado.",
                    style = MaterialTheme.typography.labelSmall,
                    color = UrgencyOrangeText,
                )
            }
        }
            // Barra pegada al borde inferior, con el estado como etiqueta.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = estado.texto,
                    style = MaterialTheme.metricLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 56.dp),
                )
                Spacer(Modifier.width(dimens.spacingXs))
                LinearProgressIndicator(
                    progress = { fraccion },
                    // Decorativa: el porcentaje no le dice nada al usuario y TalkBack
                    // lo anunciaría como "3 por ciento" al final de cada producto.
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clearAndSetSemantics { },
                    color = colorDe(estado),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            }
        }
    }
}

@Composable
private fun fondoTarjeta(estado: EstadoTipo): Color = when (estado) {
    // Roles del tema, no colores fijos: si cambia el esquema, acompañan.
    EstadoTipo.Negativo -> NegativosBlack.copy(alpha = 0.06f)
    EstadoTipo.Quiebre -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
    EstadoTipo.Bajo -> UrgencyOrangeSoft.copy(alpha = 0.7f)
    EstadoTipo.Disponible -> MaterialTheme.colorScheme.surfaceContainerLowest
}

@Composable
private fun colorDe(estado: EstadoTipo): Color = when (estado) {
    EstadoTipo.Negativo -> NegativosBlack
    EstadoTipo.Quiebre -> MaterialTheme.colorScheme.error
    EstadoTipo.Bajo -> UrgencyOrangeText
    EstadoTipo.Disponible -> AccentGreenText
}

@Composable
private fun fondoDe(estado: EstadoTipo): Color = when (estado) {
    EstadoTipo.Negativo -> NegativosNeon
    EstadoTipo.Quiebre -> MaterialTheme.colorScheme.errorContainer
    EstadoTipo.Bajo -> UrgencyOrangeSoft
    EstadoTipo.Disponible -> AccentGreenSoft
}

@Composable
private fun BadgeEstado(estado: EstadoTipo) {
    Surface(color = fondoDe(estado), contentColor = colorDe(estado), shape = RoundedCornerShape(6.dp)) {
        Text(
            text = estado.texto,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/**
 * OSA sólo se pinta en negativos: es la evidencia de góndola que permite
 * decidir si el negativo del portal es real o un stock desactualizado.
 */
@Composable
private fun BadgeOsa(item: StockItem, mostrarSinDato: Boolean) {
    val osa = item.osa
    val validacion = validacionNegativo(item)
    if (validacion == ValidacionNegativo.SIN_DATO && !mostrarSinDato) return
    val fondo = when (validacion) {
        ValidacionNegativo.CONTRADICE -> UrgencyOrangeSoft
        ValidacionNegativo.CONFIRMADO,
        ValidacionNegativo.SIN_DATO,
        -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val color = when (validacion) {
        ValidacionNegativo.CONTRADICE -> UrgencyOrangeText
        ValidacionNegativo.CONFIRMADO,
        ValidacionNegativo.SIN_DATO,
        -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val texto = when {
        osa == null -> "Sin OSA"
        osa.estaEnGondola -> "OSA: sí está"
        else -> "OSA: no está"
    }
    Surface(color = fondo, contentColor = color, shape = RoundedCornerShape(6.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (validacion == ValidacionNegativo.CONTRADICE) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(text = texto, style = MaterialTheme.typography.labelSmall)
            if (osa != null && osa.fecha.isNotBlank()) {
                Text(
                    text = " · " + fechaOsaCorta(osa.fecha),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun BadgeCobertura(item: StockItem) {
    val tipo = coberturaDe(item)
    val fondo = when (tipo) {
        CoberturaTipo.Critico -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
        CoberturaTipo.Bajo -> UrgencyOrangeSoft
        CoberturaTipo.Sano -> AccentGreenSoft
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val color = when (tipo) {
        CoberturaTipo.Critico -> MaterialTheme.colorScheme.error
        CoberturaTipo.Bajo -> UrgencyOrangeText
        CoberturaTipo.Sano -> AccentGreenText
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val dias = item.coberturaDias?.toInt() ?: 0
    Surface(color = fondo, contentColor = color, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = dias.toString() + " d/vent",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun CabeceraSeccion(
    titulo: String,
    detalle: String,
    fecha: String?,
    modifier: Modifier = Modifier,
) {
    val dimens = LocalAppDimens.current
    val reducirMovimiento = LocalReducedMotionEnabled.current

    // Animación de pulso para el halo fluorescente (fuera de remember, al nivel del composable)
    val transicion = rememberInfiniteTransition(label = "marcaPulso")
    val pulso by transicion.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "alfaPulso",
    )

    // En movimiento reducido, congelar el pulso en 1f
    val pulsoVisible = if (reducirMovimiento) 1f else pulso

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = dimens.spacingSm, bottom = dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Cápsula morada fluorescente para el nombre de la marca
        Box(
            modifier = Modifier
                .padding(end = dimens.spacingMd)
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(999.dp),
                    clip = false,
                    ambientColor = DownloadNeonGlow.copy(alpha = pulsoVisible * 0.35f),
                    spotColor = DownloadNeonGlow.copy(alpha = pulsoVisible * 0.5f),
                )
                .background(
                    Brush.linearGradient(
                        colors = listOf(DownloadNeonViolet.copy(alpha = 0.9f), DownloadNeonViolet),
                        start = Offset(pulsoVisible * 0.5f, 0f),
                        end = Offset(1f - pulsoVisible * 0.5f, 0f),
                    ),
                    shape = RoundedCornerShape(999.dp),
                )
                .border(1.5.dp, DownloadNeonIconEdge, RoundedCornerShape(999.dp))
                .padding(horizontal = dimens.spacingMd, vertical = dimens.spacingXs),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .semantics { heading() }
                    .padding(horizontal = 4.dp),
            )
        }
        // Detalle y fecha
        Text(
            text = if (fecha != null) detalle + " · datos al " + fecha else detalle,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

// ── Estados ────────────────────────────────────────────────────────
