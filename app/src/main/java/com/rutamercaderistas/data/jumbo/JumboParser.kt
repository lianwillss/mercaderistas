package com.rutamercaderistas.data.jumbo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

// Port de `JumboParser.swift`. Código puro: no toca la red.

private const val AGUJA_PUSH = "self.__next_f.push([1,\""
private const val AGUJA_PRODUCTO = "\"product\":{\"productId\":"
private val PAGINA_REGEX = Regex("\"page\":(\\d+)")
private val VIGENCIA_REGEX = Regex("(\\d{2})(\\d{2})(\\d{4}) AL (\\d{2})(\\d{2})(\\d{4})")
private val JSON = Json { ignoreUnknownKeys = true }

/**
 * Lee los productos que jumbo.cl (Next.js) incrusta en el HTML de cada listado:
 * `self.__next_f.push([1,"…"])` concatenados forman el payload RSC, y ahí cada tarjeta lleva
 * `"product":{"productId":…,"items":[{"price":…,"listPrice":…,"promotions":[…]}]}`.
 */
object JumboParser {

    data class Pagina(
        /** Productos con al menos una promoción vigente (sin repetir). */
        val ofertas: List<OfertaJumbo>,
        /** Todos los productos que traía la página, con o sin promoción. */
        val productos: Int,
        /** Última página del paginador (solo se lee en el listado). */
        val totalPaginas: Int?,
        /** Filtro lateral "Marcas": cada marca con sus productos en oferta (vacío en páginas sin filtro). */
        val marcas: List<MarcaJumbo>,
    )

    /**
     * null si el HTML no trae el payload (el sitio cambió o es una página de error): no es lo mismo que "sin ofertas".
     * Con payload pero sin productos (búsqueda sin resultados) devuelve una página vacía.
     */
    fun parsear(html: String, hoy: String): Pagina? {
        val payload = unirPayload(html)
        if (payload.isEmpty()) return null
        val vistos = HashSet<String>()
        val ofertas = ArrayList<OfertaJumbo>()
        for (c in productosCrudos(payload)) {
            if (!vistos.add(c.productId)) continue
            c.aOferta(hoy)?.let { ofertas.add(it) }
        }
        return Pagina(ofertas, vistos.size, totalPaginas(payload), marcasDelFiltro(payload))
    }

    // ── Payload RSC ────────────────────────────────────────────────

    /** Concatena y des-escapa el contenido de cada `self.__next_f.push([1,"…"])`. */
    fun unirPayload(html: String): String {
        val salida = StringBuilder()
        var desde = 0
        while (true) {
            val i = html.indexOf(AGUJA_PUSH, desde)
            if (i < 0) break
            val ini = i + AGUJA_PUSH.length
            var j = ini
            // La comilla sin escapar cierra el literal.
            while (j < html.length && html[j] != '"') j += if (html[j] == '\\') 2 else 1
            if (j >= html.length) break
            runCatching {
                JSON.parseToJsonElement("\"" + html.substring(ini, j) + "\"").jsonPrimitive.content
            }.getOrNull()?.let { salida.append(it) }
            desde = j + 1
        }
        return salida.toString()
    }

    private fun productosCrudos(payload: String): List<Crudo> {
        val salida = ArrayList<Crudo>()
        var desde = 0
        while (true) {
            val r = payload.indexOf(AGUJA_PRODUCTO, desde)
            if (r < 0) break
            val ini = r + 10 // la "{" tras `"product":`
            val fin = cierre(payload, ini) ?: break
            runCatching { JSON.decodeFromString<Crudo>(payload.substring(ini, fin + 1)) }
                .getOrNull()?.let { salida.add(it) }
            desde = fin + 1
        }
        return salida
    }

    /** Índice del "}" o "]" que cierra el objeto o arreglo que abre en `desde`, respetando cadenas JSON. */
    private fun cierre(s: String, desde: Int): Int? {
        var nivel = 0
        var enCadena = false
        var i = desde
        while (i < s.length) {
            val c = s[i]
            if (enCadena) {
                if (c == '\\') i++ else if (c == '"') enCadena = false
            } else if (c == '"') {
                enCadena = true
            } else if (c == '{' || c == '[') {
                nivel++
            } else if (c == '}' || c == ']') {
                nivel--
                if (nivel == 0) return i
            }
            i++
        }
        return null
    }

    // ── Paginador y filtro de marcas ───────────────────────────────

