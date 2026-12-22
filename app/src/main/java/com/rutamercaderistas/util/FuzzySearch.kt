package com.rutamercaderistas.util

import com.rutamercaderistas.domain.model.effectiveChain
import com.rutamercaderistas.domain.model.normalizeChain
import com.rutamercaderistas.domain.model.ClienteInfo
import com.rutamercaderistas.domain.model.DiaSemana
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.data.ean.compactNorm
import com.rutamercaderistas.data.ean.normalizeSearch

/**
 * Coincidencia difusa tolerante a errores de tipeo y acentos.
 * Normaliza con [normalizeSearch] (minúsculas, sin acentos, conserva espacios).
 * Un local coincide si el texto normalizado contiene la query completa, o bien
 * cada token de la query tiene a su vez un token cercano en el texto objetivo.
 */
fun fuzzyMatches(query: String, target: String): Boolean {
    val q = normalizeSearch(query)
    if (q.isBlank()) return true
    val t = normalizeSearch(target)
    if (t.isBlank()) return false
    if (t.contains(q)) return true
    // Coincidencia compacta (sin espacios) para tolerar "supermercado" vs "super mercado".
    if (compactNorm(t).contains(compactNorm(q))) return true

    val qTokens = q.split(TOKEN_SPLIT)
    val tTokens = t.split(TOKEN_SPLIT)
    if (qTokens.isEmpty()) return true

    return qTokens.all { qt -> tTokens.any { tt -> tokenFuzzy(qt, tt) } }
}

private val TOKEN_SPLIT = Regex("\\s+")

private fun tokenFuzzy(qt: String, tt: String): Boolean {
    if (qt.isEmpty()) return true
    if (qt == tt) return true
    if (tt.contains(qt) && qt.length >= 3) return true
    if (tt.startsWith(qt) && qt.length >= 3) return true
    // Los números no admiten errores: "1759" y "1795" son direcciones distintas.
    if (qt.any(Char::isDigit)) return false
    // Errores de tipeo: distancia de edición pequeña respecto al largo del token.
    val maxDist = if (qt.length <= 3) 0 else if (qt.length <= 6) 1 else 2
    return levenshtein(qt, tt) <= maxDist
}

/**
 * Alias de cadena del lado query: lo que el usuario escribe vs el nombre
 * canónico (sisa → santa isabel, walmart → lider).
 */
private val CHAIN_QUERY_ALIASES = mapOf(
    "sisa" to "santa isabel",
    "sta" to "santa isabel",
    "walmart" to "lider",
)

// Un Regex por alias, compilado una vez (antes se compilaba en cada búsqueda).
private val CHAIN_ALIAS_REGEXES: List<Pair<Regex, String>> = CHAIN_QUERY_ALIASES
    .map { (alias, canonical) -> Regex("\\b" + Regex.escape(alias) + "\\b") to canonical }

private fun expandChainAliases(query: String): String {
    var q = normalizeSearch(query)
    for ((pattern, canonical) in CHAIN_ALIAS_REGEXES) {
        q = q.replace(pattern, canonical)
    }
    return q
}

private val NO_ALFANUMERICO = Regex("[^\\p{L}\\p{N}]+")
private val VIAS_DE_CALLE = setOf("av", "avda", "avenida", "calle", "camino", "cmno", "cmo", "pasaje")

private fun palabras(s: String): List<String> =
    normalizeSearch(s).split(NO_ALFANUMERICO).filter { it.isNotEmpty() }

/** Cada palabra buscada inicia una palabra del local (con números, basta que la contenga). */
private fun contienePalabras(consulta: List<String>, campos: List<List<String>>): Boolean {
    if (consulta.isEmpty()) return false
    // Una sola palabra también vale pegada: "bymaria" = "By María".
    if (consulta.size == 1 && campos.any { c ->
            c.indices.any { c.subList(it, c.size).joinToString("").startsWith(consulta[0]) }
        }
    ) return true
    return consulta.all { q ->
        val conNumero = q.any(Char::isDigit)
        campos.any { c -> c.any { if (conNumero) q in it else it.startsWith(q) } }
    }
}

/**
 * Por niveles, cada uno solo si el anterior no aplica: comuna → palabras exactas →
 * con errores de tipeo. Mezclarlos traía locales de otras comunas.
 */
private fun buscar(
    consultas: List<String>,
    locales: List<LocalDelDia>,
    campos: (LocalDelDia) -> List<String>,
): List<LocalDelDia> {
    val comunas = locales.mapTo(mutableSetOf()) { Comunas.clave(it.comuna) }.apply { remove("") }
    val entera = Comunas.clave(consultas[0])
    if (entera in comunas) return locales.filter { Comunas.esDe(it, entera) }

    val buscadas = consultas.map(::palabras)
    val exactos = locales.filter { local ->
        val c = campos(local).map(::palabras)
        buscadas.any { contienePalabras(it, c) }
    }
    if (exactos.isEmpty()) {
        return locales.filter { local ->
            val texto = campos(local).joinToString(" ")
            consultas.any { fuzzyMatches(it, texto) }
        }
    }
    // "jumbo las condes" termina en comuna y se acota a ella; "av las condes" es una calle.
    val p = buscadas[0]
    for (i in 1 until p.size) {
        if (p[i - 1] in VIAS_DE_CALLE) continue
        val comuna = Comunas.clave(p.subList(i, p.size).joinToString(" "))
        if (comuna !in comunas) continue
        return exactos.filter { Comunas.esDe(it, comuna) }.ifEmpty { exactos }
    }
    return exactos
}

