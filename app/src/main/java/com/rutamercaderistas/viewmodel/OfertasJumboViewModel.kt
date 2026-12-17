package com.rutamercaderistas.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rutamercaderistas.data.jumbo.FiltrosOfertas
import com.rutamercaderistas.data.jumbo.JumboOfertasRepository
import com.rutamercaderistas.data.jumbo.OfertaJumbo
import com.rutamercaderistas.data.jumbo.SnapshotJumbo
import com.rutamercaderistas.data.jumbo.VistaOfertas
import com.rutamercaderistas.data.jumbo.calcularVistaOfertas
import com.rutamercaderistas.data.jumbo.indiceDeOfertas
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class OfertasJumboUiState(
    val snapshot: SnapshotJumbo? = null,
    val marcasRuta: List<String> = emptyList(),
    val filtros: FiltrosOfertas = FiltrosOfertas(),
    val vista: VistaOfertas = VistaOfertas(),
    val sincronizando: Boolean = false,
    val progreso: Pair<Int, Int>? = null,
    val error: String? = null,
    val alias: Map<String, String> = emptyMap(),
    /** Marcas de la ruta que no se pudieron actualizar en la última descarga. */
    val marcasDesactualizadas: List<String> = emptyList(),
    /** Marcas que tiene el rutero ahora y no estaban en la última descarga. */
    val hayMarcasNuevas: Boolean = false,
    /** Marcas del rutero sin ofertas vigentes en lo descargado (solo si ya se descargó). */
    val marcasSinOfertas: List<String> = emptyList(),
) {
    /** Marcas que se pueden vincular a mano: las que no aparecen en Jumbo y las que ya tienen vínculo. */
    val marcasParaVincular: List<String>
        get() = (marcasSinOfertas + marcasRuta.filter { alias[it] != null }).toSortedSet().toList()

    /** Marcas que Jumbo lista con ofertas, para elegir a cuál corresponde una marca del rutero. */
    val marcasDeJumbo: List<String>
        get() = snapshot?.marcasJumbo.orEmpty().sortedWith(String.CASE_INSENSITIVE_ORDER)
}

private data class EstadoDescarga(
    val sincronizando: Boolean,
    val progreso: Pair<Int, Int>?,
    val error: String?,
    val alias: Map<String, String>,
)

@HiltViewModel
class OfertasJumboViewModel @Inject constructor(
    private val repo: JumboOfertasRepository,
) : ViewModel() {

    private val filtros = MutableStateFlow(FiltrosOfertas())

    /** Día de la vista: cambia con la app abierta (medianoche) y recalcula "vence pronto" y vigencias. */
    private val dia = MutableStateFlow(LocalDate.now().toString())

    // El índice de texto se arma una vez por descarga.
    private var indice: Pair<SnapshotJumbo, List<String>>? = null

    private val vista: StateFlow<VistaOfertas> = combine(
        repo.snapshot, repo.marcasRuta, filtros, dia,
    ) { s, marcas, f, hoy ->
        if (s == null) {
            VistaOfertas()
        } else {
            val idx = indice?.takeIf { it.first === s }?.second
                ?: indiceDeOfertas(s).also { indice = s to it }
            calcularVistaOfertas(s, idx, marcas, f, hoy)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, VistaOfertas())

    private val estado = combine(
        repo.sincronizando, repo.progreso, repo.error, repo.alias,
    ) { sinc, prog, err, alias -> EstadoDescarga(sinc, prog, err, alias) }

    val ui: StateFlow<OfertasJumboUiState> = combine(
        repo.snapshot, repo.marcasRuta, filtros, vista, estado,
    ) { s, marcas, f, v, e ->
        val conOfertas = s?.ofertas?.map { it.marcaRutero }?.toSet().orEmpty()
        OfertasJumboUiState(
            snapshot = s,
            marcasRuta = marcas,
            filtros = f,
            vista = v,
            sincronizando = e.sincronizando,
            progreso = e.progreso,
            error = e.error,
            alias = e.alias,
            marcasDesactualizadas = s?.marcasDesactualizadas.orEmpty().filter { it in marcas },
            hayMarcasNuevas = s != null && marcas.any { it !in s.marcasBuscadas },
            marcasSinOfertas = if (s == null) emptyList() else
                marcas.filter { it !in conOfertas && it in s.marcasBuscadas }.sorted(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OfertasJumboUiState())

    init {
        // La marca elegida ya no tiene ofertas: se suelta.
        viewModelScope.launch {
            vista.collect { v -> if (v.marcaInvalida) filtros.update { it.copy(marca = null) } }
        }
    }

    /** Al ver la pantalla: marcas del rutero activo, carga lo guardado y, si corresponde, actualiza sola. */
    fun alAbrir(marcas: List<String>) {
        repo.setMarcasRuta(marcas)
        viewModelScope.launch {
            repo.cargar()
            repo.actualizarSiCorresponde()
        }
    }

    /** Por si cambió el día mientras la app estaba en segundo plano. */
    fun refrescarVista() {
        dia.value = LocalDate.now().toString()
    }

    fun alVolverAPrimerPlano() {
        refrescarVista()
        viewModelScope.launch { repo.actualizarSiCorresponde() }
    }

    fun actualizar() {
        viewModelScope.launch { repo.sincronizar() }
    }

    fun onConsulta(texto: String) = filtros.update { it.copy(consulta = texto) }
    fun onFiltro(f: com.rutamercaderistas.data.jumbo.FiltroOfertas) = filtros.update { it.copy(filtro = f) }
    fun onOrden(o: com.rutamercaderistas.data.jumbo.OrdenOfertas) = filtros.update { it.copy(orden = o) }
    fun onMarca(m: String?) = filtros.update { it.copy(marca = m) }
    fun limpiarFiltros() = filtros.update { it.copy(consulta = "", filtro = com.rutamercaderistas.data.jumbo.FiltroOfertas.TODAS, marca = null) }

    fun vincular(marca: String, jumbo: String) = repo.vincular(marca, jumbo)
    fun quitarVinculo(marca: String) = repo.quitarVinculo(marca)
    fun limpiarError() = repo.limpiarError()
    fun marcarPermisoPedido(): Boolean = repo.marcarPermisoPedido()
}

/** Texto para WhatsApp y similares: nombre, precio (con el de lista si hay ahorro), packs, vigencia y enlace. */
fun textoCompartirOferta(o: OfertaJumbo, hoy: String): String {
    val mejor = o.mejorPrecioPublico(hoy)
    var precio = OfertaJumbo.clp(mejor)
    if (o.precioLista > mejor) precio += " (antes ${OfertaJumbo.clp(o.precioLista)}, -${o.ahorroPct(hoy)}%)"
    val lineas = mutableListOf(if (o.marca.isEmpty()) o.nombre else "${o.nombre} · ${o.marca}", precio)
    lineas += o.promosVigentes(hoy)
        .filter { it.esPublica && it.tipo != com.rutamercaderistas.data.jumbo.PromoJumbo.Tipo.PRECIO_FIJO }
        .map { it.etiqueta }
    o.promoPrincipal(hoy)?.vigenciaTexto(hoy)?.takeIf { it.isNotEmpty() }?.let { lineas.add(it) }
    lineas.add(o.url)
    return lineas.joinToString("\n")
}
