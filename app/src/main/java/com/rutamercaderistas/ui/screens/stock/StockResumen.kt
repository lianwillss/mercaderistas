package com.rutamercaderistas.ui.screens.stock

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.data.stock.StockFilters
import com.rutamercaderistas.data.stock.StockResult
import com.rutamercaderistas.data.stock.StockSort
import com.rutamercaderistas.data.stock.StockSource
import com.rutamercaderistas.data.stock.CoberturaTipo
import com.rutamercaderistas.data.stock.EstadoTipo
import com.rutamercaderistas.data.stock.ValidacionNegativo
import com.rutamercaderistas.data.stock.limpiar
import com.rutamercaderistas.data.stock.activos
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppButtonVariant
import com.rutamercaderistas.ui.components.AppFilterChip
import com.rutamercaderistas.ui.theme.AccentGreenSoft
import com.rutamercaderistas.ui.theme.NegativosBlack
import com.rutamercaderistas.ui.theme.NegativosNeon
import com.rutamercaderistas.ui.theme.QuiebreOrangeEnd
import com.rutamercaderistas.ui.theme.QuiebreOrangeStart
import com.rutamercaderistas.ui.theme.QuiebreYellow
import com.rutamercaderistas.ui.theme.AccentGreenText
import com.rutamercaderistas.ui.theme.UrgencyOrangeSoft
import com.rutamercaderistas.ui.theme.UrgencyOrangeText
import com.rutamercaderistas.ui.theme.metricValueCompact
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled

