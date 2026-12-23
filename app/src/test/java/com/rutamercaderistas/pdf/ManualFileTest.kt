package com.rutamercaderistas.pdf

import com.rutamercaderistas.Constants
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class ManualFileTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val servidor = MockWebServer()
    private val contenido = "%PDF-1.4 manual de prueba"
    private val hash = sha256(contenido.toByteArray())

    @After
    fun cerrar() {
        servidor.shutdown()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun asegurar(destino: File): File? =
        ManualFile.ensure(destino, servidor.url("/manual.pdf").toString(), contenido.length.toLong(), hash)

    @Test
    fun descargaUnaSolaVez() {
        servidor.enqueue(MockResponse().setBody(contenido))
        val destino = File(carpeta.root, ManualFile.NAME)

        assertNotNull(asegurar(destino))
        assertNotNull(asegurar(destino))

        assertEquals(contenido, destino.readText())
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun contenidoDistinto_noQuedaComoManual() {
        servidor.enqueue(MockResponse().setBody("x".repeat(contenido.length)))
        val destino = File(carpeta.root, ManualFile.NAME)

        assertNull(asegurar(destino))

        assertFalse(destino.exists())
        assertFalse(File(carpeta.root, "${ManualFile.NAME}.tmp").exists())
    }

    @Test
    fun errorDelServidor_devuelveNullYConservaElAnterior() {
        servidor.enqueue(MockResponse().setResponseCode(404))
        val destino = File(carpeta.root, ManualFile.NAME).apply { writeText("manual viejo") }

        assertNull(asegurar(destino))

        assertEquals("manual viejo", destino.readText())
    }

    @Test
    fun constantes_coincidenConElManualDelRepo() {
        val manual = File("../manual/manual_marcas.pdf")

        assertEquals(manual.length(), Constants.MANUAL_BYTES)
        assertEquals(sha256(manual.readBytes()), Constants.MANUAL_SHA256)
    }
}