    private fun totalPaginas(t: String): Int? {
        val marca = "\"pageLinks\":["
        val ini = t.indexOf(marca)
        if (ini < 0) return null
        val desde = ini + marca.length
        val fin = t.indexOf(']', desde)
        if (fin < 0) return null
        return PAGINA_REGEX.findAll(t.substring(desde, fin)).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull()
    }

    @Serializable
    private class Faceta(val value: String, val quantity: Int)

    /** `"label":"Marcas","key":"brand",…,"values":[{"displayName":…,"value":"Colun","quantity":120},…]` */
    private fun marcasDelFiltro(p: String): List<MarcaJumbo> {
        val clave = "\"key\":\"brand\""
        val k = p.indexOf(clave)
        if (k < 0) return emptyList()
        val kFin = k + clave.length
        val valores = "\"values\":["
        val rel = p.substring(kFin, minOf(kFin + 200, p.length)).indexOf(valores)
        if (rel < 0) return emptyList()
        val abre = kFin + rel + valores.length - 1
        val fin = cierre(p, abre) ?: return emptyList()
        val lista = runCatching { JSON.decodeFromString<List<Faceta>>(p.substring(abre, fin + 1)) }
            .getOrNull() ?: return emptyList()
        return lista.map { MarcaJumbo(it.value, it.quantity) }
    }

    // ── Forma cruda del payload ────────────────────────────────────

    @Serializable
    private class Crudo(
        val productId: String,
        val reference: String? = null,
        val slug: String,
        val brand: String? = null,
        val items: List<Item> = emptyList(),
    ) {
        @Serializable
        class Item(
            val name: String? = null,
            val price: Double? = null,
            val listPrice: Double? = null,
            val images: List<String>? = null,
            val promotions: List<Promo>? = null,
        )

        @Serializable
        class Promo(
            val name: String? = null,
            val type: String,
            val value: Double? = null,
            val unitPrice: Double? = null,
            val mQuantity: Int? = null,
            val nQuantity: Int? = null,
            val paymentMethods: String? = null,
            val userProperties: String? = null,
        ) {
            fun aPromo(): PromoJumbo? {
                val tipo = when (type) {
                    "nominal" -> PromoJumbo.Tipo.PRECIO_FIJO
                    "percentual" -> PromoJumbo.Tipo.PORCENTAJE
                    "mx" -> PromoJumbo.Tipo.PACK
                    "mxn" -> PromoJumbo.Tipo.LLEVA_PAGA
                    else -> return null
                }
                val unidad = unitPrice?.takeIf { it > 0 } ?: return null
                val cantidad = maxOf(mQuantity ?: 1, 1)
                val texto = name.orEmpty()
                val v = vigencia(texto)
                return PromoJumbo(
                    tipo = tipo,
                    valor = (value ?: 0.0).roundToInt(),
                    precioUnidad = unidad.roundToInt(),
                    cantidad = cantidad,
                    paga = if (tipo == PromoJumbo.Tipo.LLEVA_PAGA) (nQuantity ?: cantidad) else cantidad,
                    soloTarjetaCencosud = paymentMethods == "CENCOSUD_CARD",
                    soloPrime = userProperties == "PRIME_USER",
                    nombre = texto,
                    inicio = v?.first.orEmpty(),
                    fin = v?.second.orEmpty(),
                )
            }
        }

        fun aOferta(hoy: String): OfertaJumbo? {
            val item = items.firstOrNull() ?: return null
            val precio = item.price?.takeIf { it > 0 } ?: return null
            val nombre = item.name ?: return null
            val promos = item.promotions.orEmpty().mapNotNull { it.aPromo() }.filter { it.vigente(hoy) }
            if (promos.isEmpty()) return null
            return OfertaJumbo(
                id = productId,
                sku = reference.orEmpty(),
                nombre = nombre,
                marca = brand.orEmpty(),
                url = "https://www.jumbo.cl/$slug/p",
                imagen = item.images?.firstOrNull().orEmpty(),
                precio = precio.roundToInt(),
                precioLista = (item.listPrice ?: precio).roundToInt(),
                promos = promos,
            )
        }
    }

    /** "… 24112026 AL 03012027" → ("2026-11-24", "2027-01-03"). */
    fun vigencia(nombre: String): Pair<String, String>? {
        val m = VIGENCIA_REGEX.findAll(nombre).lastOrNull() ?: return null
        val g = m.groupValues
        return "${g[3]}-${g[2]}-${g[1]}" to "${g[6]}-${g[5]}-${g[4]}"
    }
}