@Composable
internal fun ResumenEstados(
    result: StockResult,
    filtros: StockFilters,
    enCobertura: Boolean,
    osaEnCurso: Boolean,
    onSeccion: (Boolean) -> Unit,
    onSelectEstado: (EstadoTipo?) -> Unit,
    onToggleNegativos: () -> Unit,
    onSelectValidacion: (ValidacionNegativo?) -> Unit,
    onSelectCobertura: (CoberturaTipo?) -> Unit,
) {
    SegmentoResumen(enCobertura = enCobertura, onSeccion = onSeccion)
    if (!enCobertura) {
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TarjetaQuiebres(
                valor = result.conteoQuiebre,
                seleccionada = filtros.estado == EstadoTipo.Quiebre,
                onClick = {
                    onSelectEstado(
                        if (filtros.estado == EstadoTipo.Quiebre) null else EstadoTipo.Quiebre,
                    )
                },
                modifier = Modifier.weight(1f),
            )
            TarjetaNegativos(
                valor = result.conteoNegativos,
                seleccionada = filtros.soloNegativos,
                onClick = onToggleNegativos,
                modifier = Modifier.weight(1f),
            )
            TarjetaEstado(
                etiqueta = "Disponible",
                valor = result.conteoDisponible,
                fondo = AccentGreenSoft,
                color = AccentGreenText,
                seleccionada = filtros.estado == EstadoTipo.Disponible,
                onClick = {
                    onSelectEstado(
                        if (filtros.estado == EstadoTipo.Disponible) null else EstadoTipo.Disponible,
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }
        if (filtros.soloNegativos) {
            Spacer(Modifier.height(8.dp))
            CruzarOsa(
                result = result,
                filtros = filtros,
                osaEnCurso = osaEnCurso,
                onSelectValidacion = onSelectValidacion,
            )
        }
    } else {
        Row(
            modifier = Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Días de venta",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "<7 · 7-14 · 15-30 · 30+",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
        Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TarjetaCobertura(
                etiqueta = "Se agota",
                valor = result.conteoCritico,
                tipo = CoberturaTipo.Critico,
                seleccionada = filtros.cobertura == CoberturaTipo.Critico,
                onClick = { onSelectCobertura(if (filtros.cobertura == CoberturaTipo.Critico) null else CoberturaTipo.Critico) },
                modifier = Modifier.weight(1f),
            )
            TarjetaCobertura(
                etiqueta = "Justo",
                valor = result.conteoCoberturaBaja,
                tipo = CoberturaTipo.Bajo,
                seleccionada = filtros.cobertura == CoberturaTipo.Bajo,
                onClick = { onSelectCobertura(if (filtros.cobertura == CoberturaTipo.Bajo) null else CoberturaTipo.Bajo) },
                modifier = Modifier.weight(1f),
            )
            TarjetaCobertura(
                etiqueta = "Holgado",
                valor = result.conteoSano,
                tipo = CoberturaTipo.Sano,
                seleccionada = filtros.cobertura == CoberturaTipo.Sano,
                onClick = { onSelectCobertura(if (filtros.cobertura == CoberturaTipo.Sano) null else CoberturaTipo.Sano) },
                modifier = Modifier.weight(1f),
            )
            TarjetaCobertura(
                etiqueta = "Exceso",
                valor = result.conteoSobrestock,
                tipo = CoberturaTipo.Sobrestock,
                seleccionada = filtros.cobertura == CoberturaTipo.Sobrestock,
                onClick = { onSelectCobertura(if (filtros.cobertura == CoberturaTipo.Sobrestock) null else CoberturaTipo.Sobrestock) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Cruce de los negativos con la OSA de la última visita.
 *
 * Los chips sólo aparecen cuando el cruce terminó: antes "Sin OSA" mentiría.
 * Mientras corre se muestra una línea discreta; si no hay red, se avisa que
 * el cruce necesita conexión.
 */
@Composable
private fun CruzarOsa(
    result: StockResult,
    filtros: StockFilters,
    osaEnCurso: Boolean,
    onSelectValidacion: (ValidacionNegativo?) -> Unit,
) {
    when {
        osaEnCurso && !result.osaConsultada -> {
            Text(
                text = "Cruzando negativos con OSA…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        result.osaConsultada -> {
            // Los chips cuentan filas de negativos (lo que se ve en la lista);
            // "Todas" usa la suma de los tres cruces, no los SKU únicos.
            val totalFilas = result.conteoConfirmados +
                result.conteoContradicen + result.conteoSinOsa
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppFilterChip(
                    selected = filtros.validacion == null,
                    onClick = { onSelectValidacion(null) },
                    label = { Text("Todas · " + totalFilas) },
                )
                AppFilterChip(
                    selected = filtros.validacion == ValidacionNegativo.CONTRADICE,
                    onClick = {
                        onSelectValidacion(
                            if (filtros.validacion == ValidacionNegativo.CONTRADICE) {
                                null
                            } else {
                                ValidacionNegativo.CONTRADICE
                            },
                        )
                    },
                    label = { Text("Por verificar · " + result.conteoContradicen) },
                )
                AppFilterChip(
                    selected = filtros.validacion == ValidacionNegativo.CONFIRMADO,
                    onClick = {
                        onSelectValidacion(
                            if (filtros.validacion == ValidacionNegativo.CONFIRMADO) {
                                null
                            } else {
                                ValidacionNegativo.CONFIRMADO
                            },
                        )
                    },
                    label = { Text("Confirmados · " + result.conteoConfirmados) },
                )
                AppFilterChip(
                    selected = filtros.validacion == ValidacionNegativo.SIN_DATO,
                    onClick = {
                        onSelectValidacion(
                            if (filtros.validacion == ValidacionNegativo.SIN_DATO) {
                                null
                            } else {
                                ValidacionNegativo.SIN_DATO
                            },
                        )
                    },
                    label = { Text("Sin OSA · " + result.conteoSinOsa) },
                )
            }
            if (result.conteoContradicen > 0) {
                Text(
                    text = plural(
                        result.conteoContradicen,
                        "negativo",
                        "negativos",
                    ) + " con OSA sí: revisa el stock (puede estar desactualizado).",
                    style = MaterialTheme.typography.labelSmall,
                    color = UrgencyOrangeText,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        result.conteoNegativos > 0 -> {
            Text(
                text = if (result.source == StockSource.LIVE) {
                    "No se pudo consultar OSA; el stock del portal sigue igual."
                } else {
                    "OSA no disponible con datos guardados."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Quiebres: naranjo con borde amarillo que late. Con movimiento reducido queda fijo.
 */
@Composable
private fun TarjetaQuiebres(
    valor: Int,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducir = LocalReducedMotionEnabled.current
    val pulso = if (reducir) {
        0.5f
    } else {
        val transicion = rememberInfiniteTransition(label = "quiebres")
        transicion.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulsoQuiebres",
        ).value
    }
    val fondo = lerp(QuiebreOrangeStart, QuiebreOrangeEnd, pulso)
    val brillo = lerp(QuiebreYellow.copy(alpha = 0.45f), QuiebreYellow, pulso)
    Surface(
        onClick = onClick,
        color = fondo,
        contentColor = NegativosBlack,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (seleccionada) 2.5.dp else 1.dp, brillo),
        modifier = modifier.filtroSemantica("Quiebres", valor, seleccionada, onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = valor.toString(),
                    style = MaterialTheme.metricValueCompact,
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = QuiebreYellow,
                    modifier = Modifier.size(14.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Quiebres",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (seleccionada) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = NegativosBlack,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

/**
 * Negativos: negro con borde neón que parpadea. Con movimiento reducido queda fijo.
 */
@Composable
private fun TarjetaNegativos(
    valor: Int,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducir = LocalReducedMotionEnabled.current
    val pulso = if (reducir) {
        0.5f
    } else {
        val transicion = rememberInfiniteTransition(label = "negativos")
        transicion.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulsoNegativos",
        ).value
    }
    val borde = lerp(NegativosNeon.copy(alpha = 0.35f), NegativosNeon, pulso)
    Surface(
        onClick = onClick,
        color = NegativosBlack,
        contentColor = NegativosNeon,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (seleccionada) 2.5.dp else 1.dp, borde),
        modifier = modifier.filtroSemantica("Negativos", valor, seleccionada, onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = valor.toString(),
                    style = MaterialTheme.metricValueCompact,
                )
                Spacer(Modifier.weight(1f))
                if (seleccionada) PuntoActivo()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Negativos",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (seleccionada) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = NegativosNeon,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentoResumen(
    enCobertura: Boolean,
    onSeccion: (Boolean) -> Unit,
) {
    Row(
        // Grupo de pestañas: TalkBack anuncia "1 de 2" y cuál está activa.
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(false to "Estado", true to "Cobertura").forEach { (esCobertura, etiqueta) ->
            val activo = esCobertura == enCobertura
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
                    if (activo) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .selectable(
                        selected = activo,
                        role = Role.Tab,
                        onClick = { if (!activo) onSeccion(esCobertura) },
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

@Composable
private fun TarjetaCobertura(
    etiqueta: String,
    valor: Int,
    tipo: CoberturaTipo,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
    TarjetaEstado(
        etiqueta = etiqueta,
        valor = valor,
        fondo = fondo,
        color = color,
        seleccionada = seleccionada,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun TarjetaEstado(
    etiqueta: String,
    valor: Int,
    fondo: Color,
    color: Color,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = fondo,
        contentColor = color,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (seleccionada) 2.5.dp else 1.dp, color.copy(alpha = if (seleccionada) 1f else 0.35f)),
        modifier = modifier.filtroSemantica(etiqueta, valor, seleccionada, onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = valor.toString(),
                    style = MaterialTheme.metricValueCompact,
                )
                Spacer(Modifier.weight(1f))
                if (seleccionada) PuntoActivo()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = etiqueta,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (seleccionada) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun BarraHerramientas(
    filtros: StockFilters,
    onFilter: ((StockFilters) -> StockFilters) -> Unit,
    onLimpiar: () -> Unit,
    onCompartir: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StockDropdown(
            label = "Ordenar",
            value = filtros.orden.label,
            vacio = filtros.orden.label,
            opciones = StockSort.entries.map { it.label },
            onSelect = { etiqueta ->
                val orden = StockSort.entries.firstOrNull { it.label == etiqueta }
                    ?: return@StockDropdown
                onFilter { it.copy(orden = orden) }
            },
            compacto = true,
        )
        Spacer(Modifier.weight(1f))
        // Limpiar sólo aparece cuando hay algo que limpiar.
        if (filtros.activos > 0) {
            AppButton(
                text = "Limpiar",
                onClick = onLimpiar,
                variant = AppButtonVariant.Text,
            )
        }
        AppButton(
            text = "Compartir",
            onClick = onCompartir,
            variant = AppButtonVariant.Text,
            icon = Icons.Outlined.Share,
        )
    }
}

// ── Tarjeta de producto ────────────────────────────────────────────
