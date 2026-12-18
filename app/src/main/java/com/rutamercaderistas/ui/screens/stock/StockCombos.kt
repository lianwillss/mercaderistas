package com.rutamercaderistas.ui.screens.stock

import androidx.compose.foundation.clickable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.data.stock.ConsultaStock
import com.rutamercaderistas.data.stock.search.StockSugerencia
import com.rutamercaderistas.data.stock.search.StockSeleccion
import com.rutamercaderistas.data.stock.search.sugerenciasStock
import com.rutamercaderistas.ui.components.HighlightedText

@Composable
internal fun StockCombo(
    label: String,
    texto: String,
    placeholder: String,
    opciones: List<StockSugerencia>,
    onTexto: (String) -> Unit,
    onElegir: (StockSugerencia) -> Unit,
    detalle: String? = null,
    recientes: List<StockSeleccion> = emptyList(),
    usos: Map<String, Int> = emptyMap(),
) {
    var expandido by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // Misma regla de coincidencia que la búsqueda (normal + compacta) y
    // ranking por relevancia: la opción más probable va primero y se ve
    // cuántas coincidencias hay en total. Con texto, el desempate por uso va
    // DESPUÉS de la relevancia, sin pisar exacto > prefijo > contiene > typo.
    val consultaTexto = texto.substringBefore("·")
    val consulta = ConsultaStock(consultaTexto)
    val sugerencias = remember(opciones, consulta.normal, consulta.compacto, usos) {
        sugerenciasStock(consultaTexto, opciones, usos = usos)
    }
    // Con el campo vacío se muestran primero las recientes y después el resto.
    // Las que ya no existen en el catálogo (ruta o local dado de baja) no se
    // muestran: no deben poder aplicarse.
    val recientesValidas = recientes.filter { reciente ->
        opciones.any { it.valor == reciente.valor }
    }
    val recientesMostradas = if (consulta.vacia) recientesValidas.take(5) else emptyList()
    // "El resto" no repite lo que ya aparece en "Recientes".
    val itemsMostradas = if (consulta.vacia) {
        val recientesValores = recientesMostradas.map { it.valor }.toSet()
        sugerencias.items.filterNot { it.valor in recientesValores }
    } else {
        sugerencias.items
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = texto,
            onValueChange = { nuevo ->
                onTexto(nuevo)
                expandido = true
            },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = true,
            supportingText = detalle?.let { nombre ->
                {
                    Text(
                        text = nombre,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (texto.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                onTexto("")
                                expandido = false
                            },
                            modifier = Modifier.semantics {
                                contentDescription = "Limpiar " + label
                            },
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = null)
                        }
                    }
                    IconButton(onClick = { expandido = !expandido }) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowDropDown,
                            contentDescription = if (expandido) {
                                "Ocultar opciones de " + label
                            } else {
                                "Mostrar opciones de " + label
                            },
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        // Sugerencias en línea: el foco sigue en el campo y el teclado no se cierra.
        if (expandido && (sugerencias.items.isNotEmpty() || recientesMostradas.isNotEmpty() || !consulta.vacia)) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 264.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    // Sección "Recientes": sólo con el campo vacío, antes del resto.
                    if (recientesMostradas.isNotEmpty()) {
                        Text(
                            text = "Recientes",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = 12.dp,
                                end = 12.dp,
                                top = 10.dp,
                            ),
                        )
                        recientesMostradas.forEach { reciente ->
                            val opcion = opciones.firstOrNull { it.valor == reciente.valor }
                                ?: StockSugerencia(valor = reciente.valor, etiqueta = reciente.valor)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(role = Role.Button) {
                                        onElegir(opcion)
                                        expandido = false
                                        focusManager.clearFocus()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .semantics(mergeDescendants = true) {},
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = opcion.etiqueta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                    if (!consulta.vacia && sugerencias.total > 0) {
                        Text(
                            text = plural(sugerencias.total, "coincidencia", "coincidencias"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = 12.dp,
                                end = 12.dp,
                                top = 10.dp,
                            ),
                        )
                    }
                    if (sugerencias.items.isEmpty()) {
                        Text(
                            text = "Sin coincidencias",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    itemsMostradas.forEach { opcion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) {
                                    onElegir(opcion)
                                    expandido = false
                                    focusManager.clearFocus()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .semantics(mergeDescendants = true) {},
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            HighlightedText(
                                text = opcion.etiqueta,
                                query = consultaTexto,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StockDropdown(
    label: String,
    value: String,
    vacio: String,
    opciones: List<String>,
    onSelect: (String) -> Unit,
    compacto: Boolean = false,
) {
    var expandido by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expandido = true },
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (compacto) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = if (compacto) value else label + ": " + value.ifBlank { vacio },
                    style = MaterialTheme.typography.labelMedium,
                )
                Icon(
                    Icons.Outlined.ArrowDropDown,
                    contentDescription = "Cambiar " + label,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expandido,
            onDismissRequest = { expandido = false },
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            opciones.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(opcion, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onSelect(opcion)
                        expandido = false
                    },
                )
            }
        }
    }
}

// ── Utilidades ─────────────────────────────────────────────────────
