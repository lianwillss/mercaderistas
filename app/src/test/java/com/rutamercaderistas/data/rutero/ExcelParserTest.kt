package com.rutamercaderistas.data.rutero

import kotlinx.coroutines.test.runTest
import org.apache.poi.xssf.usermodel.XSSFRichTextString
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExcelParserTest {

    /** [nombreHoja] distinto de "RUTA RUTERO" obliga a detectar la hoja por sus encabezados. */
    private fun rutero(nombreHoja: String): File {
        val wb = XSSFWorkbook()
        wb.createSheet("RESUMEN").createRow(0).createCell(0).setCellValue("Resumen")
        val hoja = wb.createSheet(nombreHoja)
        val titulos = listOf("RUTERO", "LOCAL", "COD KPI ONE", "CLIENTE", "DIRECCIÓN", "COMUNA", "LUNES", "MARTES")
        hoja.createRow(0).also { fila -> titulos.forEachIndexed { i, t -> fila.createCell(i).setCellValue(t) } }
        hoja.createRow(1).apply {
            createCell(0).setCellValue("RUTA 1")
            createCell(1).setCellValue("Jumbo & Cía <1>")
            createCell(2).setCellValue("A-10")
            createCell(3).setCellValue(XSSFRichTextString("Marca ").apply { append("Uno", wb.createFont()) })
            createCell(5).setCellValue("LAS CONDES")
            createCell(6).setCellValue("x")
        }
        hoja.createRow(2).apply {
            createCell(0).setCellValue("RUTA 2")
            createCell(1).setCellValue("Líder")
            createCell(7).setCellValue(1.0)
        }
        val archivo = File.createTempFile("rutero", ".xlsx").apply { deleteOnExit() }
        archivo.outputStream().use(wb::write)
        wb.close()
        return archivo
    }

    @Test
    fun leeLasRutasYSusLocales() = runTest {
        for (hoja in listOf("RUTA RUTERO", "Hoja7")) {
            val (rutas, porRuta) = ExcelParser().parseAll(rutero(hoja)).getOrThrow()

            assertEquals(listOf("RUTA 1", "RUTA 2"), rutas)
            val primera = porRuta.getValue("RUTA 1").single()
            assertEquals("Jumbo & Cía <1>", primera.local)
            assertEquals("A-10", primera.codigo)
            assertEquals("Marca Uno", primera.cliente)
            assertEquals("", primera.direccion)
            assertTrue(primera.lunes)
            assertTrue(porRuta.getValue("RUTA 2").single().martes)
        }
    }

    @Test
    fun indiceYRutaEspecifica_coincidenConLaLecturaCompleta() = runTest {
        val archivo = rutero("RUTA RUTERO")

        assertEquals(listOf("RUTA 1", "RUTA 2"), ExcelParser().parseOnlyIndex(archivo).getOrThrow())
        assertEquals("Líder", ExcelParser().parseSpecificRoute(archivo, "ruta 2").getOrThrow().single().local)
    }

    @Test
    fun archivoQueNoEsExcel_falla() = runTest {
        val archivo = File.createTempFile("roto", ".xlsx").apply { deleteOnExit() }
        archivo.writeText("<html>Iniciar sesión</html>")

        assertTrue(ExcelParser().parseAll(archivo).isFailure)
    }
}
