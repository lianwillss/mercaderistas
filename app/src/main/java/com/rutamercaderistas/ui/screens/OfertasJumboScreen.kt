package com.rutamercaderistas.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rutamercaderistas.R
import com.rutamercaderistas.data.jumbo.FiltroOfertas
import com.rutamercaderistas.data.jumbo.MarcasRutero
import com.rutamercaderistas.data.jumbo.OfertaJumbo
import com.rutamercaderistas.data.jumbo.OrdenOfertas
import com.rutamercaderistas.data.jumbo.PromoJumbo
import com.rutamercaderistas.data.ean.normalizeSearch
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppButtonVariant
import com.rutamercaderistas.ui.components.AppFilterChip
import com.rutamercaderistas.ui.components.DropletToast
import com.rutamercaderistas.ui.components.JumboImagen
import com.rutamercaderistas.ui.components.ScreenHeader
import com.rutamercaderistas.ui.theme.AccentBlueSoft
import com.rutamercaderistas.ui.theme.AccentBlueText
import com.rutamercaderistas.ui.theme.AccentGreenText
import com.rutamercaderistas.ui.theme.ComponentShapes
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.RedSoft
import com.rutamercaderistas.viewmodel.OfertasJumboUiState
import com.rutamercaderistas.viewmodel.OfertasJumboViewModel
import com.rutamercaderistas.viewmodel.textoCompartirOferta
import java.time.LocalDate
import java.util.Locale

/** Una descarga más vieja que esto se resalta en el resumen. */
private const val DESCARGA_VIEJA_MS = 24 * 3_600_000L

