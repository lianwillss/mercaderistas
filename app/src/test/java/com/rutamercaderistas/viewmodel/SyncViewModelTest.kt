package com.rutamercaderistas.viewmodel

import android.net.NetworkCapabilities
import com.rutamercaderistas.pdf.BrandReference
import com.rutamercaderistas.data.promotions.PromotionRepository
import com.rutamercaderistas.data.rutero.RuteroManager
import com.rutamercaderistas.data.rutero.RuteroRepository
import io.mockk.coEvery
import com.rutamercaderistas.data.network.ConnectivityObserver
import com.rutamercaderistas.data.rutero.RutaHoyNotifier
import com.rutamercaderistas.util.StringProvider
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var strings: StringProvider
    private lateinit var connectivity: ConnectivityObserver
    private lateinit var rutaHoyNotifier: RutaHoyNotifier
    private lateinit var ruteroManager: RuteroManager
    private lateinit var repository: RuteroRepository
    private lateinit var promotionRepository: PromotionRepository
    private lateinit var brandReference: BrandReference
    private lateinit var preferencesRepository: com.rutamercaderistas.data.preferences.PreferencesRepository
    private lateinit var viewModel: SyncViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        strings = mockk(relaxed = true)
        connectivity = mockk {
            every { isOnline() } returns false
            every { observe() } returns emptyFlow()
        }
        rutaHoyNotifier = mockk(relaxed = true)

        ruteroManager = mockk(relaxed = true)
        repository = mockk(relaxed = true)
        promotionRepository = mockk(relaxed = true) {
            coEvery { refresh() } returns true
        }
        brandReference = mockk(relaxed = true)
        preferencesRepository = mockk(relaxed = true)

        viewModel = SyncViewModel(
            strings = strings,
            connectivity = connectivity,
            rutaHoyNotifier = rutaHoyNotifier,
            ruteroManager = ruteroManager,
            repository = repository,
            promotionRepository = promotionRepository,
            brandReference = brandReference,
            preferencesRepository = preferencesRepository,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state is Idle`() {
        val state = viewModel.state.value
        assertEquals(SyncState.Idle, state.state)
        assertFalse(state.isSyncing)
        assertNull(state.syncPhase)
    }

    @Test
    fun `clearSnackbar resets message`() {
        viewModel.clearSnackbar()
        assertNull(viewModel.state.value.snackbarMessage)
    }

    @Test
    fun `syncFromDrive sets state to Syncing`() {
        viewModel.syncFromDrive()
        assertEquals(SyncState.Syncing(), viewModel.state.value.state)
        assertTrue(viewModel.state.value.isSyncing)
    }

    @Test
    fun `shouldAutoSync is false without previous sync`() {
        assertFalse(viewModel.shouldAutoSync(lastSyncTime = 0L, now = 1_000_000L))
    }

    @Test
    fun `shouldAutoSync is false within interval`() {
        val now = 1_000_000L
        assertFalse(
            viewModel.shouldAutoSync(
                lastSyncTime = now - 5 * 60 * 1000L,
                now = now,
            )
        )
    }

    @Test
    fun `shouldAutoSync is true after interval`() {
        val now = 1_000_000L
        assertTrue(
            viewModel.shouldAutoSync(
                lastSyncTime = now - 16 * 60 * 1000L,
                now = now,
            )
        )
    }

    @Test
    fun `shouldAutoSync is false for future timestamp`() {
        val now = 1_000_000L
        assertFalse(viewModel.shouldAutoSync(lastSyncTime = now + 60_000L, now = now))
    }
}
