package com.rutamercaderistas.data.jumbo

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections

/** Port de la parte "store sin red" de `JumboTests.swift`: un servidor local sirve el fixture. */
class JumboOfertasStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val hoy = "2026-12-15"
    private lateinit var server: MockWebServer
    private lateinit var archivo: File
    private val html: String by lazy {
        checkNotNull(javaClass.classLoader?.getResourceAsStream("jumbo_fixture.html")).readBytes().decodeToString()
    }

    /** Responde con el fixture salvo para la búsqueda de [caida], que da 404 (falla sin reintentos). */
    @Volatile
    private var caida: String? = null

    @Volatile
    private var responder: (RecordedRequest) -> MockResponse = { MockResponse().setResponseCode(200).setBody(html) }
    private val pedidos = Collections.synchronizedList(mutableListOf<String>())

    @Before
    fun setUp() {
        archivo = File(tmp.newFolder(), "jumbo-ofertas.json")
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                pedidos.add(request.path.orEmpty())
                val c = caida
                if (c != null && request.path.orEmpty().contains("ft=${c.replace(" ", "%20")}")) {
                    return MockResponse().setResponseCode(404)
                }
                return responder(request)
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun store() = JumboOfertasStore(
        archivo = archivo,
        http = OkHttpClient(),
        base = server.url("/").toString().trimEnd('/'),
        pausaReintento = 1L,
    )

    private fun busquedas(marca: String) = pedidos.count { it.contains("ft=$marca") }

    @Test
    fun `sincroniza marcas del rutero sin red`() = runBlocking {
        val s = store().sincronizar(listOf("COLUN", "SOPROLE", "NAT NATURAL"), hoy = hoy)
        assertEquals(setOf("302773", "886614"), s.ofertas.map { it.sku }.toSet())
        assertEquals(setOf("COLUN", "SOPROLE"), s.ofertas.map { it.marcaRutero }.toSet())
        assertEquals(120 + 84, s.esperado)
        assertEquals(listOf("COLUN", "SOPROLE", "NAT NATURAL"), s.marcasBuscadas)
        assertEquals(2, store().cargarLocal()?.ofertas?.size)
    }

    @Test
    fun `si Jumbo cambia el formato se avisa y no se pisa lo guardado`() = runBlocking {
        store().sincronizar(listOf("COLUN"), hoy = hoy)
        responder = { MockResponse().setResponseCode(200).setBody("<html><body>nuevo sitio</body></html>") }
        try {
            store().sincronizar(listOf("COLUN"), hoy = hoy)
            fail("debía fallar")
        } catch (e: JumboError) {
            assertEquals(JumboError.FormatoCambiado, e)
        }
        assertEquals(1, store().cargarLocal()?.ofertas?.size)
    }

    @Test
    fun `sin conexion no es formato cambiado`() = runBlocking {
        responder = { MockResponse().setResponseCode(500) }
        try {
            store().sincronizar(listOf("COLUN"), hoy = hoy)
            fail("debía fallar")
        } catch (e: JumboError) {
            assertEquals(JumboError.SinDatos, e)
        }
    }

    @Test
    fun `si una marca falla conserva sus ofertas anteriores`() = runBlocking {
        val marcas = listOf("COLUN", "SOPROLE")
        store().sincronizar(marcas, hoy = hoy)

        caida = "Soprole"
        val s = store().sincronizar(marcas, hoy = hoy)
        assertEquals(setOf("302773", "886614"), s.ofertas.map { it.sku }.toSet()) // Soprole viene de la descarga anterior
        assertEquals(listOf("SOPROLE"), s.marcasDesactualizadas)
        assertEquals(marcas, s.marcasBuscadas)

        // Una descarga completa limpia el aviso.
        caida = null
        assertTrue(store().sincronizar(marcas, hoy = hoy).marcasDesactualizadas.isEmpty())
    }

    @Test
    fun `sin descarga previa una marca perdida no se acepta`() = runBlocking {
        caida = "Soprole"
        try {
            store().sincronizar(listOf("COLUN", "SOPROLE"), hoy = hoy)
            fail("debía fallar")
        } catch (e: JumboError) {
            assertEquals(JumboError.Incompleto(1, 2), e)
        }
        assertNull(store().cargarLocal())
    }

    @Test
    fun `si todas las marcas fallan no se pisa lo guardado`() = runBlocking {
        store().sincronizar(listOf("COLUN"), hoy = hoy)
        caida = "Colun"
        try {
            store().sincronizar(listOf("COLUN"), hoy = hoy)
            fail("debía fallar")
        } catch (e: JumboError) {
            assertEquals(JumboError.Incompleto(0, 1), e)
        }
        assertEquals(1, store().cargarLocal()?.ofertas?.size)
    }

    @Test
    fun `sincroniza con vinculo y guarda marcas de Jumbo`() = runBlocking {
        val s = store().sincronizar(listOf("LACTEOS DEL SUR"), alias = mapOf("LACTEOS DEL SUR" to "Soprole"), hoy = hoy)
        assertEquals(listOf("886614"), s.ofertas.map { it.sku })
        assertEquals("LACTEOS DEL SUR", s.ofertas.first().marcaRutero)
        assertEquals(listOf("LACTEOS DEL SUR"), s.marcasEmparejadas)
        assertEquals(listOf("Colun", "Soprole", "Cuisine & Co", "Franuí", "Milo"), s.marcasJumbo)
    }

    @Test
    fun `primera vez solo para ofertas que aparecen en marcas ya buscadas`() = runBlocking {
        val marcas = listOf("COLUN", "SOPROLE")
        val primera = store().sincronizar(marcas, hoy = hoy)
        assertTrue(primera.ofertas.all { it.primeraVez == null }) // la primera descarga no sabe qué es nuevo

        // Soprole aparece de golpe en la siguiente descarga: es nueva. Colun ya estaba: no.
        archivo.writeText(
            kotlinx.serialization.json.Json.encodeToString(
                SnapshotJumbo.serializer(),
                primera.copy(ofertas = primera.ofertas.filter { it.sku != "886614" }),
            ),
        )
        val despues = 2_000_000_000_000L
        val segunda = store().sincronizar(marcas, hoy = hoy, ahora = despues)
        assertEquals(despues, segunda.ofertas.first { it.sku == "886614" }.primeraVez)
        assertNull(segunda.ofertas.first { it.sku == "302773" }.primeraVez)

        // Una marca recién agregada a la ruta no marca todas sus ofertas como nuevas.
        val tercera = store().sincronizar(marcas + "MILO", hoy = hoy, ahora = despues + 60_000L)
        assertNull(tercera.ofertas.firstOrNull { it.marcaRutero == "MILO" }?.primeraVez)
        assertEquals(despues, tercera.ofertas.first { it.sku == "886614" }.primeraVez) // se conserva
    }

    @Test
    fun `solo marcas busca solo esas y conserva las demas`() = runBlocking {
        store().sincronizar(listOf("COLUN", "SOPROLE"), hoy = hoy)
        pedidos.clear()
        val s = store().sincronizar(listOf("COLUN", "SOPROLE"), soloMarcas = setOf("SOPROLE"), hoy = hoy)
        assertEquals(0, busquedas("Colun"))
        assertTrue(busquedas("Soprole") > 0)
        assertEquals(setOf("302773", "886614"), s.ofertas.map { it.sku }.toSet()) // Colun viene de la descarga anterior
        assertEquals(listOf("COLUN", "SOPROLE"), s.marcasBuscadas)
        assertTrue(s.marcasDesactualizadas.isEmpty())
    }

    @Test
    fun `marca nueva se busca sola y una que quedo fuera no cuenta como buscada`() = runBlocking {
        store().sincronizar(listOf("COLUN"), hoy = hoy)
        // SOPROLE es nueva pero queda fuera de soloMarcas: no cuenta como buscada.
        val fuera = store().sincronizar(listOf("COLUN", "SOPROLE"), soloMarcas = setOf("COLUN"), hoy = hoy)
        assertEquals(listOf("COLUN"), fuera.marcasBuscadas)
        assertEquals(setOf("302773"), fuera.ofertas.map { it.sku }.toSet())

        pedidos.clear()
        val s = store().sincronizar(listOf("COLUN", "SOPROLE"), soloMarcas = setOf("SOPROLE"), hoy = hoy)
        assertEquals(0, busquedas("Colun"))
        assertEquals(listOf("COLUN", "SOPROLE"), s.marcasBuscadas)
        assertEquals(setOf("302773", "886614"), s.ofertas.map { it.sku }.toSet())
    }

    @Test
    fun `marca desactualizada sigue asi hasta que se reintenta`() = runBlocking {
        val marcas = listOf("COLUN", "SOPROLE")
        store().sincronizar(marcas, hoy = hoy)
        caida = "Soprole"
        store().sincronizar(marcas, hoy = hoy)

        // Se busca solo COLUN: SOPROLE no se reintenta y sigue desactualizada con lo anterior.
        caida = null
        val sinTocar = store().sincronizar(marcas, soloMarcas = setOf("COLUN"), hoy = hoy)
        assertEquals(listOf("SOPROLE"), sinTocar.marcasDesactualizadas)
        assertEquals(setOf("302773", "886614"), sinTocar.ofertas.map { it.sku }.toSet())

        val reintento = store().sincronizar(marcas, soloMarcas = setOf("SOPROLE"), hoy = hoy)
        assertTrue(reintento.marcasDesactualizadas.isEmpty())
    }

    @Test
    fun `sin descarga previa solo marcas se ignora`() = runBlocking {
        val s = store().sincronizar(listOf("COLUN", "SOPROLE"), soloMarcas = setOf("COLUN"), hoy = hoy)
        assertEquals(setOf("302773", "886614"), s.ofertas.map { it.sku }.toSet())
    }

    @Test
    fun `snapshot guardado antes de los campos nuevos sigue leyendose`() {
        archivo.writeText("""{"fecha":1,"ofertas":[],"marcasBuscadas":["A"],"esperado":0}""")
        val s = checkNotNull(store().cargarLocal())
        assertEquals(listOf("A"), s.marcasBuscadas)
        assertTrue(s.marcasDesactualizadas.isEmpty() && s.marcasJumbo.isEmpty() && s.marcasEmparejadas.isEmpty())
    }
}
