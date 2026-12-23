package com.rutamercaderistas.pdf

import com.rutamercaderistas.util.cleanBrand
import com.rutamercaderistas.util.normalizeMarca

// Compilados una vez: paginas() corre por cada marca de la lista.
private val NAME_PARTS = Regex("""\s+[-–]\s+|[/+,;|()]""")
private val WORDS = Regex("""\s+""")

/**
 * Índice del manual de marcas (`manual/manual_marcas.pdf`, MANUAL 4.0, que se
 * descarga aparte del APK): en qué página empieza cada marca. Kotlin puro, para
 * probarlo en JVM; abrir el PDF es cosa de [BrandReference].
 *
 * Una marca abarca desde su página hasta la anterior a la siguiente ficha del
 * manual. Las páginas salen de la capa de texto del PDF: si el manual cambia,
 * hay que revisar [brandPages] y [TOTAL_PAGES] (`ManualIndexTest` compara el
 * total con el PDF real).
 */
object ManualIndex {
    /** Páginas del manual empaquetado. */
    const val TOTAL_PAGES = 115

    // Página inicial (1-based) por nombre. Varios nombres pueden apuntar a la
    // misma ficha: sub-marcas de un proveedor (JUMEX en CASO Y CIA) o variantes
    // de escritura.
    private val brandPages = mapOf(
        "ABEJA DORADA" to 8, "ALUSWEET" to 9, "TAGATOSA" to 10, "ASMODEE" to 11,
        "BAGNO" to 16, "BESHOS" to 19, "BIGU" to 20,
        "BREDEN MASTER" to 24, "BREDEN" to 24, "BY MARIA" to 26, "CALIFORNIA" to 27, "CALLAQUI" to 28,
        "CASO Y CIA" to 32, "JUMEX" to 32, "SCRUB" to 32, "SCRUB DADDY" to 32,
        "SUPERZINGS" to 32, "APPLIED NUTRITION" to 32,
        "CINNABON" to 45, "COMERCIAL SZ" to 46, "ETNIKER" to 46,
        "CORRALES DEL SUR" to 47, "CUK" to 51,
        "DEJAPOO" to 56, "DERAIZ" to 57, "DU SOLEIL" to 60,
        "ECOCULTIVA" to 62, "EL GAJO" to 63, "EVERSKIN" to 64,
        "FROZT" to 65, "GLARE" to 66,
        "GLOBAL RETAIL" to 67, "GRANA" to 69,
        "JAPI JANE" to 71, "KOBBO" to 72, "LOLA" to 72,
        "LA CABRESA" to 75, "LA FERMENTISTA" to 76, "FERMENTISTA" to 76,
        "LOVE CO" to 77, "LOVE & CO" to 77,
        "MAILEMU" to 79, "MAILEMU MIEL" to 79,
        "MANADA" to 80,
        "MENESS" to 81,
        "MIEL TRAPENSE" to 82, "MIEL TRAPENSES" to 82, "TRAPENSE" to 82, "MORETTA WINES" to 83, "MORETTA" to 83,
        "NAT NATURAL" to 84,
        "OLIMPIA" to 86, "FRANUI" to 86,
        "PAT POT" to 87, "PATPOT CHIP" to 87, "PATPOT CHIPS" to 87, "PEPILU" to 88,
        "PROPAL" to 89,
        "QUINTAL" to 90,
        "SOHO" to 92, "SUK" to 95,
        "TALLOW" to 98, "THE POWER OF FOOD" to 99, "TNOGAL" to 100,
        "UP WINE" to 102,
        "VEG MONKEY" to 103,
        "WANKUN" to 104, "WILD LAMA" to 105,
        // Colección Jumbo, añadida al final del manual.
        "AMAMANTAS" to 108,
    )

    // Fichas de marcas dadas de baja (BERRY SUR, pág. 18): siguen impresas en el
    // PDF, así que cortan el rango de la marca anterior pero no se ofrecen.
    private val excludedPages = setOf(18)

    private val startByName: Map<String, Int> = brandPages.mapKeys { it.key.normalizeMarca() }

    private val boundaries: List<Int> = (brandPages.values + excludedPages).distinct().sorted()

    /**
     * Páginas (1-based, ambas incluidas) de la ficha de [marca], o null si el
     * manual no la trae.
     */
    fun paginas(marca: String): IntRange? {
        val start = inicio(marca) ?: return null
        val end = boundaries.firstOrNull { it > start }?.minus(1) ?: TOTAL_PAGES
        return start..end
    }

    private fun inicio(marca: String): Int? {
        startByName[marca.cleanBrand()]?.let { return it }
        // "CUK - Premium" o "OLIMPIA / FRANUI": vale la primera parte conocida.
        val partes = marca.split(NAME_PARTS)
        if (partes.size > 1) {
            partes.firstNotNullOfOrNull { startByName[it.cleanBrand()] }?.let { return it }
        }
        // "SUK Kids": se acorta por la cola hasta dar con una marca del manual.
        val palabras = marca.replace("⭐", " ").trim().split(WORDS)
        for (n in palabras.size - 1 downTo 1) {
            startByName[palabras.take(n).joinToString(" ").normalizeMarca()]?.let { return it }
        }
        return null
    }
}
