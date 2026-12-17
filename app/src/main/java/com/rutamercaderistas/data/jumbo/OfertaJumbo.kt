package com.rutamercaderistas.data.jumbo

import kotlinx.serialization.Serializable
import java.text.Normalizer
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

// Port de `OfertaJumbo.swift` (app iOS). Las fechas de vigencia son "yyyy-MM-dd" (ISO), así que se
// comparan como texto, igual que en iOS.

private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")
private val NO_ALFANUM = Regex("[^\\p{L}\\p{N}]+")
private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

/** Una promoción de Jumbo sobre un producto (`items[0].promotions[]` del payload de jumbo.cl). */
@Serializable
data class PromoJumbo(
    val tipo: Tipo,
    /** % (porcentaje) o total del pack (pack/llevaPaga); 0 en precio fijo. */
    val valor: Int,
    /** Precio por unidad ya con la promoción. */
    val precioUnidad: Int,
    /** Unidades que hay que llevar (1 salvo en packs). */
    val cantidad: Int,
    val paga: Int,
    val soloTarjetaCencosud: Boolean,
    val soloPrime: Boolean,
    /** Texto original (trae campaña y fechas). */
    val nombre: String,
    /** "yyyy-MM-dd"; vacío si el nombre no trae fechas. */
    val inicio: String,
    val fin: String,
) {
    @Serializable
    enum class Tipo {
        PRECIO_FIJO,   // "nominal": precio de oferta directo
        PORCENTAJE,    // "percentual": X % de descuento
        PACK,          // "mx": llevando N unidades, el total es `valor`
        LLEVA_PAGA,    // "mxn": lleva N, paga M (el total es `valor`)
    }

    /** Precio disponible para cualquier cliente. */
    val esPublica: Boolean get() = !soloTarjetaCencosud && !soloPrime

    fun vigente(hoy: String): Boolean =
        (inicio.isEmpty() || hoy >= inicio) && (fin.isEmpty() || hoy <= fin)

    /**
     * "24 nov – 3 ene 2027", "Hasta 3 ene", "Termina hoy" o "Termina mañana"; vacío si no trae fechas.
     * El año solo aparece cuando el fin cae fuera del año de `hoy`.
     */
    fun vigenciaTexto(hoy: String): String {
        if (fin.isEmpty()) return ""
        if (fin == hoy) return "Termina hoy"
        if (fin == diaSiguiente(hoy)) return "Termina mañana"
        val hasta = corta(fin, conAnio = fin.take(4) != hoy.take(4))
        if (inicio.isEmpty()) return "Hasta $hasta"
        return "${corta(inicio, conAnio = inicio.take(4) != fin.take(4))} – $hasta"
    }

    fun terminaPronto(hoy: String): Boolean = fin.isNotEmpty() && (fin == hoy || fin == diaSiguiente(hoy))

    val etiqueta: String
        get() {
            val base = when (tipo) {
                Tipo.PRECIO_FIJO -> OfertaJumbo.clp(precioUnidad)
                Tipo.PORCENTAJE -> "-$valor%"
                Tipo.PACK -> "$cantidad x ${OfertaJumbo.clp(valor)}"
                Tipo.LLEVA_PAGA -> "Lleva $cantidad, paga $paga"
            }
            return when {
                soloPrime -> "$base · Prime"
                soloTarjetaCencosud -> "$base · Tarjeta Cencosud"
                else -> base
            }
        }

    companion object {
        /** "2027-01-03" → "3 ene" (o "3 ene 2027"). */
        fun corta(iso: String, conAnio: Boolean): String {
            val p = iso.split("-").mapNotNull { it.toIntOrNull() }
            if (p.size != 3 || p[1] !in 1..12) return iso
            return "${p[2]} ${MESES[p[1] - 1]}" + if (conAnio) " ${p[0]}" else ""
        }

        private fun fecha(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()

        /** Días de calendario entre dos "yyyy-MM-dd" (negativo si `hasta` es anterior); null si no se leen. */
        fun dias(desde: String, hasta: String): Int? {
            val x = fecha(desde) ?: return null
            val y = fecha(hasta) ?: return null
            return ChronoUnit.DAYS.between(x, y).toInt()
        }

        fun diaSiguiente(iso: String): String = fecha(iso)?.plusDays(1)?.toString() ?: ""
    }
}

/** Producto de jumbo.cl con al menos una promoción. */
@Serializable
data class OfertaJumbo(
    val id: String,          // productId
    val sku: String,         // reference (código interno de Jumbo)
    val nombre: String,
    val marca: String,
    val url: String,
    val imagen: String,
    val precio: Int,         // precio de góndola con las promos directas
    val precioLista: Int,    // precio sin promoción
    val promos: List<PromoJumbo>,
    /** Nombre de la marca como figura en el rutero (distinto del de Jumbo, p. ej. "CASO Y CIA" / "Caso & Cia"). */
    val marcaRutero: String = "",
    /**
     * Cuándo la app la vio por primera vez (epoch ms). null: venía en la primera descarga (o la marca era nueva
     * en la ruta), así que no se sabe si es reciente.
     */
    val primeraVez: Long? = null,
) {
    /** Promociones vigentes hoy. */
    fun promosVigentes(hoy: String): List<PromoJumbo> = promos.filter { it.vigente(hoy) }

    /**
     * Sin fecha de término una promo no puede vencer sola: con una descarga vieja ya no se sabe si sigue.
     * Devuelve la oferta solo con las promos fechadas, o null si no le queda ninguna.
     */
    fun soloPromosConFecha(): OfertaJumbo? {
        val conFecha = promos.filter { it.fin.isNotEmpty() }
        return if (conFecha.isEmpty()) null else copy(promos = conFecha)
    }

    /** La promoción que define el precio mostrado: la pública más barata; si no hay, la primera vigente. */
    fun promoPrincipal(hoy: String): PromoJumbo? {
        val v = promosVigentes(hoy)
        return v.filter { it.esPublica }.minByOrNull { it.precioUnidad } ?: v.firstOrNull()
    }

    /**
     * La promoción principal empezó hace [dias] días o menos (hoy incluido). Si su nombre no trae fecha de
     * inicio, vale desde que la app la vio por primera vez.
     */
    fun esNueva(hoy: String, dias: Int = 2, ahora: Long = System.currentTimeMillis()): Boolean {
        val p = promoPrincipal(hoy) ?: return false
        if (p.inicio.isEmpty()) {
            val visto = primeraVez ?: return false
            return ahora - visto <= (dias + 1) * DIA_MS
        }
        val d = PromoJumbo.dias(p.inicio, hoy) ?: return false
        return d in 0..dias
    }

    /** Días que faltan para que termine la promoción principal (0 = hoy); null si no trae fecha. */
    fun diasParaTerminar(hoy: String): Int? {
        val p = promoPrincipal(hoy) ?: return null
        if (p.fin.isEmpty()) return null
        return PromoJumbo.dias(hoy, p.fin)
    }

    /**
     * Menor precio por unidad entre las promos públicas vigentes hoy; si no hay, el de góndola.
     * Si alguna promo ya venció, el precio de góndola de la descarga pudo salir de ella: no se usa de tope
     * (y sin promo pública vigente se cae al precio de lista).
     */
    fun mejorPrecioPublico(hoy: String): Int {
        val vigentes = promosVigentes(hoy)
        val hayVencidas = vigentes.size < promos.size
        val mejor = vigentes.filter { it.esPublica }.minOfOrNull { it.precioUnidad }
            ?: return if (hayVencidas) precioLista else precio
        return if (hayVencidas) mejor else minOf(mejor, precio)
    }

    /** % de ahorro del mejor precio público frente al precio de lista (0 si no hay). */
    fun ahorroPct(hoy: String): Int {
        val mejor = mejorPrecioPublico(hoy)
        if (precioLista <= 0 || mejor >= precioLista) return 0
        return ((precioLista - mejor).toDouble() / precioLista * 100).roundToInt()
    }

    companion object {
        private const val DIA_MS = 86_400_000L

        /** "$1.250" */
        fun clp(n: Int): String {
            val s = kotlin.math.abs(n).toString()
            val sb = StringBuilder()
            s.reversed().forEachIndexed { i, c ->
                if (i > 0 && i % 3 == 0) sb.append('.')
                sb.append(c)
            }
            return (if (n < 0) "-$" else "$") + sb.reverse()
        }
    }
}

/** Lo que se guarda en `jumbo-ofertas.json`. */
@Serializable
data class SnapshotJumbo(
    /** Epoch ms de la descarga. */
    val fecha: Long,
    val ofertas: List<OfertaJumbo>,
    /** Marcas del rutero con las que se buscó. */
    val marcasBuscadas: List<String>,
    /** Ofertas que informa el filtro de marcas de Jumbo para las marcas emparejadas; mide la cobertura. */
    val esperado: Int,
    /** Marcas que no se pudieron bajar esta vez: conservan las ofertas de la descarga anterior. */
    val marcasDesactualizadas: List<String> = emptyList(),
    /** Marcas que Jumbo lista con ofertas (para vincular a mano las que no emparejan por nombre). */
    val marcasJumbo: List<String> = emptyList(),
    /** Marcas del rutero que emparejaron con alguna de Jumbo. */
    val marcasEmparejadas: List<String> = emptyList(),
)

/** Una marca del filtro lateral de jumbo.cl con la cantidad de productos en oferta. */
data class MarcaJumbo(val nombre: String, val cantidad: Int)

/** Empareja las marcas del rutero ("CASO Y CIA") con las de Jumbo ("Caso & Cia"). */
object MarcasRutero {
    /** Sin tildes, mayúsculas, "&" como "Y" y sin signos: ["CASO", "Y", "CIA"]. */
    fun tokens(s: String): List<String> =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(DIACRITICS, "")
            .uppercase().replace("&", " Y ")
            .split(NO_ALFANUM).filter { it.isNotEmpty() }

    fun igual(a: String, b: String): Boolean {
        val x = tokens(a)
        return x.isNotEmpty() && x == tokens(b)
    }

    /**
     * Igual, o una contenida en la otra como palabras completas ("NAT NATURAL" en "Nat Natural Foods");
     * la contenida debe tener 5+ letras para no confundir siglas como "SUK" con "SUK Premium".
     */
    fun coincide(a: String, b: String): Boolean {
        val x = tokens(a)
        val y = tokens(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (x == y) return true
        val (corta, larga) = if (x.size <= y.size) x to y else y to x
        if (corta.size >= larga.size || corta.joinToString("").length < 5) return false
        return (0..larga.size - corta.size).any { larga.subList(it, it + corta.size) == corta }
    }

    data class Par(val jumbo: MarcaJumbo, val rutero: String)

    /**
     * Marcas de Jumbo con ofertas que corresponden a alguna marca del rutero. El vínculo manual (`alias`:
     * marca del rutero → marca de Jumbo) manda sobre el nombre.
     */
    fun emparejar(
        rutero: List<String>,
        jumbo: List<MarcaJumbo>,
        alias: Map<String, String> = emptyMap(),
    ): List<Par> = jumbo.mapNotNull { j ->
        val vinculada = rutero.firstOrNull { r -> alias[r]?.let { igual(it, j.nombre) } ?: false }
        (vinculada ?: rutero.firstOrNull { coincide(it, j.nombre) })?.let { Par(j, it) }
    }
}