/** Filtro de la pestaña Locales: nombre, código, dirección, comuna y marcas. */
fun searchLocales(query: String, locales: List<LocalDelDia>): List<LocalDelDia> =
    if (query.isBlank()) locales
    else buscar(listOf(query), locales) { l ->
        listOf(l.local, l.codigo, l.direccion, l.comuna) + l.clientes.map { it.nombre }
    }

/**
 * Ranking de locales para la búsqueda global: código exacto (con ceros
 * tolerados) > nombre exacto > resto. También matchea por cadena
 * (jumbo, sisa/santa isabel, lider/walmart, unimarc, alvi, etc.)
 * usando la cadena normalizada. Función pura, testeable.
 */
fun rankLocales(query: String, locales: List<LocalDelDia>): List<LocalDelDia> {
    if (query.isBlank()) return emptyList()
    val qLower = query.lowercase()
    val encontrados = buscar(listOf(query, expandChainAliases(query)), locales) { l ->
        listOf(l.local, l.codigo, l.direccion, l.comuna, l.cadena, l.formato, localeChain(l)) +
            l.clientes.map { it.nombre }
    }
    return encontrados.sortedBy { local ->
        val codeHit = local.codigo.lowercase().trimStart('0').contains(qLower.trimStart('0')) ||
            local.codigo.lowercase().contains(qLower)
        when {
            codeHit && query.any { it.isDigit() } -> 0
            local.local.lowercase().contains(qLower) -> 1
            else -> 2
        }
    }
}

/** Cadena normalizada de un local para filtros (Jumbo, Lider, ...). */
fun localeChain(local: LocalDelDia): String =
    normalizeChain(effectiveChain(local.cadena, local.formato))

/**
 * Marcas de un local que coinciden con la query (misma lógica difusa del
 * buscador). Máximo [limit], en orden de aparición. Puro y testeable.
 */
fun matchedBrands(
    local: LocalDelDia,
    query: String,
    limit: Int = 2,
): List<ClienteInfo> {
    val q = query.trim()
    if (q.length < 2) return emptyList()
    return local.clientes
        .distinctBy { it.nombre }
        .filter { fuzzyMatches(q, it.nombre) }
        .take(limit)
}

/** Una marca coincidente y los locales que la llevan (ya filtrados por día). */
data class BrandSection(
    val brand: String,
    val locales: List<LocalDelDia>,
)

/**
 * Agrupa los resultados por marca coincidente para mostrarlos en secciones.
 * Solo marcas (no nombres de local); orden por cantidad desc y nombre.
 * Con [day], cada sección conserva los locales que llevan la marca ese día.
 * Vacío si la query no pega en ninguna marca → la UI muestra lista plana.
 * Puro y testeable.
 */
fun brandSections(
    query: String,
    locales: List<LocalDelDia>,
    day: DiaSemana? = null,
): List<BrandSection> {
    if (query.trim().length < 2) return emptyList()
    val byBrand = linkedMapOf<String, MutableList<LocalDelDia>>()
    for (local in locales) {
        for (b in matchedBrands(local, query, limit = Int.MAX_VALUE)) {
            if (day != null && local.marcasDias[b.nombre]?.contains(day) != true) continue
            byBrand.getOrPut(b.nombre) { mutableListOf() }.add(local)
        }
    }
    return byBrand.entries
        .sortedWith(compareByDescending<Map.Entry<String, List<LocalDelDia>>> { it.value.size }.thenBy { it.key })
        .map { (brand, ls) -> BrandSection(brand, ls.sortedBy { it.codigo }) }
}

/** Filtra por cadena. Función pura, testeable. */
fun filterLocales(locales: List<LocalDelDia>, chain: String?): List<LocalDelDia> =
    locales.filter { local -> chain == null || localeChain(local) == chain }

fun levenshtein(lhs: CharSequence, rhs: CharSequence): Int {
    val lp = lhs.length
    val rp = rhs.length
    var cost = IntArray(rp + 1) { it }
    for (i in 1..lp) {
        var prevDiag = cost[0]
        cost[0] = i
        for (j in 1..rp) {
            val temp = cost[j]
            cost[j] = minOf(
                cost[j] + 1,
                cost[j - 1] + 1,
                prevDiag + if (lhs[i - 1] == rhs[j - 1]) 0 else 1,
            )
            prevDiag = temp
        }
    }
    return cost[rp]
}
