package com.rutamercaderistas.data.xlsx

import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.xssf.usermodel.XSSFRichTextString
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** El lector propio debe leer lo mismo que Apache POI, que la app usaba antes. */
class XlsxParityTest {

    private data class Hoja(val nombre: String, val filas: List<Pair<Int, Map<Int, String>>>)

    @Test
    fun catalogosDeLaApp_seLeenIgualQueConPoi() {
        val catalogos = File("src/main/assets").listFiles { f -> f.name.endsWith(".xlsx") }!!.sorted()
        assertTrue(catalogos.isNotEmpty())
        catalogos.forEach(::assertMismaLectura)
    }

    @Test
    fun casosDificiles_seLeenIgualQueConPoi() {
        val wb = XSSFWorkbook()
        wb.createSheet("Resumen").createRow(3).createCell(2).setCellValue("Marca: X")
        val hoja = wb.createSheet("DATA")
        val rico = XSSFRichTextString("Texto ").apply { append("con formato", wb.createFont().apply { bold = true }) }
        hoja.createRow(0).apply {
            createCell(0).setCellValue("EAN")
            createCell(1).setCellValue("Descripción & <marca>")
            createCell(30).setCellValue("Columna lejana")
        }
        hoja.createRow(5).apply {
            createCell(0).setCellValue(7802920000000.0)
            createCell(1).setCellValue(rico)
            createCell(2).setCellValue("  'con apóstrofe  ")
            createCell(3).setCellValue(1.5)
            createCell(4).setCellValue(true)
            createCell(5).setCellValue("línea 1\r\nlínea 2 _x0041_")
            createCell(6)
            createCell(7).setCellValue("repetido")
            createCell(8).setCellValue("repetido")
        }
        val archivo = File.createTempFile("casos", ".xlsx").apply { deleteOnExit() }
        archivo.outputStream().use(wb::write)
        wb.close()

        assertMismaLectura(archivo)
    }

    private fun assertMismaLectura(archivo: File) {
        val esperado = leerConPoi(archivo)
        assertEquals(archivo.name, esperado, leer(XlsxFile.open(archivo)))
        assertEquals(archivo.name, esperado, leer(XlsxFile.read(archivo.inputStream())))
    }

    private fun leer(xlsx: XlsxFile): List<Hoja> = xlsx.use {
        it.sheets.map { sheet ->
            Hoja(
                sheet.name,
                it.rows(sheet.relId).map { row ->
                    row.number to row.cells.associate { c -> c.column to c.text() }.filterValues(String::isNotEmpty)
                },
            )
        }
    }

    private fun leerConPoi(archivo: File): List<Hoja> = XSSFWorkbook(archivo.inputStream()).use { wb ->
        (0 until wb.numberOfSheets).map { i ->
            val sheet = wb.getSheetAt(i)
            Hoja(
                sheet.sheetName,
                sheet.map { row ->
                    row.rowNum + 1 to row.associate { c -> c.columnIndex to texto(c) }.filterValues(String::isNotEmpty)
                },
            )
        }
    }

    private fun texto(celda: Cell): String {
        val tipo = if (celda.cellType == CellType.FORMULA) celda.cachedFormulaResultType else celda.cellType
        val crudo = when (tipo) {
            CellType.STRING -> celda.stringCellValue.trim()
            CellType.NUMERIC -> celda.numericCellValue.let { n ->
                if (n == n.toLong().toDouble()) n.toLong().toString() else n.toString()
            }
            CellType.BOOLEAN -> celda.booleanCellValue.toString()
            else -> ""
        }
        return crudo.trim().removePrefix("'")
    }
}
