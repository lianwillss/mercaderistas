package com.rutamercaderistas.data.novedades

import com.rutamercaderistas.data.stock.remote.InMemoryKpiSessionStore
import com.rutamercaderistas.data.stock.remote.KpiOneClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovedadesTest {
    // Forma deducida del frontend de KPI One (NovedadesLista/NovedadDetalle).
    private val json = """
    {"pendientes": 1, "items": [
      {"id": 7, "titulo": "Nuevo cambio de horario", "cuerpo": "Línea 1\nLínea 2", "desde": "2026-12-15T13:30:00.000Z",
       "adjuntos": [{"key": "a1", "nombre": "foto.jpg", "tipo": "imagen", "url": "/api/circulares/7/archivo/a1"},
                    {"key": "a2", "nombre": "guia.pdf", "tipo": "pdf", "url": "https://cdn.example.com/guia.pdf"}],
       "cadenas": ["JUMBO"], "marcas": [], "version": 2, "anterior": false, "entendidoAt": null, "leidaAt": null, "avisar": true},
      {"id": "8", "titulo": "Ya vista", "cuerpo": "", "desde": "2026-12-01T10:00:00Z", "adjuntos": [],
       "cadenas": [], "marcas": ["COLUN"], "version": 1, "anterior": false, "entendidoAt": "2026-12-02T10:00:00Z"},
      {"titulo": "Sin id: se descarta"}
    ]}
    """.trimIndent()

    @Test
    fun `lee items y pendientes`() {
        val r = Novedad.leer(Json.parseToJsonElement(json))
        assertEquals(listOf("7", "8"), r.items.map { it.id })
        assertEquals(1, r.pendientes)
        val n = r.items[0]
        assertTrue(n.pendiente)
        assertEquals(2, n.version)
        assertNotNull(n.desde)
        assertEquals(listOf(Novedad.Adjunto.Tipo.IMAGEN, Novedad.Adjunto.Tipo.PDF), n.adjuntos.map { it.tipo })
        assertEquals("JUMBO", n.alcance)
        assertFalse(r.items[1].pendiente)
        assertEquals("COLUN", r.items[1].alcance)
    }

    @Test
    fun `texto para compartir es completo y editable`() {
        val r = Novedad.leer(Json.parseToJsonElement(json))
        val lineas = textoCompartirNovedad(r.items[0], "15 dic").split("\n")
        assertEquals("*Nuevo cambio de horario*", lineas[0])
        assertTrue(lineas[1], lineas[1].startsWith("JUMBO · "))
        assertEquals("", lineas[2])
        assertEquals(listOf("Línea 1", "Línea 2"), lineas.drop(3)) // cuerpo íntegro, con sus saltos
        // Sin cuerpo no queda un hueco al final.
        assertEquals(2, textoCompartirNovedad(r.items[1], null).split("\n").size)
    }

    @Test
    fun `pendientes se calcula si falta`() {
        val r = Novedad.leer(Json.parseToJsonElement("""{"items":[{"id":1,"titulo":"A"}]}"""))
        assertEquals(1, r.pendientes)
        assertEquals(0, Novedad.leer(JsonObject(emptyMap())).items.size)
    }

    @Test
    fun `cliente pide la ruta y el parametro de anteriores`() = runBlocking {
        MockWebServer().use { server ->
            repeat(2) { server.enqueue(MockResponse().setBody("""{"pendientes":0,"items":[]}""")) }
            val session = InMemoryKpiSessionStore().apply { guardarCookie("session=abc") }
            val cliente = KpiOneClient(
                session = session,
                baseUrl = server.url("/").toString(),
                http = KpiOneClient.defaultHttpClient(session),
                buildCredentials = { null },
            )
            cliente.novedades()
            cliente.novedades(anteriores = true)
            val a = server.takeRequest()
            val b = server.takeRequest()
            assertEquals("/api/circulares/novedades", a.requestUrl!!.encodedPath)
            assertNull(a.requestUrl!!.query)
            assertEquals("/api/circulares/novedades", b.requestUrl!!.encodedPath)
            assertEquals("anteriores=1", b.requestUrl!!.query)
            assertEquals("session=abc", a.getHeader("Cookie"))
        }
    }
}
