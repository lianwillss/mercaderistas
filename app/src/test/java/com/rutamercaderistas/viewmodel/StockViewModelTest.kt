package com.rutamercaderistas.viewmodel

import com.rutamercaderistas.data.local.EanProductDao
import com.rutamercaderistas.data.local.EanSkuLookup
import com.rutamercaderistas.data.preferences.PreferencesRepository
import com.rutamercaderistas.data.stock.CachedStock
import com.rutamercaderistas.data.stock.EstadoTipo
import com.rutamercaderistas.data.stock.search.StockBusquedas
import com.rutamercaderistas.data.stock.StockCache
import com.rutamercaderistas.data.stock.StockCatalog
import com.rutamercaderistas.data.stock.search.StockSearchHistory
import com.rutamercaderistas.data.stock.StockFilters
import com.rutamercaderistas.data.stock.OsaRespuesta
import com.rutamercaderistas.data.stock.StockItem
import com.rutamercaderistas.data.stock.StockLocal
import com.rutamercaderistas.data.stock.StockMode
import com.rutamercaderistas.data.stock.StockSort
import com.rutamercaderistas.data.stock.StockRepository
import com.rutamercaderistas.data.stock.StockResult
import com.rutamercaderistas.data.stock.StockSource
import com.rutamercaderistas.data.stock.StockStatus
import com.rutamercaderistas.data.stock.sync.StockSyncScheduler
import com.rutamercaderistas.data.stock.sync.StockSyncRequest
import com.rutamercaderistas.data.stock.sync.StockUpdater
import com.rutamercaderistas.data.stock.conLocal
import com.rutamercaderistas.data.stock.conMarca
import com.rutamercaderistas.data.stock.conRuta
import com.rutamercaderistas.data.stock.remote.KpiOneClient
import com.rutamercaderistas.data.stock.remote.KpiSessionStore
import com.rutamercaderistas.data.ean.EanCatalogSyncer
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.verify
import androidx.lifecycle.viewModelScope
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StockViewModelTest {

    private val repo = mockk<StockRepository>(relaxed = true)
    private val cookies = mockk<KpiSessionStore>(relaxed = true)
    private val updater = mockk<StockUpdater>(relaxed = true)
    private val prefs = mockk<PreferencesRepository>(relaxed = true)
    private val scheduler = mockk<StockSyncScheduler>(relaxed = true)
    private val client = mockk<KpiOneClient>(relaxed = true)
    private val cache = mockk<StockCache>(relaxed = true)
    private val eanDao = mockk<EanProductDao>(relaxed = true)
    private val eanSyncer = mockk<EanCatalogSyncer>(relaxed = true)
    private val historialStore = mockk<StockSearchHistory>(relaxed = true)
    private var vm: StockViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        every { cookies.hasSession } returns MutableStateFlow(false)
        every { scheduler.observar() } returns emptyFlow()
        every { historialStore.busquedas } returns flowOf(StockBusquedas())
        coEvery { prefs.getStockLocal() } returns ""
        coEvery { prefs.getStockMarca() } returns ""
        coEvery { prefs.getStockRuta() } returns ""
        coEvery { prefs.getStockSku() } returns ""
        coEvery { prefs.setStockFilters(any(), any(), any(), any()) } returns Unit
        coEvery { repo.ensureSession() } returns true
        coEvery { repo.searchLocal(any()) } returns StockResult()
        coEvery { repo.searchLive(any(), any(), any()) } returns null
        coEvery { repo.catalog() } returns StockCatalog(
            locales = listOf(StockLocal("J503", "JUMBO MAIPU", listOf("EMU-3"))),
            marcas = listOf("CASO Y CIA"),
            rutas = listOf("EMU-3"),
        )
        coEvery { eanSyncer.ensure() } returns Result.success(1)
        every { cache.load() } returns null
        every { cache.save(any(), any(), any()) } returns Unit
    }

    @After
    fun tearDown() {
        vm?.viewModelScope?.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `pinta la cache y despues la reemplaza con la consulta en vivo`() = runBlocking {
        coEvery { prefs.getStockLocal() } returns "J503"
        every { cache.load() } returns CachedStock(
            local = "J503", ruta = "", marca = "", sku = "",
            fetchedAt = "2026-11-13T08:00:00Z", total = 1, truncated = false,
            items = listOf(item("J503", 10.0)),
            estado = EstadoTipo.Disponible,
            conteoNegativos = 1,
        )
        coEvery { repo.searchLive(any(), any(), any()) } coAnswers {
            delay(700)
            StockResult(items = listOf(item("J503", 20.0)), source = StockSource.LIVE)
        }

        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)

        val cacheState = await { it.fuente == StockSource.CACHE }
        assertEquals(10.0, cacheState.result.items.single().stockUnits, 0.0)
        assertEquals(EstadoTipo.Disponible, vm!!.filters.value.estado)
        assertEquals(1, cacheState.result.conteoNegativos)
        assertTrue(cacheState.refrescando)

        val liveState = await { it.fuente == StockSource.LIVE }
        assertEquals(20.0, liveState.result.items.single().stockUnits, 0.0)
        assertTrue(!liveState.refrescando)
        assertEquals(1f, liveState.progresoCarga ?: 0f, 0.001f)
        assertTrue(liveState.progresoCompleto)
    }

    @Test
    fun `elegir un local dispara la busqueda sin tocar recargar`() = runBlocking {
        coEvery { repo.searchLocal(any()) } returns StockResult(
            items = listOf(item("J503", 8.0)),
            source = StockSource.SNAPSHOT,
        )
        coEvery { repo.searchLive(any(), any(), any()) } returns StockResult(
            items = listOf(item("J503", 8.0)),
            source = StockSource.LIVE,
        )

        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == com.rutamercaderistas.data.stock.StockStatus.Idle }

        vm!!.onFilter { it.conLocal("J503") }

        val estado = await { it.fuente == StockSource.LIVE }
        assertEquals(StockSource.LIVE, estado.fuente)
        coVerify(exactly = 1) { repo.searchLive(any(), any(), any()) }
    }

    @Test
    fun `la misma seleccion no repite la consulta`() = runBlocking {
        coEvery { repo.searchLive(any(), any(), any()) } returns StockResult(
            items = listOf(item("J503", 8.0)),
            source = StockSource.LIVE,
        )

        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        vm!!.onFilter { it.conLocal("J503") }
        await { it.result.items.isNotEmpty() }

        vm!!.onFilter { it.conLocal("J503") }
        delay(900)

        coVerify(exactly = 1) { repo.searchLive(any(), any(), any()) }
    }

    @Test
    fun `cruza los negativos con OSA despues de la busqueda en vivo`() = runBlocking {
        val negativo = item("J503", -2.0)
        coEvery { repo.searchLive(any(), any(), any()) } returns StockResult(
            items = listOf(negativo),
            source = StockSource.LIVE,
            conteoNegativos = 1,
        )
        val cruzado = StockResult(
            items = listOf(
                negativo.copy(
                    osa = OsaRespuesta(
                        estaEnGondola = true,
                        fecha = "2026-11-14",
                        visitaFecha = "2026-11-14",
                    ),
                ),
            ),
            source = StockSource.LIVE,
            conteoNegativos = 1,
            conteoContradicen = 1,
            osaConsultada = true,
        )
        coEvery { repo.completarOsa(any(), any()) } returns cruzado

        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        vm!!.onFilter { it.conLocal("J503") }

        val estado = await { it.result.osaConsultada }
        assertEquals(1, estado.result.conteoContradicen)
        assertTrue(estado.result.items.single().osa?.estaEnGondola == true)
        assertTrue(!estado.osaEnCurso)
    }


    @Test
    fun eanParaSkuEnlazaElCodigoDelCatalogoEan() = runBlocking {
        every { eanDao.eanPorSkuFlow("1986305") } returns flowOf("859547004701")
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)

        val emisiones = vm!!.eanParaSku("1986305").toList()

        assertEquals(EanSkuLookup.Cargando, emisiones.first())
        assertEquals(
            "859547004701",
            (emisiones.last() as EanSkuLookup.Resultado).ean,
        )
        // El detalle asegura el catalogo antes de consultar.
        coVerify(exactly = 1) { eanSyncer.ensure() }
    }

    @Test
    fun eanParaSkuSinCodigoQuedaEnBlanco() = runBlocking {
        every { eanDao.eanPorSkuFlow(any()) } returns flowOf(null)
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)

        val emisiones = vm!!.eanParaSku("999999").toList()

        assertEquals(EanSkuLookup.Cargando, emisiones.first())
        assertEquals(null, (emisiones.last() as EanSkuLookup.Resultado).ean)
    }

    @Test
    fun `la busqueda solo por marca queda resuelta y no se repite`() = runBlocking {
        coEvery { repo.searchLocal(any()) } returns StockResult(
            items = listOf(item("J503", 8.0)),
            source = StockSource.SNAPSHOT,
        )

        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == com.rutamercaderistas.data.stock.StockStatus.Idle }
        vm!!.onFilter { it.copy(marca = "CASO Y CIA") }
        await { it.result.items.isNotEmpty() }
        delay(600)

        // Cambiar sólo el modo de agrupación no cambia las filas: la consulta
        // anterior vale y no se vuelve a buscar.
        vm!!.onFilter { it.copy(modo = StockMode.POR_MARCA) }
        delay(900)

        coVerify(exactly = 1) { repo.searchLocal(any()) }
    }

    @Test
    fun `cambiar el orden de una busqueda solo por marca reordena sin consultar`() = runBlocking {
        val positivo = item("J503", 8.0).copy(sku = "1")
        val negativo = item("J503", -2.0).copy(sku = "2")
        coEvery { repo.searchLocal(any()) } returns StockResult(
            items = listOf(positivo, negativo),
            source = StockSource.SNAPSHOT,
        )

        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == com.rutamercaderistas.data.stock.StockStatus.Idle }
        vm!!.onFilter { it.copy(marca = "CASO Y CIA") }
        await { it.result.items.isNotEmpty() }
        delay(600)

        vm!!.onFilter { it.copy(orden = StockSort.GRAVEDAD) }
        delay(900)

        // La gravedad manda los negativos al principio y se reordena en
        // memoria: no hay una segunda consulta ni skeleton.
        assertEquals("2", vm!!.state.value.result.items.first().sku)
        coVerify(exactly = 1) { repo.searchLocal(any()) }
    }

    // ── Caracterización de filtros (no cambiar con el rediseño) ──────

    @Test
    fun `elegir local limpia la ruta y conserva marca y producto`() = runBlocking {
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }
        vm!!.onFilter { it.copy(marca = "CASO Y CIA", sku = "jumex", ruta = "EMU-3") }

        vm!!.elegirLocal("J503")

        val filtros = vm!!.filters.value
        assertEquals("J503", filtros.local)
        assertEquals("", filtros.ruta)
        assertEquals("CASO Y CIA", filtros.marca)
        assertEquals("jumex", filtros.sku)
        // Sin estado elegido, el local lo pone en Disponible.
        assertEquals(EstadoTipo.Disponible, filtros.estado)
    }

    @Test
    fun `elegir ruta limpia el local y conserva marca y producto`() = runBlocking {
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }
        vm!!.onFilter { it.copy(marca = "CASO Y CIA", sku = "jumex", local = "J503") }

        vm!!.elegirRuta("EMU-3")

        val filtros = vm!!.filters.value
        assertEquals("EMU-3", filtros.ruta)
        assertEquals("", filtros.local)
        assertEquals("CASO Y CIA", filtros.marca)
        assertEquals("jumex", filtros.sku)
        assertEquals(EstadoTipo.Disponible, filtros.estado)
    }

    @Test
    fun `elegir marca no toca local ruta ni estado`() = runBlocking {
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }
        vm!!.onFilter { it.copy(local = "J503", estado = EstadoTipo.Negativo) }

        vm!!.elegirMarca("CASO Y CIA")

        val filtros = vm!!.filters.value
        assertEquals("CASO Y CIA", filtros.marca)
        assertEquals("J503", filtros.local)
        assertEquals(EstadoTipo.Negativo, filtros.estado)
    }

    @Test
    fun `sin criterio la pantalla queda en Idle y no consulta`() = runBlocking {
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }
        delay(900)

        assertEquals(StockStatus.Idle, vm!!.state.value.status)
        assertTrue(vm!!.state.value.result.items.isEmpty())
        coVerify(exactly = 0) { repo.searchLocal(any()) }
    }

    @Test
    fun `la busqueda se reenvia con los filtros combinados`() = runBlocking {
        val capturados = mutableListOf<StockFilters>()
        coEvery { repo.searchLocal(any()) } answers {
            capturados += firstArg<StockFilters>()
            StockResult(items = listOf(item("J503", 8.0)), source = StockSource.SNAPSHOT)
        }
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }

        vm!!.onFilter { it.conRuta("EMU-3").conMarca("CASO Y CIA").copy(sku = "jumex") }
        await { it.result.items.isNotEmpty() }

        val filtro = capturados.last()
        assertEquals("EMU-3", filtro.ruta)
        assertEquals("CASO Y CIA", filtro.marca)
        assertEquals("jumex", filtro.sku)
    }

    @Test
    fun `buscar por EAN resuelve el SKU del catalogo`() = runBlocking {
        coEvery { eanDao.skuPorEan("0859547004701") } returns "1986305"
        val capturados = mutableListOf<StockFilters>()
        coEvery { repo.searchLocal(any()) } answers {
            capturados += firstArg<StockFilters>()
            StockResult(
                items = listOf(item("J503", 8.0).copy(sku = "1986305")),
                source = StockSource.SNAPSHOT,
            )
        }
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }

        vm!!.onFilter { it.conLocal("J503").copy(sku = "0859547004701") }
        await { it.result.items.isNotEmpty() }

        // El repo busca por el SKU resuelto; el campo sigue mostrando el EAN.
        assertEquals("1986305", capturados.last().sku)
        assertEquals("0859547004701", vm!!.filters.value.sku)
    }

    @Test
    fun `EAN con digito verificador invalido no consulta el catalogo`() = runBlocking {
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }

        vm!!.onFilter { it.conLocal("J503").copy(sku = "5901234123458") }
        delay(900)

        coVerify(exactly = 0) { eanDao.skuPorEan(any()) }
    }

    @Test
    fun `EAN no catalogado deja el texto y marca el aviso`() = runBlocking {
        coEvery { eanDao.skuPorEan("5901234123457") } returns null
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }

        vm!!.onFilter { it.conLocal("J503").copy(sku = "5901234123457") }
        val estado = await { it.eanNoEncontrado != null }

        assertEquals("5901234123457", estado.eanNoEncontrado)
        assertEquals("5901234123457", vm!!.filters.value.sku)
    }

    @Test
    fun `escanear normaliza el UPC-A y limpia el estado`() = runBlocking {
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }
        vm!!.onFilter { it.copy(estado = EstadoTipo.Negativo) }

        vm!!.onBarcodeScanned("859547004701")

        val filtros = vm!!.filters.value
        assertEquals("0859547004701", filtros.sku)
        assertEquals(null, filtros.estado)
        assertEquals(false, filtros.soloNegativos)
    }

    @Test
    fun `refrescar fuerza la consulta y apaga el spinner`() = runBlocking {
        // Con demora: una respuesta instantánea puede apagar el spinner antes de verlo encendido.
        coEvery { repo.searchLive(any(), any(), any()) } coAnswers {
            delay(300)
            StockResult(items = listOf(item("J503", 8.0)), source = StockSource.LIVE)
        }
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }
        vm!!.onFilter { it.conLocal("J503") }
        await { it.result.items.isNotEmpty() }

        vm!!.refrescar()

        val refrescando = await { it.pullRefresh }
        assertTrue(refrescando.pullRefresh)
        await { !it.pullRefresh }
        coVerify(exactly = 2) { repo.searchLive(any(), any(), any()) }
    }

    @Test
    fun `una busqueda en vivo sin filas conserva la fecha de KPI One`() = runBlocking {
        coEvery { repo.ultimaActualizacion() } returns "2026-10-01"
        coEvery { repo.searchLive(any(), any(), any()) } answers {
            StockResult(
                items = if (firstArg<StockFilters>().sku.isBlank()) listOf(item("J503", 8.0)) else emptyList(),
                source = StockSource.LIVE,
            )
        }
        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.status == StockStatus.Idle }
        vm!!.onFilter { it.conLocal("J503") }
        await { it.result.items.isNotEmpty() && !it.refrescando }

        vm!!.onFilter { it.copy(sku = "abeja") }
        await { it.status == StockStatus.Empty && !it.refrescando }
        // El catálogo se recarga tras cada consulta en vivo: darle tiempo a pisar la fecha.
        coVerify(timeout = 2_000, atLeast = 3) { repo.catalog() }
        delay(200)

        assertEquals("2026-11-12", vm!!.state.value.fechaDatos)
        // El mensaje de «sin resultados» habla del stock descargado: conserva su propia fecha.
        assertEquals("2026-10-01", vm!!.state.value.fechaDescargado)
    }

    @Test
    fun `sin fecha en vivo conocida no se muestra la del respaldo`() = runBlocking {
        coEvery { prefs.getStockLocal() } returns "J503"
        coEvery { repo.ultimaActualizacion() } returns "2026-10-01"
        coEvery { repo.generadoEn() } returns null
        coEvery { repo.searchLocal(any()) } returns StockResult(
            items = listOf(item("J503", 8.0).copy(snapshotDate = "2026-10-01")),
        )
        coEvery { repo.searchLive(any(), any(), any()) } returns StockResult(
            source = StockSource.LIVE,
            fetchedAt = "2026-12-23T12:00:00Z",
        )

        vm = StockViewModel(repo, cookies, updater, prefs, scheduler, client, cache, eanDao, eanSyncer, historialStore)
        await { it.fuente == StockSource.LIVE && !it.refrescando }
        coVerify(timeout = 2_000, atLeast = 2) { repo.catalog() }
        delay(200)

        assertEquals(null, vm!!.state.value.fechaDatos)
        assertEquals(null, vm!!.state.value.generadoEn)
    }

    private suspend fun await(predicado: (StockUiState) -> Boolean): StockUiState =
        withTimeout(5_000) { vm!!.state.first(predicado) }

    private fun item(store: String, stock: Double) = StockItem(
        storeCode = store,
        storeName = "JUMBO MAIPU",
        brand = "CASO Y CIA",
        product = "Nectar",
        sku = "192829",
        stockUnits = stock,
        transitUnits = null,
        snapshotDate = "2026-11-12",
        quiebre = stock <= 0.0,
    )
}