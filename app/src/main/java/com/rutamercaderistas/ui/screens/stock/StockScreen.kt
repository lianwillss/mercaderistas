package com.rutamercaderistas.ui.screens.stock

import android.content.Intent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rutamercaderistas.R
import com.rutamercaderistas.data.stock.StockItem
import com.rutamercaderistas.data.stock.StockMode
import com.rutamercaderistas.data.stock.StockResult
import com.rutamercaderistas.data.stock.StockSort
import com.rutamercaderistas.data.stock.StockSource
import com.rutamercaderistas.data.stock.EstadoTipo
import com.rutamercaderistas.data.stock.StockStatus
import com.rutamercaderistas.data.stock.sync.StockSyncPhase
import com.rutamercaderistas.data.stock.estadoDe
import com.rutamercaderistas.data.stock.limpiar
import com.rutamercaderistas.data.stock.marcaFueraDeRuta
import com.rutamercaderistas.data.stock.marcaExcluida
import com.rutamercaderistas.data.stock.marcasParaSelector
import com.rutamercaderistas.ui.components.BannerAccion
import com.rutamercaderistas.ui.components.BannerAlturas
import com.rutamercaderistas.ui.components.BannerMensaje
import com.rutamercaderistas.ui.components.CollapsingBanner
import com.rutamercaderistas.ui.components.ActualizacionDatos
import com.rutamercaderistas.ui.components.rememberCollapsingBannerState
import com.rutamercaderistas.ui.screens.stock.StockItemZoom
import com.rutamercaderistas.util.StockShareImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.LocalReducedMotionEnabled
import com.rutamercaderistas.ui.components.rememberBarcodeScannerLauncher
import com.rutamercaderistas.viewmodel.StockViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StockScreen(
    onAbrirAjustes: () -> Unit = {},
    vm: StockViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val historial by vm.historial.collectAsStateWithLifecycle()
    // Al volver a la pestaña, si el dato tiene más de un minuto, se refresca
    // en segundo plano sin ocultar la lista que ya está en pantalla.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.alVolver() }
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    val reducirMovimiento = LocalReducedMotionEnabled.current
    val scope = rememberCoroutineScope()
    // Escáner del módulo Cód. EAN: al escanear, Stock filtra a ese producto.
    val lanzarEscaner = rememberBarcodeScannerLauncher { vm.onBarcodeScanned(it) }
    var zoomItem by remember { mutableStateOf<StockItem?>(null) }
    // En tablets la columna no se estira: se centra a un ancho legible.
    val anchoPantalla = LocalConfiguration.current.screenWidthDp
    val margenAncho = (((anchoPantalla - 720).coerceAtLeast(0)) / 2).dp

    val filas = remember(state.result.items, filters.modo, filters.ruta) {
        construirFilas(
            state.result.items,
            filters.modo,
            alcancesMultiples = filters.ruta.isNotBlank() ||
                state.result.uniqueLocales > 1,
        )
    }
    // El local solo aporta cuando la lista mezcla varios y no hay cabecera
    // de local que lo muestre (modo por marca).
    val mostrarLocal = filters.modo == StockMode.POR_MARCA && state.result.uniqueLocales > 1
    val textoProgreso = state.progresoCarga?.let { fraccion ->
        val pct = (fraccion * 100f).roundToInt().coerceIn(0, 100)
        if (state.progresoCompleto || pct >= 100) {
            "Stock actualizado · 100%"
        } else if (pct <= 5) {
            // Fase inicial de conexión a KPI One: aún no hay % real.
            "Conectando con KPI One…"
        } else {
            "Cargando stock… " + pct + "%"
        }
    }
    // La barra de cada tarjeta se mide contra el mayor stock del resultado.
    // Qué eje de filtros está a la vista: estado del stock o cobertura de venta.
    // Son dimensiones distintas y no se muestran a la vez para no mezclar escalas.
    var verCobertura by rememberSaveable { mutableStateOf(false) }
    val maxStock = remember(state.result.items) {
        state.result.items.maxOfOrNull { it.stockUnits } ?: 0.0
    }
    // Marcas que ya aparecen en el listado: con un snapshot viejo pueden no
    // estar en catalog.marcas y aun así ser resultados reales en vivo.
    val marcasVisibles = remember(state.result.items) {
        state.result.items.map { it.brand }
            .filter { it.isNotBlank() && !marcaExcluida(it) }
            .distinct()
            .sorted()
    }
    // Marcas que ofrece el selector con la ruta actual; también alimenta la
    // limpieza de una marca que dejó de existir en la ruta.
    val marcasRuta = marcasParaSelector(state.catalog, filters.ruta, marcasVisibles)
    LaunchedEffect(filters.ruta, marcasRuta) {
        if (state.catalog.marcaFueraDeRuta(filters.ruta, filters.marca)) {
            vm.onFilter { it.copy(marca = "") }
        }
    }

    fun compartir(productos: List<StockItem>, tituloLocal: String? = null) {
        if (productos.isEmpty()) {
            Toast.makeText(
                context,
                "No hay stock para compartir con estos filtros",
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val contexto = tituloLocal ?: buildList {
            if (filters.ruta.isNotBlank()) add(filters.ruta)
            if (filters.local.isNotBlank()) add(filters.local)
            if (filters.marca.isNotBlank()) add(filters.marca)
        }.joinToString(" · ").ifBlank { "RM" }
        val subtitulo = state.fechaDatos
            ?.let { "Datos de KPI One al " + fechaCorta(it) }
            ?: "Sin fecha de datos"
        val texto = mensajeCompartir(StockResult(items = productos), filters, contexto)
        scope.launch {
            val archivos = runCatching {
                withContext(Dispatchers.IO) {
                    StockShareImage.generate(
                        context = context,
                        items = productos,
                        titulo = contexto,
                        subtitulo = subtitulo,
                        soloNegativos = filters.soloNegativos,
                    )
                }
            }.getOrNull()
            if (archivos.isNullOrEmpty()) {
                Toast.makeText(
                    context,
                    "No se pudo generar la imagen",
                    Toast.LENGTH_SHORT,
                ).show()
                return@launch
            }
            val uris = archivos.map { archivo ->
                FileProvider.getUriForFile(
                    context,
                    context.packageName + ".fileprovider",
                    archivo,
                )
            }
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    clipData = ClipData.newUri(
                        context.contentResolver,
                        "stock",
                        uris.first(),
                    ).apply {
                        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                    }
                }
            }
            intent.type = "image/png"
            intent.putExtra(Intent.EXTRA_TEXT, texto)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "Compartir stock"))
        }
    }

    // ── Banner colapsable ──────────────────────────────────────────
    // Vive fuera de la lista: la lista le pasa el scroll por nestedScroll
    // y el banner se encoge/expande sin empujar el contenido.
    val listState = rememberLazyListState()
    val actualizacion = remember(state.fechaDatos, state.generadoEn) {
        ActualizacionDatos.desdeIso(state.fechaDatos, state.generadoEn)
    }
    val errorBanner = remember(
        state.actualizacionError,
        state.mensajeActualizacion,
        actualizacion,
    ) {
        if (state.actualizacionError) {
            mensajeDeError(state.mensajeActualizacion, actualizacion)
        } else {
            null
        }
    }
    val avisoBanner = remember(
        state.mensajeActualizacion,
        state.actualizacionError,
        state.actualizando,
        state.aviso,
        state.truncado,
    ) {
        when {
            state.truncado -> BannerMensaje(
                texto = "Resultados parciales: acota por local, marca o producto.",
                exito = false,
            )
            state.aviso != null -> BannerMensaje(texto = state.aviso.orEmpty(), exito = false)
            else -> {
                val texto = state.mensajeActualizacion
                if (texto == null || state.actualizacionError || state.actualizando) {
                    null
                } else {
                    BannerMensaje(
                        texto = texto,
                        exito = texto.contains("actualizado", ignoreCase = true),
                    )
                }
            }
        }
    }
    val pideAcceso = state.actualizacionError &&
        (state.mensajeActualizacion?.contains("KPI One", true) == true ||
            state.mensajeActualizacion?.contains("Ajustes", true) == true)
    val puedeForzar = state.actualizacionError &&
        (state.mensajeActualizacion?.contains("incompleto", true) == true ||
            state.mensajeActualizacion?.contains("Fallaron", true) == true)
    // El error necesita más alto: mensaje de dos líneas + acciones.
    val alturaBanner = if (errorBanner != null) {
        BannerAlturas.expandidaError
    } else {
        BannerAlturas.expandida
    }
    val bannerState = rememberCollapsingBannerState(alturaExpandida = alturaBanner)
    val cancelarActualizacion: (() -> Unit)? =
        if (state.actualizando) vm::cancelarActualizacion else null

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(bannerState.nestedScrollConnection),
        ) {
        CollapsingBanner(
            titulo = stringResource(R.string.stock_title),
            subtitulo = when {
                state.fuente == StockSource.LIVE ->
                    "KPI One en vivo · " + state.catalog.locales.size + " locales"
                state.fuente == StockSource.CACHE -> if (state.refrescando) {
                    "Datos guardados · actualizando…"
                } else {
                    "Datos guardados"
                }
                state.isDemo ->
                    "Datos de ejemplo · " + state.catalog.locales.size + " locales"
                else ->
                    "KPI One · " + state.catalog.locales.size + " locales"
            },
            actualizacion = actualizacion,
            cargando = state.actualizando,
            onRefresh = { vm.iniciarActualizacion() },
            estado = bannerState,
            // La barra solo es determinada mientras descarga por lotes.
            progreso = state.progreso
                ?.takeIf { it.phase == StockSyncPhase.DOWNLOADING && it.total > 0 }
                ?.fraction,
            detalleProgreso = state.progreso?.descripcion,
            porcentaje = state.progreso
                ?.takeIf { it.phase == StockSyncPhase.DOWNLOADING && it.total > 0 }
                ?.let { (it.fraction * 100).toInt() },
            error = errorBanner,
            mensaje = avisoBanner,
            etiqueta = if (state.isDemo) "DEMO" else null,
            onCancelar = cancelarActualizacion,
            descripcionRefrescar = "Actualizar stock",
            // El módulo se actualiza solo: no hay ↻ manual en la cabecera.
            mostrarRefrescar = false,
            progresoStock = state.progresoCarga,
            textoProgresoStock = textoProgreso,
            accionesError = {
                if (pideAcceso) {
                    BannerAccion("Revisar acceso", onAbrirAjustes)
                }
                if (puedeForzar) {
                    BannerAccion(
                        texto = "Forzar de todos modos",
                        onClick = { vm.iniciarActualizacion(force = true) },
                    )
                }
            },
        )
        // Barra de búsqueda fija: no se mueve con el scroll de la lista.
        StockSearchBar(
            value = filters.sku,
            onValueChange = { texto -> vm.onFilter { it.copy(sku = texto) } },
            onScan = lanzarEscaner,
            modifier = Modifier.padding(
                start = dimens.spacingMd + margenAncho,
                end = dimens.spacingMd + margenAncho,
                top = dimens.spacingSm,
                bottom = dimens.spacingSm,
            ),
        )
        PullToRefreshBox(
            isRefreshing = state.pullRefresh,
            onRefresh = vm::refrescar,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                start = dimens.spacingMd + margenAncho,
                end = dimens.spacingMd + margenAncho,
                top = dimens.spacingSm,
                bottom = dimens.scrollBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(dimens.spacingSm),
        ) {
            item(key = "filtros") {
                StockScopeRow(
                    catalog = state.catalog,
                    filters = filters,
                    historial = historial,
                    marcasRuta = marcasRuta,
                    onFilter = vm::onFilter,
                    onElegirLocal = vm::elegirLocal,
                    onElegirRuta = vm::elegirRuta,
                )
            }
            if (state.status != StockStatus.Idle && state.status != StockStatus.SinSesion) {
                item(key = "resumen") {
                    ResumenEstados(
                        result = state.result,
                        filtros = filters,
                        enCobertura = verCobertura,
                        osaEnCurso = state.osaEnCurso,
                        onSeccion = { cobertura ->
                            verCobertura = cobertura
                            vm.onFilter {
                                if (cobertura) {
                                    it.copy(
                                        estado = null,
                                        soloNegativos = false,
                                        validacion = null,
                                    )
                                } else {
                                    it.copy(cobertura = null)
                                }
                            }
                        },
                        onSelectEstado = { estado ->
                            vm.onFilter {
                                it.copy(estado = estado, soloNegativos = false, validacion = null)
                            }
                        },
                        onToggleNegativos = {
                            vm.onFilter {
                                val activar = !it.soloNegativos
                                it.copy(
                                    soloNegativos = activar,
                                    estado = null,
                                    cobertura = null,
                                    validacion = if (activar) it.validacion else null,
                                    orden = if (activar && it.orden == StockSort.PRODUCTO_AZ) {
                                        StockSort.GRAVEDAD
                                    } else {
                                        it.orden
                                    },
                                )
                            }
                        },
                        onSelectValidacion = { validacion ->
                            vm.onFilter {
                                it.copy(
                                    validacion = validacion,
                                    soloNegativos = true,
                                )
                            }
                        },
                        onSelectCobertura = { tipo ->
                            vm.onFilter {
                                it.copy(
                                    cobertura = tipo,
                                    estado = null,
                                    soloNegativos = false,
                                    validacion = null,
                                    orden = if (tipo != null && it.orden == StockSort.PRODUCTO_AZ) {
                                        StockSort.MENOR_COBERTURA
                                    } else {
                                        it.orden
                                    },
                                )
                            }
                        },
                    )
                }
                item(key = "detalle") {
                    BarraHerramientas(
                        filtros = filters,
                        onFilter = vm::onFilter,
                        onLimpiar = { vm.onFilter { it.limpiar() } },
                        onCompartir = { compartir(state.result.items) },
                    )
                }
            }
            when (state.status) {
                StockStatus.SinSesion -> item(key = "sin-sesion") {
                    EstadoCard(
                        icono = Icons.Outlined.Lock,
                        titulo = "Configura tu acceso",
                        detalle = "Guarda tu correo y clave en Ajustes; la app entra sola.",
                        accion = "Ir a Ajustes",
                        onAccion = onAbrirAjustes,
                    )
                }
                StockStatus.Idle -> item(key = "inicial") {
                    if (state.catalog.locales.isEmpty()) {
                        EstadoCard(
                            icono = Icons.Outlined.Storefront,
                            titulo = "Sin locales en el rutero",
                            detalle = "No hay locales indexados. Sincroniza el stock o prueba con otro filtro.",
                            accion = "Sincronizar",
                            onAccion = { vm.iniciarActualizacion(force = true) },
                        )
                    } else {
                        EstadoCard(
                            icono = Icons.Outlined.Search,
                            titulo = "Busca para ver el stock",
                            detalle = "Elige un local o una marca, o escribe un producto.",
                        )
                    }
                }
                StockStatus.Loading -> items(3, key = { "skeleton-$it" }) { SkeletonCard() }
                StockStatus.Error -> item(key = "error") {
                    EstadoCard(
                        icono = Icons.Outlined.WarningAmber,
                        titulo = "No se pudo consultar el stock",
                        detalle = "Revisa la conexión e inténtalo de nuevo.",
                        accion = "Reintentar",
                        onAccion = vm::reintentar,
                    )
                }
                StockStatus.Empty -> item(key = "vacio") {
                    val localElegido = state.catalog.locales.firstOrNull { it.code == filters.local }
                    if (state.catalog.locales.isEmpty()) {
                        EstadoCard(
                            icono = Icons.Outlined.Storefront,
                            titulo = "Sin locales en el rutero",
                            detalle = "No hay locales indexados. Sincroniza el stock o prueba con otro filtro.",
                            accion = "Sincronizar",
                            onAccion = { vm.iniciarActualizacion(force = true) },
                        )
                    } else {
                        StockVacio(
                            catalog = state.catalog,
                            filters = filters,
                            localElegido = localElegido,
                            osaEnCurso = state.osaEnCurso,
                            fechaDescargado = state.fechaDescargado,
                            respuestaEnVivo = state.fuente == StockSource.LIVE,
                            eanNoEncontrado = state.eanNoEncontrado,
                            onFilter = vm::onFilter,
                            onElegirLocal = vm::elegirLocal,
                            onElegirRuta = vm::elegirRuta,
                            onElegirMarca = vm::elegirMarca,
                            marcasVisibles = marcasVisibles,
                            onActualizar = { vm.iniciarActualizacion() },
                        )
                    }
                }
                StockStatus.Ready -> {
                    filas.forEach { fila ->
                        when (fila) {
                            is FilaStock.Cabecera -> {
                                if (fila.pegajosa) {
                                    // Encabezado pegajoso: no usa animateItem.
                                    stickyHeader(
                                        key = fila.key,
                                        contentType = { "cabecera" },
                                    ) {
                                        CabeceraSeccion(
                                            titulo = fila.titulo,
                                            detalle = fila.detalle,
                                            fecha = fila.fecha,
                                        )
                                    }
                                } else {
                                    item(
                                        key = fila.key,
                                        contentType = { "cabecera" },
                                    ) {
                                        val modificador = if (reducirMovimiento) {
                                            Modifier
                                        } else {
                                            Modifier.animateItem()
                                        }
                                        CabeceraSeccion(
                                            titulo = fila.titulo,
                                            detalle = fila.detalle,
                                            fecha = fila.fecha,
                                            modifier = modificador,
                                        )
                                    }
                                }
                            }
                            is FilaStock.Producto -> item(
                                key = fila.key,
                                contentType = { "producto" },
                            ) {
                                val modificador = if (reducirMovimiento) {
                                    Modifier
                                } else {
                                    Modifier.animateItem()
                                }
                                StockItemCard(
                                    item = fila.item,
                                    mostrarLocal = mostrarLocal,
                                    mostrarSinOsa = state.result.osaConsultada,
                                    fraccion = if (maxStock > 0.0) {
                                        (fila.item.stockUnits / maxStock).toFloat().coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    },
                                    onItemClick = { zoomItem = fila.item },
                                    modifier = modificador,
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        zoomItem?.let { item ->
            StockItemZoom(
                item = item,
                flujoEan = vm::eanParaSku,
                onDismiss = { zoomItem = null },
            )
        }
    }
}
}

// ── Filas agrupadas ────────────────────────────────────────────────

internal sealed interface FilaStock {
    val key: String

    data class Cabecera(
        override val key: String,
        val titulo: String,
        val detalle: String,
        val fecha: String?,
        val localCode: String? = null,
        val items: List<StockItem> = emptyList(),
        /** Encabezado pegajoso: se usa cuando el alcance abarca varios locales. */
        val pegajosa: Boolean = false,
    ) : FilaStock

    data class Producto(
        val item: StockItem,
        override val key: String,
    ) : FilaStock
}

/**
 * Arma las filas de la lista. Con [alcancesMultiples] (ruta o varios locales)
 * el encabezado de local es pegajoso y muestra código · nombre y el conteo de
 * negativos y quiebres del local.
 */
internal fun construirFilas(
    items: List<StockItem>,
    modo: StockMode,
    alcancesMultiples: Boolean = false,
): List<FilaStock> {
    // Red de seguridad: si dos filas compartieran clave, LazyColumn crashea.
    val vistos = HashMap<String, Int>()
    fun claveUnica(base: String): String {
        val veces = (vistos[base] ?: 0) + 1
        vistos[base] = veces
        return if (veces == 1) base else base + "#" + veces
    }
    var ultimaFechaGrupo: String? = null
    // La fecha del grupo se repite solo cuando cambia: si los 12 locales
    // comparten el mismo snapshot, se muestra una vez.
    fun fechaGrupo(lista: List<StockItem>): String? {
        val iso = lista.maxOfOrNull { it.snapshotDate } ?: return null
        if (iso == ultimaFechaGrupo) return null
        ultimaFechaGrupo = iso
        return fechaTexto(iso)
    }
    fun conteos(lista: List<StockItem>): Pair<Int, Int> =
        lista.count { it.stockUnits < 0.0 } to
            lista.count { estadoDe(it) == EstadoTipo.Quiebre }
    fun producto(item: StockItem): FilaStock.Producto = FilaStock.Producto(
        item = item,
        key = claveUnica("p:" + item.storeCode + "|" + item.sku),
    )
    return when (modo) {
    StockMode.POR_LOCAL -> items
        .groupBy { it.storeCode to it.storeName }
        .flatMap { (clave, lista) ->
            val pegajosa = alcancesMultiples
            val (negativos, quiebres) = conteos(lista)
            listOf(
                FilaStock.Cabecera(
                    key = "h:" + clave.first,
                    titulo = if (pegajosa) {
                        etiquetaLocal(clave.first, clave.second)
                    } else {
                        clave.second
                    },
                    detalle = if (pegajosa) {
                        plural(negativos, "negativo", "negativos") + " · " +
                            plural(quiebres, "quiebre", "quiebres")
                    } else {
                        lista.size.toString() + " productos"
                    },
                    fecha = fechaGrupo(lista),
                    localCode = clave.first,
                    items = lista,
                    pegajosa = pegajosa,
                ),
            ) + lista.map { producto(it) }
        }
    StockMode.POR_MARCA -> items
        .groupBy { it.brand }
        .flatMap { (marca, lista) ->
            listOf(
                FilaStock.Cabecera(
                    key = "h:" + marca,
                    titulo = marca,
                    detalle = lista.size.toString() + " productos",
                    fecha = fechaGrupo(lista),
                ),
            ) + lista.map { producto(it) }
        }
    }
}

// ── Buscador ───────────────────────────────────────────────────────
