package com.rutamercaderistas.ui.screens.stock

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.data.stock.ConsultaStock
import com.rutamercaderistas.data.stock.StockCatalog
import com.rutamercaderistas.data.stock.StockFilters
import com.rutamercaderistas.data.stock.StockLocal
import com.rutamercaderistas.data.stock.search.opcionesDeLocales
import com.rutamercaderistas.data.stock.search.opcionesDeMarcas
import com.rutamercaderistas.data.stock.search.opcionesDeRutas
import com.rutamercaderistas.data.stock.search.sugerenciasStock
import com.rutamercaderistas.data.stock.ValidacionNegativo
import com.rutamercaderistas.data.stock.limpiar
import com.rutamercaderistas.data.stock.marcasPara
import com.rutamercaderistas.data.stock.marcasParaSelector
import com.rutamercaderistas.data.stock.normalizarRuta
import com.rutamercaderistas.data.stock.normalizarStock
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppButtonVariant
import com.rutamercaderistas.ui.components.AppFilterChip
import com.rutamercaderistas.ui.components.ShimmerBlock
import com.rutamercaderistas.ui.theme.LocalAppDimens

internal data class SugerenciaVacia(
    val etiqueta: String,
    val onClick: () -> Unit,
)

/**
 * Estado vacío de Stock: explica el motivo real y, cuando el texto no
 * corresponde a ninguna opción, ofrece la sugerencia más parecida
 * ("¿Quisiste decir…?"). Antes todo terminaba en "Sin resultados / prueba con
 * otro local", aunque el local no existiera o la marca no estuviera en el
 * snapshot.
 */
