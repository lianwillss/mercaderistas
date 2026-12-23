package com.rutamercaderistas.data.xlsx

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/** Hoja del libro, en el orden de las pestañas. */
data class XlsxSheet(val name: String, val relId: String)

/** Celda presente en el XML. [value] ya trae resuelto el texto compartido. */
data class XlsxCell(val column: Int, val type: String, val value: String) {
    /** Contenido como texto, sin espacios sobrantes; los números enteros sin ".0". */
    fun text(): String {
        val raw = when (type) {
            "s", "str", "inlineStr" -> value.trim()
            "b" -> (value == "1").toString()
            "e" -> ""
            // Numérica: los códigos a veces vienen como número.
            else -> value.toDoubleOrNull()?.let { number ->
                if (number == number.toLong().toDouble()) number.toLong().toString() else number.toString()
            } ?: ""
        }
        // Quita el apóstrofe inicial que Excel usa como marcador de texto
        // (p. ej. "'7798147784442" → "7798147784442").
        return raw.trim().removePrefix("'")
    }
}

data class XlsxRow(val number: Int, val cells: List<XlsxCell>) {
    fun cell(column: Int): XlsxCell? = cells.firstOrNull { it.column == column }
}

/**
 * Lector mínimo de `.xlsx` (un ZIP con XML): hojas, textos compartidos y celdas.
 * Reemplaza a Apache POI, que pesaba varios MB en el APK. POI queda solo en los
 * tests: `XlsxParityTest` compara ambos con los catálogos que trae la app.
 */
