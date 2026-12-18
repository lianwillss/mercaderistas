package com.rutamercaderistas.domain.model

data class ChainInfo(
    val name: String,
    val prefixes: List<String> = emptyList(),
    val codes: List<String> = emptyList(),
    val colorHex: Long = 0xFF6B7280,
)

private val ALL_CHAINS = listOf(
    ChainInfo("JUMBO", prefixes = listOf("JUMBO"), codes = listOf("J"), colorHex = 0xFF065F46),
    ChainInfo("SANTA ISABEL", prefixes = listOf("SANTA ISABEL", "STA ISABEL", "STA"), codes = listOf("N"), colorHex = 0xFFDC2626),
    ChainInfo("LIDER", prefixes = listOf("LIDER", "WALMART"), codes = listOf("EX", "HI"), colorHex = 0xFF16A34A),
    ChainInfo("TOTTUS", prefixes = listOf("TOTTUS"), codes = listOf("TT"), colorHex = 0xFF059669),
    ChainInfo("UNIMARC", prefixes = listOf("UNIMARC"), codes = listOf("UN"), colorHex = 0xFFDC2626),
    ChainInfo("PARIS", prefixes = listOf("PARIS"), codes = listOf("PP"), colorHex = 0xFFEAB308),
    ChainInfo("FALABELLA", prefixes = listOf("FALABELLA"), codes = listOf("FA"), colorHex = 0xFFEC4899),
    ChainInfo("ALVI", prefixes = listOf("ALVI"), codes = listOf("AL"), colorHex = 0xFF3B82F6),
    ChainInfo("PRONTO", prefixes = listOf("PRONTO"), codes = listOf("CO"), colorHex = 0xFF8B5CF6),
    ChainInfo("CENCOSUD", prefixes = listOf("CENCOSUD"), colorHex = 0xFF1A56DB),
    ChainInfo("SPID", prefixes = listOf("SPID")),
    ChainInfo("EASY", prefixes = listOf("EASY")),
)

val codeToChain: Map<String, String> = ALL_CHAINS
    .flatMap { chain -> chain.codes.map { it to chain.name } }
    .toMap()

val chainColorsHex: Map<String, Long> = ALL_CHAINS
    .filter { it.colorHex != 0xFF6B7280L }
    .associate { it.name to it.colorHex }

// Tonos oscuros accesibles (AA >= 4.5:1 sobre fondos claros) para texto de cadenas
val chainTextColorsHex: Map<String, Long> = ALL_CHAINS
    .filter { it.colorHex != 0xFF6B7280L }
    .associate { it.name to chainTextColorHex(it.colorHex) }

private fun chainTextColorHex(colorHex: Long): Long {
    return when (colorHex) {
        0xFF065F46L, 0xFF059669L -> 0xFF065F46L
        0xFFDC2626L -> 0xFFB91C1CL
        0xFF16A34AL -> 0xFF166534L
        0xFFEAB308L -> 0xFF854D0EL
        0xFFEC4899L -> 0xFFBE185DL
        0xFF3B82F6L -> 0xFF1D4ED8L
        0xFF8B5CF6L -> 0xFF6D28D9L
        0xFF1A56DBL -> 0xFF1E40AFL
        else -> 0xFF44403CL
    }
}

private val chainPrefixIndex: List<Pair<String, String>> = ALL_CHAINS
    .flatMap { chain -> chain.prefixes.map { it to chain.name } }

fun effectiveChain(cadena: String, formato: String): String =
    formato.ifBlank { cadena }

fun normalizeChain(chain: String): String {
    val c = chain.trim().uppercase()
    val coded = codeToChain[c]
    if (coded != null) return coded
    for ((code, name) in codeToChain) {
        if (c.length > code.length && c.startsWith(code) && c[code.length].isDigit()) {
            return name
        }
    }
    for ((prefix, name) in chainPrefixIndex) {
        if (c.startsWith(prefix)) return name
    }
    return c
}
