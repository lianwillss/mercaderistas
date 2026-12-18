package com.rutamercaderistas.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.BuildConfig
import com.rutamercaderistas.domain.model.DiaSemana
import com.rutamercaderistas.ui.theme.AccentGreen
import com.rutamercaderistas.ui.theme.AccentGreenText
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource
import java.time.DayOfWeek
import java.time.LocalDate

private fun diaDeHoy(): DiaSemana? {
    return when (LocalDate.now().dayOfWeek) {
        DayOfWeek.MONDAY -> DiaSemana.LUNES
        DayOfWeek.TUESDAY -> DiaSemana.MARTES
        DayOfWeek.WEDNESDAY -> DiaSemana.MIERCOLES
        DayOfWeek.THURSDAY -> DiaSemana.JUEVES
        DayOfWeek.FRIDAY -> DiaSemana.VIERNES
        DayOfWeek.SATURDAY -> DiaSemana.SABADO
        DayOfWeek.SUNDAY -> DiaSemana.DOMINGO
        else -> null
    }
}

private val CardShape = RoundedCornerShape(16.dp)

/**
 * Selector de días del rutero (mismo diseño que iOS): una tarjeta por día con
 * abreviatura, número del mes y cantidad de locales. El seleccionado va en
 * índigo; hoy lleva borde verde (o un punto si está seleccionado) y los días
 * ya pasados de la semana se atenúan.
 */
@Composable
fun DaySelector(
    days: List<DiaSemana>,
    dayNumbers: List<Int>,
    selectedIndex: Int,
    onDaySelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Locales por día (mismo orden que [days]); vacío oculta la cuenta. */
    counts: List<Int> = emptyList(),
) {
    val dimens = LocalAppDimens.current
    val hoy = diaDeHoy()
    // Ancla de encabezado para TalkBack: en compacto no hay título de día
    // aparte, así que el selector es el título de la sección.
    val selectedDay = days.getOrNull(selectedIndex)
    val selectedNumber = dayNumbers.getOrNull(selectedIndex)
    val dayTitle = selectedDay?.let { dia ->
        if (selectedNumber != null) "Día ${dia.nombreCompleto} $selectedNumber"
        else "Día ${dia.nombreCompleto}"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.spacingMd)
            .semantics {
                heading()
                if (dayTitle != null) contentDescription = dayTitle
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        days.forEachIndexed { index, dia ->
            DiaCard(
                dia = dia,
                numero = dayNumbers.getOrElse(index) { 0 },
                cantidad = counts.getOrNull(index),
                seleccionado = index == selectedIndex,
                esHoy = dia == hoy,
                pasado = hoy != null && dia.ordinal < hoy.ordinal,
                onClick = { onDaySelected(index) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DiaCard(
    dia: DiaSemana,
    numero: Int,
    cantidad: Int?,
    seleccionado: Boolean,
    esHoy: Boolean,
    pasado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = LocalAppDimens.current
    val interaction = rememberPressInteractionSource()
    val colorTexto = if (seleccionado) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurface
    val colorSecundario = if (seleccionado) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
        else MaterialTheme.colorScheme.onSurfaceVariant
    val descripcion = buildString {
        append("${dia.nombreCompleto} $numero")
        if (cantidad != null) append(", $cantidad locales")
        if (esHoy) append(", hoy")
    }

    Box(
        modifier = modifier
            .alpha(if (pasado && !seleccionado) 0.55f else 1f)
            .pressScale(interaction)
            .heightIn(min = 60.dp)
            .clip(CardShape)
            .background(
                if (seleccionado) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
            )
            .then(
                if (esHoy && !seleccionado) Modifier.border(2.dp, AccentGreenText, CardShape)
                else Modifier,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                contentDescription = descripcion
                selected = seleccionado
            }
            .padding(horizontal = 2.dp, vertical = dimens.spacingXs),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = dia.abreviacion,
                style = MaterialTheme.typography.labelMedium,
                color = colorTexto,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
            Text(
                text = numero.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = colorTexto,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
            )
            if (cantidad != null) {
                Text(
                    text = cantidad.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorSecundario,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (esHoy && seleccionado) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(AccentGreen),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun DaySelectorPreview() {
    if (BuildConfig.DEBUG) {
        com.rutamercaderistas.ui.theme.MercaderistasTheme {
            DaySelector(
                days = listOf(DiaSemana.LUNES, DiaSemana.MARTES, DiaSemana.MIERCOLES),
                dayNumbers = listOf(15, 16, 17),
                selectedIndex = 0,
                onDaySelected = {},
                counts = listOf(12, 9, 14),
            )
        }
    }
}