class XlsxFile private constructor(
    private val part: (String) -> InputStream?,
    private val source: Closeable?,
) : Closeable {

    private class Relationship(val type: String, val target: String)

    private val workbookPath: String by lazy {
        relationships("_rels/.rels", baseDir = "").values
            .firstOrNull { it.type.endsWith("/officeDocument") }
            ?.target
            ?: "xl/workbook.xml"
    }

    private val workbookRelationships: Map<String, Relationship> by lazy {
        val dir = workbookPath.substringBeforeLast('/', "")
        val name = workbookPath.substringAfterLast('/')
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        relationships("${prefix}_rels/$name.rels", baseDir = dir)
    }

    val sheets: List<XlsxSheet> by lazy {
        val result = mutableListOf<XlsxSheet>()
        parse(workbookPath, object : DefaultHandler() {
            override fun startElement(uri: String, localName: String, qName: String, atts: Attributes) {
                if (qName.local() != "sheet") return
                val name = atts.getValue("name") ?: return
                // El id de relación va con prefijo (r:id); sheetId no lo tiene.
                val relId = (0 until atts.length)
                    .firstOrNull { atts.getQName(it).endsWith(":id") }
                    ?.let { atts.getValue(it) }
                    ?: return
                result.add(XlsxSheet(name, relId))
            }
        })
        result
    }

    val sharedStrings: List<String> by lazy {
        val path = workbookRelationships.values
            .firstOrNull { it.type.endsWith("/sharedStrings") }
            ?.target
        if (path == null) emptyList() else readSharedStrings(path)
    }

    fun openSheet(relId: String): InputStream {
        val target = requireNotNull(workbookRelationships[relId]) { "Hoja $relId sin relación" }.target
        return part(target) ?: throw IOException("No existe $target en el libro")
    }

    /** Filas presentes en la hoja, en orden. */
    fun rows(relId: String): List<XlsxRow> {
        val rows = mutableListOf<XlsxRow>()
        val strings = sharedStrings
        val handler = object : DefaultHandler() {
            private var cells = mutableListOf<XlsxCell>()
            private var rowNumber = 0
            private var column = -1
            private var type = ""
            private var value: StringBuilder? = null
            private var capturing = false
            private var phonetic = false

            override fun startElement(uri: String, localName: String, qName: String, atts: Attributes) {
                when (qName.local()) {
                    "row" -> {
                        rowNumber = atts.getValue("r")?.toIntOrNull() ?: (rowNumber + 1)
                        column = -1
                        cells = mutableListOf()
                    }
                    "c" -> {
                        column = atts.getValue("r")?.let(::columnOf) ?: (column + 1)
                        type = atts.getValue("t") ?: "n"
                        value = null
                    }
                    "v" -> {
                        value = StringBuilder()
                        capturing = true
                    }
                    "t" -> if (type == "inlineStr" && !phonetic) {
                        if (value == null) value = StringBuilder()
                        capturing = true
                    }
                    "rPh" -> phonetic = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (capturing) value?.append(ch, start, length)
            }

            override fun endElement(uri: String, localName: String, qName: String) {
                when (qName.local()) {
                    "v", "t" -> capturing = false
                    "rPh" -> phonetic = false
                    "c" -> cells.add(toCell(column, type, value?.toString(), strings))
                    "row" -> rows.add(XlsxRow(rowNumber, cells.sortedBy { it.column }))
                }
            }
        }
        openSheet(relId).use { parse(it, handler) }
        return rows.sortedBy { it.number }
    }

    override fun close() {
        source?.close()
    }

    private fun toCell(column: Int, type: String, raw: String?, strings: List<String>): XlsxCell = when {
        raw == null -> XlsxCell(column, "n", "")
        type == "s" -> XlsxCell(column, type, raw.toIntOrNull()?.let { strings.getOrNull(it) } ?: "")
        type == "str" || type == "inlineStr" -> XlsxCell(column, type, decodeEscapes(raw))
        else -> XlsxCell(column, type, raw)
    }

    private fun readSharedStrings(path: String): List<String> {
        val result = mutableListOf<String>()
        parse(path, object : DefaultHandler() {
            private val plain = StringBuilder()
            private val runs = StringBuilder()
            private var hasRuns = false
            private var inRun = false
            private var phonetic = false
            private var capturing = false

            override fun startElement(uri: String, localName: String, qName: String, atts: Attributes) {
                when (qName.local()) {
                    "si" -> {
                        plain.setLength(0)
                        runs.setLength(0)
                        hasRuns = false
                    }
                    "r" -> {
                        inRun = true
                        hasRuns = true
                    }
                    "rPh" -> phonetic = true
                    "t" -> capturing = !phonetic
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (capturing) (if (inRun) runs else plain).append(ch, start, length)
            }

            override fun endElement(uri: String, localName: String, qName: String) {
                when (qName.local()) {
                    "t" -> capturing = false
                    "r" -> inRun = false
                    "rPh" -> phonetic = false
                    "si" -> result.add(decodeEscapes((if (hasRuns) runs else plain).toString()))
                }
            }
        })
        return result
    }

    private fun relationships(path: String, baseDir: String): Map<String, Relationship> {
        val result = LinkedHashMap<String, Relationship>()
        part(path)?.use { stream ->
            parse(stream, object : DefaultHandler() {
                override fun startElement(uri: String, localName: String, qName: String, atts: Attributes) {
                    if (qName.local() != "Relationship") return
                    val id = atts.getValue("Id") ?: return
                    val target = atts.getValue("Target") ?: return
                    result[id] = Relationship(atts.getValue("Type").orEmpty(), resolve(baseDir, target))
                }
            })
        }
        return result
    }

    private fun parse(path: String, handler: DefaultHandler) {
        val stream = part(path) ?: throw IOException("No existe $path en el libro")
        stream.use { parse(it, handler) }
    }

    private fun parse(stream: InputStream, handler: DefaultHandler) {
        SAXParserFactory.newInstance().newSAXParser().xmlReader.apply {
            contentHandler = handler
            parse(InputSource(stream))
        }
    }

    companion object {
        private val ESCAPE_REGEX = Regex("_x([0-9A-Fa-f]{4})_")

        /** Acceso aleatorio sobre un archivo en disco. */
        fun open(file: File): XlsxFile {
            val zip = ZipFile(file)
            return try {
                val entries = zip.entries().asSequence().associateBy { it.name.lowercase() }
                XlsxFile({ path -> entries[path.lowercase()]?.let(zip::getInputStream) }, zip).checked()
            } catch (e: Exception) {
                zip.close()
                throw e
            }
        }

        /** Lee el libro completo desde un stream (assets); solo guarda los XML. */
        fun read(input: InputStream): XlsxFile {
            val entries = HashMap<String, ByteArray>()
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.lowercase()
                    if (name.endsWith(".xml") || name.endsWith(".rels")) entries[name] = zip.readBytes()
                }
            }
            return XlsxFile({ path -> entries[path.lowercase()]?.inputStream() }, null).checked()
        }

        private fun XlsxFile.checked(): XlsxFile {
            // Sin índice de tipos no es un paquete Office (POI tampoco lo abría).
            val isPackage = part("[Content_Types].xml")?.use { true } ?: false
            if (!isPackage || sheets.isEmpty()) throw IOException("El archivo no es un libro de Excel válido")
            return this
        }

        private fun String.local(): String = substringAfter(':')

        /** Columna 0-based de una referencia como "AB12". */
        private fun columnOf(reference: String): Int {
            var result = 0
            for (ch in reference) {
                if (!ch.isLetter()) break
                result = result * 26 + (ch.uppercaseChar() - 'A' + 1)
            }
            return result - 1
        }

        /** Excel guarda algunos caracteres como `_x000D_`. */
        private fun decodeEscapes(value: String): String =
            if (!value.contains("_x")) value
            else ESCAPE_REGEX.replace(value) { it.groupValues[1].toInt(16).toChar().toString() }

        private fun resolve(baseDir: String, target: String): String {
            if (target.startsWith("/")) return target.drop(1)
            val parts = ArrayDeque<String>()
            if (baseDir.isNotEmpty()) parts.addAll(baseDir.split('/'))
            for (segment in target.split('/')) {
                when (segment) {
                    "", "." -> Unit
                    ".." -> parts.removeLastOrNull()
                    else -> parts.addLast(segment)
                }
            }
            return parts.joinToString("/")
        }
    }
}