/** Ofertas de jumbo.cl de las marcas del rutero activo, con búsqueda, filtros, orden y menú por marca. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfertasJumboScreen(
    marcasRuta: List<String>,
    onBack: () -> Unit,
    viewModel: OfertasJumboViewModel = hiltViewModel(),
) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var toast by remember { mutableStateOf<String?>(null) }
    var verVinculos by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(marcasRuta) { viewModel.alAbrir(marcasRuta) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.alVolverAPrimerPlano() }

    // Con una descarga hecha, una sola vez se pide el permiso para avisar de ofertas nuevas (Android 13+).
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(ui.snapshot != null) {
        if (ui.snapshot != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED && viewModel.marcarPermisoPedido()
        ) {
            pedirPermiso.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
        ) {
            var menuOrden by remember { mutableStateOf(false) }
            ScreenHeader(
                title = "Ofertas Jumbo",
                onBack = onBack,
                trailingContent = {
                    if (ui.snapshot != null) {
                        Box {
                            IconButton(onClick = { menuOrden = true }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.Sort,
                                    contentDescription = "Ordenar: ${ui.filtros.orden.titulo}",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            DropdownMenu(expanded = menuOrden, onDismissRequest = { menuOrden = false }) {
                                OrdenOfertas.entries.forEach { o ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                o.titulo,
                                                style = if (o == ui.filtros.orden) MaterialTheme.typography.titleSmall
                                                else MaterialTheme.typography.bodyLarge,
                                            )
                                        },
                                        onClick = {
                                            menuOrden = false
                                            viewModel.onOrden(o)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = viewModel::actualizar, enabled = !ui.sincronizando) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = "Actualizar ofertas",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
            )

            if (ui.snapshot != null) {
                BuscadorOfertas(ui.filtros.consulta, viewModel::onConsulta)
                FiltrosFila(ui, viewModel)
            }
            ProgresoOfertas(ui)
            if (ui.hayMarcasNuevas && !ui.sincronizando) {
                Aviso(
                    "Tu ruta tiene marcas nuevas. Toca actualizar para buscarlas.",
                    AccentBlueText, AccentBlueSoft,
                )
            }
            if (ui.marcasDesactualizadas.isNotEmpty() && !ui.sincronizando) {
                val m = ui.marcasDesactualizadas
                Aviso(
                    "No se pudo actualizar ${m.take(3).joinToString(", ")}${if (m.size > 3) " y ${m.size - 3} más" else ""}: " +
                        "se muestran sus ofertas de la descarga anterior. Toca actualizar para reintentar.",
                    AccentBlueText, AccentBlueSoft,
                )
            }
            ui.error?.let { Aviso(it, MaterialTheme.colorScheme.error, RedSoft) }

            if (ui.snapshot != null) {
                ListaOfertas(
                    ui = ui,
                    onCopiar = { toast = it },
                    onQuitarFiltros = viewModel::limpiarFiltros,
                    onVincular = { verVinculos = true },
                    modifier = Modifier.weight(1f),
                )
            } else if (!ui.sincronizando) {
                SinDescarga(ui, onBuscar = viewModel::actualizar)
            }
        }
        DropletToast(message = toast, onTimeout = { toast = null })

        if (verVinculos) {
            VincularMarcasSheet(
                ui = ui,
                onDismiss = { verVinculos = false },
                onVincular = viewModel::vincular,
                onQuitar = viewModel::quitarVinculo,
                onActualizar = viewModel::actualizar,
            )
        }
    }
}

@Composable
private fun BuscadorOfertas(consulta: String, onConsulta: (String) -> Unit) {
    val dimens = LocalAppDimens.current
    TextField(
        value = consulta,
        onValueChange = onConsulta,
        placeholder = { Text("Marca, producto o SKU") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            if (consulta.isNotEmpty()) {
                IconButton(onClick = { onConsulta("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Limpiar búsqueda", modifier = Modifier.size(18.dp))
                }
            }
        },
        singleLine = true,
        shape = ComponentShapes.textField,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.spacingMd),
    )
}

@Composable
private fun FiltrosFila(ui: OfertasJumboUiState, vm: OfertasJumboViewModel) {
    val dimens = LocalAppDimens.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = dimens.spacingLg, vertical = dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ui.vista.marcasDisponibles.size > 1) {
            item(key = "marca") { MenuMarca(ui, vm) }
        }
        items(FiltroOfertas.entries, key = { it.name }) { f ->
            val n = ui.vista.conteoFiltros[f] ?: 0
            AppFilterChip(
                selected = ui.filtros.filtro == f,
                onClick = { vm.onFiltro(f) },
                label = { Text(if (f == FiltroOfertas.TODAS || n == 0) f.titulo else "${f.titulo} ($n)") },
            )
        }
    }
}

/** Menú de marca con cuántas ofertas tiene cada una; va primero en la fila de filtros. */
@Composable
private fun MenuMarca(ui: OfertasJumboUiState, vm: OfertasJumboViewModel) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        AppFilterChip(
            selected = ui.filtros.marca != null,
            onClick = { abierto = true },
            label = { Text(ui.filtros.marca ?: "Marcas", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            DropdownMenuItem(
                text = { Text("Todas las marcas") },
                onClick = {
                    abierto = false
                    vm.onMarca(null)
                },
            )
            ui.vista.marcasDisponibles.forEach { (nombre, cantidad) ->
                DropdownMenuItem(
                    text = { Text("$nombre ($cantidad)") },
                    onClick = {
                        abierto = false
                        vm.onMarca(nombre)
                    },
                )
            }
        }
    }
}

@Composable
private fun ProgresoOfertas(ui: OfertasJumboUiState) {
    val dimens = LocalAppDimens.current
    val p = ui.progreso
    if (p != null) {
        val (listas, total) = p
        LinearProgressIndicator(
            progress = { listas.toFloat() / maxOf(total, 1) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.spacingLg),
        )
        Text(
            "Buscando marca ${minOf(listas + 1, total)} de $total",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = dimens.spacingLg, vertical = dimens.spacingXs),
        )
    } else if (ui.sincronizando) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Aviso(texto: String, color: Color, fondo: Color) {
    val dimens = LocalAppDimens.current
    Text(
        text = texto,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier
            .padding(horizontal = dimens.spacingLg, vertical = dimens.spacingXs)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(fondo)
            .padding(dimens.spacingMd),
    )
}

@Composable
private fun SinDescarga(ui: OfertasJumboUiState, onBuscar: () -> Unit) {
    val dimens = LocalAppDimens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(dimens.spacingXxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Outlined.LocalOffer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(dimens.iconXxl),
        )
        Text(
            "Aún no hay ofertas descargadas",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = dimens.spacingMd),
        )
        Text(
            if (ui.marcasRuta.isEmpty()) "Carga primero el rutero para saber qué marcas buscar."
            else "Busca en jumbo.cl las ofertas de las ${ui.marcasRuta.size} marcas de tu ruta.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = dimens.spacingSm),
        )
        AppButton(text = "Buscar ofertas", onClick = onBuscar, enabled = ui.marcasRuta.isNotEmpty())
    }
}

