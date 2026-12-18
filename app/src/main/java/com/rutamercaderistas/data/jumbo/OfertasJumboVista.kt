package com.rutamercaderistas.data.jumbo

import com.rutamercaderistas.data.ean.normalizeSearch

private val ESPACIOS = Regex("\\s+")

/** Chips de filtro de la pantalla de ofertas. */
enum class FiltroOfertas(val titulo: String) {
    TODAS("Todas"),
    NUEVAS("Nuevas"),
    VENCE_PRONTO("Vence pronto"),
    PORCENTAJE("% dcto."),
    PACKS("Packs"),
    PRIME("Prime"),
    TARJETA("Tarjeta");

    fun acepta(o: OfertaJumbo, hoy: String): Boolean {
        val promos = o.promosVigentes(hoy)
        return when (this) {
            TODAS -> true
            NUEVAS -> o.esNueva(hoy)
            VENCE_PRONTO -> (o.diasParaTerminar(hoy) ?: Int.MAX_VALUE) <= DIAS_VENCE_PRONTO
            PORCENTAJE -> promos.any { it.tipo == PromoJumbo.Tipo.PORCENTAJE }
            PACKS -> promos.any { it.tipo == PromoJumbo.Tipo.PACK || it.tipo == PromoJumbo.Tipo.LLEVA_PAGA }
            PRIME -> promos.any { it.soloPrime }
            TARJETA -> promos.any { it.soloTarjetaCencosud }
        }
    }

    companion object {
        /** "Vence pronto" = termina dentro de estos días (0 = hoy). */
        const val DIAS_VENCE_PRONTO = 3
    }
}

enum class OrdenOfertas(val titulo: String) {
    DESCUENTO("Mayor descuento"),
    PRECIO("Menor precio"),
    VENCE_PRONTO("Vence primero"),
    NOMBRE("Nombre A–Z");

    fun ordenar(lista: List<OfertaJumbo>, hoy: String): List<OfertaJumbo> = when (this) {
        DESCUENTO -> lista.sortedWith(compareByDescending<OfertaJumbo> { it.ahorroPct(hoy) }.thenBy { it.nombre })
        PRECIO -> lista.sortedWith(compareBy<OfertaJumbo> { it.mejorPrecioPublico(hoy) }.thenBy { it.nombre })
        VENCE_PRONTO -> lista.sortedWith(
            compareBy<OfertaJumbo> { it.diasParaTerminar(hoy) ?: Int.MAX_VALUE }.thenBy { it.nombre },
        )
        NOMBRE -> lista.sortedWith { a, b -> compararNatural(a.nombre, b.nombre) }
    }
}

/** Sin tildes ni mayúsculas y con los números por su valor ("2 x" antes que "10 x"). */
internal fun compararNatural(a: String, b: String): Int {
    val x = normalizeSearch(a)
    val y = normalizeSearch(b)
    var i = 0
    var j = 0
    while (i < x.length && j < y.length) {
        if (x[i].isDigit() && y[j].isDigit()) {
            var i2 = i
            var j2 = j
            while (i2 < x.length && x[i2].isDigit()) i2++
            while (j2 < y.length && y[j2].isDigit()) j2++
            val n = x.substring(i, i2).trimStart('0')
            val m = y.substring(j, j2).trimStart('0')
            val porLargo = n.length.compareTo(m.length)
            if (porLargo != 0) return porLargo
            val porValor = n.compareTo(m)
            if (porValor != 0) return porValor
            i = i2
            j = j2
        } else {
            val c = x[i].compareTo(y[j])
            if (c != 0) return c
            i++
            j++
        }
    }
    return (x.length - i).compareTo(y.length - j)
}

/** Lo que el usuario eligió en la pantalla (búsqueda, chips, orden y marca). */
data class FiltrosOfertas(
    val consulta: String = "",
    val filtro: FiltroOfertas = FiltroOfertas.TODAS,
    val orden: OrdenOfertas = OrdenOfertas.DESCUENTO,
    /** Marca del rutero elegida en el menú (null = todas). */
    val marca: String? = null,
)

data class VistaOfertas(
    val resultados: List<OfertaJumbo> = emptyList(),
    /** Cuántas ofertas dejaría cada filtro con la búsqueda y la marca actuales. */
    val conteoFiltros: Map<FiltroOfertas, Int> = emptyMap(),
    val marcasDisponibles: List<Pair<String, Int>> = emptyList(),
    /** La marca elegida ya no tiene ofertas: hay que soltarla. */
    val marcaInvalida: Boolean = false,
)

/** Texto normalizado "marca nombre sku" de cada oferta, paralelo a `snapshot.ofertas`. */
fun indiceDeOfertas(s: SnapshotJumbo): List<String> =
    s.ofertas.map { normalizeSearch("${it.marca} ${it.nombre} ${it.sku}") }

/**
 * Base (de marcas de la ruta y con alguna promo todavía vigente, la descarga puede tener horas), búsqueda por AND de
 * tokens, marca, filtro y orden. Con una descarga vieja las promos sin fecha de término ya no se dan por vigentes.
 */
fun calcularVistaOfertas(
    s: SnapshotJumbo,
    indice: List<String>,
    marcasRuta: Collection<String>,
    f: FiltrosOfertas,
    hoy: String,
    ahora: Long = System.currentTimeMillis(),
): VistaOfertas {
    val enRuta = marcasRuta.toSet()
    val tokens = normalizeSearch(f.consulta).split(ESPACIOS).filter { it.isNotEmpty() }
    val vieja = ahora - s.fecha > JumboOfertasRepository.VIDA_SIN_FECHA_MS

    val base = ArrayList<Pair<Int, OfertaJumbo>>(s.ofertas.size)
    s.ofertas.forEachIndexed { i, original ->
        if (original.marcaRutero !in enRuta) return@forEachIndexed
        val o = (if (vieja) original.soloPromosConFecha() else original) ?: return@forEachIndexed
        if (o.promosVigentes(hoy).isEmpty()) return@forEachIndexed
        base.add(i to o)
    }
    val conteo = base.groupingBy { it.second.marcaRutero }.eachCount()
    val marcas = conteo.map { it.key to it.value }
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    if (f.marca != null && f.marca !in conteo) return VistaOfertas(marcasDisponibles = marcas, marcaInvalida = true)

    val candidatas = base.mapNotNull { (i, o) ->
        if ((f.marca == null || o.marcaRutero == f.marca) && tokens.all { indice[i].contains(it) }) o else null
    }
    val conteoFiltros = FiltroOfertas.entries.associateWith { fl -> candidatas.count { fl.acepta(it, hoy) } }
    val resultados = f.orden.ordenar(candidatas.filter { f.filtro.acepta(it, hoy) }, hoy)
    return VistaOfertas(resultados, conteoFiltros, marcas)
}