@Composable
internal fun StockVacio(
    catalog: StockCatalog,
    filters: StockFilters,
    localElegido: StockLocal?,
    osaEnCurso: Boolean,
    fechaDescargado: String?,
    respuestaEnVivo: Boolean,
    eanNoEncontrado: String? = null,
    onFilter: ((StockFilters) -> StockFilters) -> Unit,
    onElegirLocal: (String) -> Unit,
    onElegirRuta: (String) -> Unit,
    onElegirMarca: (String) -> Unit,
    marcasVisibles: List<String> = emptyList(),
    onActualizar: () -> Unit,
) {
    val textoLocal = filters.local.trim()
    val textoMarca = filters.marca.trim()
    val textoRuta = filters.ruta.trim()
    val textoProducto = filters.sku.trim()

    val consultaLocal = ConsultaStock(textoLocal)
    val localesCoincidentes = if (textoLocal.length >= 2) {
        catalog.locales.count { consultaLocal.coincide(it.code + " " + it.name) }
    } else {
        0
    }
    // No es "no existe" si el texto coincide con varios locales (búsqueda por
    // cadena/nombre): ahí el vacío se explica por los filtros, no por el texto.
    val localParcial = localesCoincidentes > 0
    val localSinCoincidencia = localElegido == null && textoLocal.length >= 2 && !localParcial
    val marcasPosibles = if (textoMarca.length >= 2) {
        marcasParaSelector(catalog, textoRuta, marcasVisibles)
    } else {
        emptyList()
    }
    val marcaEnCatalogo = marcasPosibles.any {
        normalizarStock(it) == normalizarStock(textoMarca)
    }
    // "caso" es parcial de "CASO Y CIA": no es una marca fuera del catálogo.
    val marcaParcial = marcaEnCatalogo || marcasPosibles.any {
        ConsultaStock(textoMarca).coincide(it)
    }
    // Si respondió KPI One, la marca no se juzga contra el stock descargado,
    // que puede no traerla todavía.
    val marcaNoEncontrada = textoMarca.length >= 2 && !marcaEnCatalogo && !respuestaEnVivo
    val buscadaRuta = normalizarRuta(textoRuta)
    val rutaExiste = textoRuta.length >= 2 && catalog.rutas.any {
        val normalizada = normalizarRuta(it)
        normalizada == buscadaRuta ||
            (buscadaRuta.length >= 3 && normalizada.startsWith(buscadaRuta))
    }
    val sugerencias: List<SugerenciaVacia> = when {
        localSinCoincidencia -> sugerenciasStock(
            textoLocal,
            opcionesDeLocales(catalog.locales),
            3,
        ).items.map { sugerencia ->
            SugerenciaVacia(sugerencia.etiqueta) {
                onElegirLocal(sugerencia.valor)
            }
        }
        textoRuta.length >= 2 && !rutaExiste -> sugerenciasStock(
            textoRuta,
            opcionesDeRutas(catalog.rutas),
            3,
        ).items.map { sugerencia ->
            SugerenciaVacia(sugerencia.etiqueta) {
                onElegirRuta(sugerencia.valor)
            }
        }
        textoMarca.length >= 2 && !marcaEnCatalogo -> sugerenciasStock(
            textoMarca,
            opcionesDeMarcas(catalog.marcasPara(textoRuta)),
            3,
        ).items.map { sugerencia ->
            SugerenciaVacia(sugerencia.etiqueta) {
                onElegirMarca(sugerencia.valor)
            }
        }
        else -> emptyList()
    }

    val snapshot = fechaDescargado?.let { fechaCorta(it) }
    val marcaSoloSnapshot = textoMarca.length >= 2 && textoLocal.isEmpty() &&
        textoRuta.isEmpty() && textoProducto.length < 2
    val (titulo, detalle) = when {
        osaEnCurso && filters.validacion != null ->
            "Cruzando negativos con OSA…" to "Consultando la última visita de cada local."
        filters.validacion == ValidacionNegativo.CONTRADICE ->
            "Sin negativos por verificar" to "Ningún negativo coincide con OSA sí en este corte."
        filters.validacion == ValidacionNegativo.CONFIRMADO ->
            "Sin negativos confirmados" to "Ningún negativo está confirmado por OSA en este corte."
        filters.validacion == ValidacionNegativo.SIN_DATO ->
            "Sin negativos sin OSA" to "Todos los negativos de este corte tienen respuesta OSA."
        eanNoEncontrado != null ->
            "EAN no encontrado" to
                "«" + eanNoEncontrado + "» no está en el catálogo EAN. " +
                "Revisa el código o busca por nombre o SKU."
        localSinCoincidencia ->
            "No encontramos ese local" to
                "«" + filters.local + "» no coincide con ningún local del rutero. " +
                "Prueba con el código o con el nombre."
        textoRuta.length >= 2 && !rutaExiste ->
            "No encontramos esa ruta" to
                "«" + filters.ruta + "» no coincide con ninguna ruta del rutero."
        marcaNoEncontrada ->
            "Marca no encontrada" to
                "«" + filters.marca + "» no coincide con ninguna marca del stock descargado" +
                (if (snapshot != null) " (snapshot del " + snapshot + ")" else "") +
                ". Si es un error de tipeo, toca una sugerencia; si es una marca " +
                "nueva, actualiza el stock o ábrela con un local o ruta."
        filters.cobertura != null ->
            "Ningún producto en ese tramo" to
                "No hay productos en ese tramo de cobertura con los filtros actuales."
        filters.soloNegativos ->
            "Sin negativos" to "No hay stock negativo con estos filtros."
        filters.soloQuiebre ->
            "Sin quiebres" to "No hay productos en quiebre con estos filtros."
        filters.estado != null ->
            "Sin productos en estado «" + filters.estado.texto + "»" to
                "Ningún producto de esta búsqueda está en ese estado."
        textoProducto.length >= 2 ->
            "Sin resultados para «" + filters.sku + "»" to if (localElegido != null) {
                localElegido.label + ": no hay coincidencias con ese producto."
            } else {
                "Prueba con parte del nombre del producto o con el SKU."
            }
        localParcial && localElegido == null ->
            "Sin stock para «" + filters.local + "»" to
                "«" + filters.local + "» coincide con " +
                plural(localesCoincidentes, "local", "locales") +
                ", pero ninguno tiene filas con estos filtros."
        textoMarca.length >= 2 && (marcaParcial || respuestaEnVivo) ->
            "Sin stock para «" + filters.marca + "»" to when {
                localElegido != null ->
                    localElegido.label + ": no hay productos de esa marca."
                textoRuta.isNotEmpty() ->
                    "La marca no tiene filas en los locales de la ruta «" + filters.ruta + "»."
                snapshot != null ->
                    "No hay filas en el stock descargado (snapshot del " + snapshot + "). " +
                        "Puede estar desactualizado: actualízalo o combínala con un local o ruta."
                else -> "No hay filas con los filtros actuales."
            }
        localElegido != null ->
            "Sin stock para este local" to
                localElegido.label + ": todavía no hay stock cargado."
        else -> "Sin resultados" to
            "Prueba con otro local, otra ruta, otra marca u otro código."
    }

    val quitarFiltroEstado = filters.estado != null || filters.cobertura != null ||
        filters.soloNegativos || filters.soloQuiebre
    EstadoCard(
        icono = Icons.Outlined.Inventory2,
        titulo = titulo,
        detalle = detalle,
        sugerencias = sugerencias,
        accion = if (quitarFiltroEstado) "Quitar filtro de estado" else "Limpiar filtros",
        onAccion = {
            if (quitarFiltroEstado) {
                onFilter {
                    it.copy(
                        estado = null,
                        cobertura = null,
                        validacion = null,
                        soloQuiebre = false,
                        soloNegativos = false,
                    )
                }
            } else {
                onFilter { it.limpiar() }
            }
        },
        accionSecundaria = if (marcaSoloSnapshot || marcaNoEncontrada) {
            "Actualizar stock"
        } else {
            null
        },
        onAccionSecundaria = onActualizar,
    )
}