@Composable
private fun ListaOfertas(
    ui: OfertasJumboUiState,
    onCopiar: (String) -> Unit,
    onQuitarFiltros: () -> Unit,
    onVincular: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = LocalAppDimens.current
    val s = ui.snapshot ?: return
    val hoy = remember(ui.vista) { LocalDate.now().toString() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(340.dp),
        contentPadding = PaddingValues(
            start = dimens.spacingLg, end = dimens.spacingLg,
            top = dimens.spacingXs, bottom = dimens.scrollBottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm),
        modifier = modifier,
    ) {
        item(key = "resumen", span = { GridItemSpan(maxLineSpan) }, contentType = "texto") {
            val marcasConOfertas = remember(ui.vista.resultados) {
                ui.vista.resultados.map { it.marcaRutero }.toSet().size
            }
            val vieja = System.currentTimeMillis() - s.fecha > DESCARGA_VIEJA_MS
            val fecha = remember(s.fecha) {
                java.text.SimpleDateFormat("d MMM HH:mm", Locale.forLanguageTag("es-CL")).format(s.fecha)
            }
            Text(
                "${ui.vista.resultados.size} ofertas · $marcasConOfertas de ${ui.marcasRuta.size} marcas de tu ruta · " +
                    fecha + if (vieja) " · desactualizado" else "",
                style = if (vieja) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                color = if (vieja) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(ui.vista.resultados, key = { it.id }, contentType = { "oferta" }) { o ->
            OfertaJumboRow(oferta = o, hoy = hoy, onCopiar = onCopiar)
        }
        if (ui.vista.resultados.isEmpty()) {
            item(key = "vacio", span = { GridItemSpan(maxLineSpan) }, contentType = "vacio") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = dimens.spacingSection),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(dimens.spacingSm),
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Sin resultados", style = MaterialTheme.typography.titleMedium)
                    AppButton("Quitar filtros", onQuitarFiltros, variant = AppButtonVariant.Tonal)
                }
            }
        }
        if (ui.marcasParaVincular.isNotEmpty()) {
            item(key = "vincular", span = { GridItemSpan(maxLineSpan) }, contentType = "pie") {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.spacingSm)) {
                    if (ui.marcasSinOfertas.isNotEmpty()) {
                        val m = ui.marcasSinOfertas
                        Text(
                            "Sin ofertas en Jumbo (o con otro nombre allí): " + m.take(15).joinToString(", ") +
                                if (m.size > 15) " y ${m.size - 15} más" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppButton("Vincular marcas", onVincular, variant = AppButtonVariant.Tonal)
                }
            }
        }
        item(key = "pie", span = { GridItemSpan(maxLineSpan) }, contentType = "pie") {
            Text(
                "Precios online de jumbo.cl: no hay precio por tienda y en el local pueden variar.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private enum class Tono { NUEVA, URGENTE, NEUTRO, INDIGO, AZUL }

private data class InsigniaModelo(val texto: String, val icono: Boolean, val tono: Tono, val calendario: Boolean = false)

/** Nueva · "Termina hoy/mañana" (rojo) o fechas · promos (packs, Prime, tarjeta). Todo envuelve, nada se recorta. */
private fun insignias(o: OfertaJumbo, hoy: String): List<InsigniaModelo> {
    val lista = mutableListOf<InsigniaModelo>()
    if (o.esNueva(hoy)) lista.add(InsigniaModelo("Nueva", icono = true, tono = Tono.NUEVA))
    val principal = o.promoPrincipal(hoy)
    if (principal != null) {
        val v = principal.vigenciaTexto(hoy)
        lista.add(
            if (v.isNotEmpty()) {
                InsigniaModelo(v, icono = true, tono = if (principal.terminaPronto(hoy)) Tono.URGENTE else Tono.NEUTRO, calendario = true)
            } else {
                InsigniaModelo("Sin fecha de fin", icono = true, tono = Tono.NEUTRO, calendario = true)
            },
        )
    }
    val vistas = HashSet<String>()
    // El precio fijo público ya se ve grande: la etiqueta solo repetiría.
    // Si una promo termina otro día que la principal, se anota ("· hasta 3 ene").
    for (p in o.promosVigentes(hoy)) {
        if (p.tipo == PromoJumbo.Tipo.PRECIO_FIJO && p.esPublica) continue
        var t = p.etiqueta
        if (principal != null && p.fin.isNotEmpty() && p.fin != principal.fin) {
            t += " · hasta " + PromoJumbo.corta(p.fin, conAnio = p.fin.take(4) != hoy.take(4))
        }
        if (vistas.add(t)) lista.add(InsigniaModelo(t, icono = false, tono = if (p.esPublica) Tono.INDIGO else Tono.AZUL))
    }
    return lista
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun OfertaJumboRow(oferta: OfertaJumbo, hoy: String, onCopiar: (String) -> Unit) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val mejor = oferta.mejorPrecioPublico(hoy)
    val ahorro = oferta.ahorroPct(hoy)
    val badges = remember(oferta, hoy) { insignias(oferta, hoy) }
    val subtitulo = if (oferta.marca.isEmpty()) "" else
        if (oferta.marcaRutero.isEmpty() || MarcasRutero.igual(oferta.marca, oferta.marcaRutero)) oferta.marca
        else "${oferta.marca} · tu marca: ${oferta.marcaRutero}"

    fun copiarSku() {
        if (oferta.sku.isEmpty()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("SKU", oferta.sku))
        onCopiar("SKU ${oferta.sku} copiado")
    }

    val descripcion = buildString {
        append(oferta.nombre).append(", ").append(oferta.marca).append(", ").append(OfertaJumbo.clp(mejor))
        if (oferta.precioLista > mejor) append(", antes ${OfertaJumbo.clp(oferta.precioLista)}, $ahorro por ciento de descuento")
        badges.forEach { append(", ").append(it.texto) }
    }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .combinedClickable(onClick = ::copiarSku, onLongClick = { menu = true })
                .semantics(mergeDescendants = true) { contentDescription = descripcion }
                .padding(dimens.spacingMd),
            horizontalArrangement = Arrangement.spacedBy(dimens.spacingMd),
        ) {
            Box(modifier = Modifier.size(84.dp).clip(RoundedCornerShape(12.dp))) {
                JumboImagen(url = oferta.imagen, contentDescription = null, modifier = Modifier.matchParentSize())
                if (ahorro > 0) {
                    Text(
                        "-$ahorro%",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .clip(RoundedCornerShape(bottomEnd = 10.dp))
                            .background(AccentGreenText)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (subtitulo.isNotEmpty()) {
                    Text(
                        subtitulo,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    oferta.nombre,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        OfertaJumbo.clp(mejor),
                        style = MaterialTheme.typography.titleMedium,
                        color = AccentGreenText,
                    )
                    if (oferta.precioLista > mejor) {
                        Text(
                            OfertaJumbo.clp(oferta.precioLista),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = TextDecoration.LineThrough,
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) { badges.forEach { Insignia(it) } }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (oferta.sku.isNotEmpty()) {
                DropdownMenuItem(
                    text = { Text("Copiar SKU") },
                    onClick = {
                        menu = false
                        copiarSku()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Compartir oferta") },
                onClick = {
                    menu = false
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, textoCompartirOferta(oferta, hoy))
                    }
                    context.startActivity(Intent.createChooser(intent, "Compartir oferta"))
                },
            )
        }
    }
}

@Composable
private fun Insignia(m: InsigniaModelo) {
    val (texto, fondo) = when (m.tono) {
        Tono.NUEVA -> Color.White to MaterialTheme.colorScheme.primary
        Tono.URGENTE -> MaterialTheme.colorScheme.error to RedSoft
        Tono.NEUTRO -> MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceVariant
        Tono.INDIGO -> MaterialTheme.colorScheme.onPrimaryContainer to MaterialTheme.colorScheme.primaryContainer
        Tono.AZUL -> AccentBlueText to AccentBlueSoft
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(fondo)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        if (m.icono) {
            Icon(
                if (m.tono == Tono.NUEVA) Icons.Outlined.AutoAwesome else Icons.Outlined.CalendarToday,
                contentDescription = null,
                tint = texto,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(m.texto, style = MaterialTheme.typography.labelSmall, color = texto, maxLines = 1)
    }
}

// ── Vincular marcas ────────────────────────────────────────────────

/**
 * Marcas del rutero que Jumbo no lista con ofertas: o no tienen, o Jumbo las llama distinto.
 * Aquí se vinculan a mano con el nombre que usa Jumbo; luego se buscan con él.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VincularMarcasSheet(
    ui: OfertasJumboUiState,
    onDismiss: () -> Unit,
    onVincular: (String, String) -> Unit,
    onQuitar: (String) -> Unit,
    onActualizar: () -> Unit,
) {
    val dimens = LocalAppDimens.current
    var elegirPara by rememberSaveable { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        val marca = elegirPara
        if (marca == null) {
            Text(
                "Vincular marcas",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = dimens.spacingLg),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = dimens.spacingXxl)) {
                items(ui.marcasParaVincular, key = { it }) { m ->
                    val jumbo = ui.alias[m]
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.touchMin)
                            .then(if (jumbo == null) Modifier.clickable { elegirPara = m } else Modifier)
                            .padding(horizontal = dimens.spacingLg, vertical = dimens.spacingSm),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (jumbo != null) "Vinculada a $jumbo" else "Sin ofertas en Jumbo · toca para vincular",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (jumbo != null) {
                            AppButton("Quitar", { onQuitar(m) }, variant = AppButtonVariant.Text)
                        }
                    }
                }
                item(key = "pie") {
                    Text(
                        "Jumbo solo lista marcas que tienen ofertas ahora. Si una marca sí tiene pero Jumbo la llama distinto, vincúlala con ese nombre.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(dimens.spacingLg),
                    )
                }
            }
        } else {
            ElegirMarcaJumbo(
                marca = marca,
                marcasDeJumbo = ui.marcasDeJumbo,
                sincronizando = ui.sincronizando,
                onElegir = { jumbo ->
                    onVincular(marca, jumbo)
                    onDismiss()
                },
                onActualizar = onActualizar,
                onAtras = { elegirPara = null },
            )
        }
    }
}

private val ESPACIOS = Regex("\\s+")

/** Lista (con búsqueda) de las marcas que Jumbo tiene con ofertas. */
@Composable
private fun ElegirMarcaJumbo(
    marca: String,
    marcasDeJumbo: List<String>,
    sincronizando: Boolean,
    onElegir: (String) -> Unit,
    onActualizar: () -> Unit,
    onAtras: () -> Unit,
) {
    val dimens = LocalAppDimens.current
    var consulta by rememberSaveable { mutableStateOf("") }
    val filtradas = remember(consulta, marcasDeJumbo) {
        val tokens = normalizeSearch(consulta).split(ESPACIOS).filter { it.isNotEmpty() }
        marcasDeJumbo.filter { n -> normalizeSearch(n).let { t -> tokens.all { t.contains(it) } } }
    }

    Column(modifier = Modifier.padding(horizontal = dimens.spacingLg)) {
        Text(marca, style = MaterialTheme.typography.titleLarge)
        Text(
            "Elige cómo se llama en Jumbo",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (marcasDeJumbo.isEmpty()) {
            // La descarga guardada es anterior a esta lista: se completa con la próxima.
            Text(
                "Falta la lista de marcas de Jumbo. Actualiza las ofertas para traerla y vuelve a elegir.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = dimens.spacingMd),
            )
            AppButton("Actualizar ofertas", onActualizar, variant = AppButtonVariant.Tonal, enabled = !sincronizando)
        } else {
            TextField(
                value = consulta,
                onValueChange = { consulta = it },
                placeholder = { Text("Marca en Jumbo") },
                singleLine = true,
                shape = ComponentShapes.textField,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = dimens.spacingSm),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = dimens.spacingXxl)) {
                items(filtradas, key = { it }) { nombre ->
                    Text(
                        nombre,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.touchMin)
                            .clickable { onElegir(nombre) }
                            .padding(vertical = dimens.spacingMd),
                    )
                }
                if (filtradas.isEmpty()) {
                    item(key = "vacio") {
                        Text(
                            "Sin resultados. Prueba con otro nombre.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = dimens.spacingMd),
                        )
                    }
                }
            }
        }
        AppButton("Atrás", onAtras, variant = AppButtonVariant.Text)
    }
}