@Composable
internal fun EstadoCard(
    icono: androidx.compose.ui.graphics.vector.ImageVector,
    titulo: String,
    detalle: String,
    accion: String? = null,
    onAccion: (() -> Unit)? = null,
    sugerencias: List<SugerenciaVacia> = emptyList(),
    accionSecundaria: String? = null,
    onAccionSecundaria: (() -> Unit)? = null,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(LocalAppDimens.current.spacingLg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icono,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
            Text(titulo, style = MaterialTheme.typography.titleSmall)
            Text(
                text = detalle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sugerencias.isNotEmpty()) {
                Text(
                    text = "¿Quisiste decir…?",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sugerencias.forEach { sugerencia ->
                        AppFilterChip(
                            selected = false,
                            onClick = sugerencia.onClick,
                            label = {
                                Text(
                                    text = sugerencia.etiqueta,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
            if (accion != null && onAccion != null) {
                AppButton(
                    text = accion,
                    onClick = onAccion,
                    variant = AppButtonVariant.Text,
                )
            }
            if (accionSecundaria != null && onAccionSecundaria != null) {
                AppButton(
                    text = accionSecundaria,
                    onClick = onAccionSecundaria,
                    variant = AppButtonVariant.Text,
                )
            }
        }
    }
}

@Composable
internal fun SkeletonCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column {
            Column(
                modifier = Modifier.padding(LocalAppDimens.current.spacingMd),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ShimmerBlock(widthFraction = 0.7f)
                        ShimmerBlock(widthFraction = 0.45f)
                    }
                    Spacer(Modifier.width(12.dp))
                    ShimmerBlock(modifier = Modifier.width(52.dp))
                }
                ShimmerBlock(modifier = Modifier.width(120.dp))
            }
            ShimmerBlock(modifier = Modifier.fillMaxWidth().height(3.dp))
        }
    }
}

// ── Combos ─────────────────────────────────────────────────────────
