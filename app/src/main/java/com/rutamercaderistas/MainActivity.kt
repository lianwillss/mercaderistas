package com.rutamercaderistas

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.rutamercaderistas.R
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rutamercaderistas.data.stock.DemoStockRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.rutamercaderistas.data.preferences.PreferencesRepository
import com.rutamercaderistas.pdf.BrandReference
import com.rutamercaderistas.util.openMaps
import com.rutamercaderistas.ui.components.BottomBarKey
import com.rutamercaderistas.ui.screens.MainScreen
import com.rutamercaderistas.ui.theme.MercaderistasTheme
import com.rutamercaderistas.viewmodel.RouteViewModel
import com.rutamercaderistas.viewmodel.SyncViewModel
import com.rutamercaderistas.viewmodel.UpdateViewModel
import com.rutamercaderistas.worker.ExtrasRefreshWorker
import com.rutamercaderistas.worker.SyncWorker
import com.rutamercaderistas.worker.UpdateCheckWorker
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import java.util.concurrent.TimeUnit

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val updateViewModel: UpdateViewModel by viewModels()
    private val routeViewModel: RouteViewModel by viewModels()
    private val syncViewModel: SyncViewModel by viewModels()

    @Inject
    lateinit var brandReference: BrandReference

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    @Inject
    lateinit var demoStockRepository: DemoStockRepository

    private var firstResumeHandled = false

    /** Pantalla pedida por una notificación; la consume [MainScreen]. */
    private var destino by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        destino = intent.getStringExtra(EXTRA_DESTINO)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            destino = intent?.getStringExtra(EXTRA_DESTINO)
            scheduleExtrasRefresh()
            schedulePeriodicSync()
            schedulePeriodicUpdateCheck()
        }

        setContent {

            val updateState by updateViewModel.state.collectAsStateWithLifecycle()
            val updateMessage by updateViewModel.message.collectAsStateWithLifecycle()
            val routeUiState by routeViewModel.uiState.collectAsStateWithLifecycle()
            val syncUiState by syncViewModel.state.collectAsStateWithLifecycle()

            // Mostrar banner si hay estado distinto de Idle o Installed (que se limpia solo)
            val showUpdateBanner = updateState !is com.rutamercaderistas.viewmodel.UpdateState.Idle

            val snackbarHostState = remember { SnackbarHostState() }
            val ctx = LocalContext.current

            val upgradeNotice by preferencesRepository.pendingUpgradeNotice
                .collectAsStateWithLifecycle(initialValue = null)
            val lastMainTab by preferencesRepository.lastMainTab
                .collectAsStateWithLifecycle(initialValue = null)
            var restoreTab by remember { mutableStateOf<BottomBarKey?>(null) }

            LaunchedEffect(upgradeNotice, lastMainTab) {
                if (upgradeNotice == null) return@LaunchedEffect
                val tab = lastMainTab ?: return@LaunchedEffect
                if (restoreTab == null) {
                    restoreTab = runCatching { BottomBarKey.valueOf(tab) }.getOrNull()
                }
            }

            LaunchedEffect(upgradeNotice) {
                val notice = upgradeNotice ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(
                    ctx.getString(R.string.update_installed_notice, notice),
                )
                preferencesRepository.clearPendingUpgradeNotice()
            }

            val onTabSelected: (BottomBarKey) -> Unit = { key ->
                lifecycleScope.launch {
                    preferencesRepository.setLastMainTab(key.name)
                }
            }

            val transportModeFlow = remember(preferencesRepository) {
                preferencesRepository.getTransportModeFlow().map { it ?: "transit" }
            }
            val transportMode by transportModeFlow.collectAsStateWithLifecycle(initialValue = "transit")

            LaunchedEffect(syncUiState.snackbarMessage) {
                syncUiState.snackbarMessage?.let {
                    snackbarHostState.showSnackbar(it)
                    syncViewModel.clearSnackbar()
                }
            }

            LaunchedEffect(routeUiState.snackbarMessage) {
                routeUiState.snackbarMessage?.let {
                    snackbarHostState.showSnackbar(it)
                    routeViewModel.clearSnackbar()
                }
            }

            LaunchedEffect(syncUiState.isSyncing) {
                if (!syncUiState.isSyncing) {
                    routeViewModel.updateSyncLabel()
                }
            }

            LaunchedEffect(updateMessage) {
                val msg = updateMessage ?: return@LaunchedEffect
                if (updateViewModel.lastErrorWasSpace) {
                    snackbarHostState.showSnackbar(
                        message = msg,
                        duration = SnackbarDuration.Indefinite,
                    )
                } else {
                    snackbarHostState.showSnackbar(msg)
                }
                updateViewModel.clearMessage()
            }

            LaunchedEffect(Unit) {
                // Al abrir la app: consulta obligatoria y, si hay versión
                // nueva, descarga e instala de inmediato.
                updateViewModel.checkForUpdateOnLaunch()
                routeViewModel.loadInitialData()
            }

            LaunchedEffect(Unit) {
                // El snapshot de stock (~13k filas) se parsea con la primera pantalla ya
                // dibujada y fuera del hilo principal, para no frenar el arranque.
                withFrameNanos { }
                withContext(Dispatchers.IO) { demoStockRepository.precargar() }
            }

            // Auto-sync del rutero al abrir: una sola vez, cuando ya hay ruta
            // seleccionada. Silencioso si no hay cambios (Idle sin snackbar).
            var autoSyncLaunched by remember { mutableStateOf(false) }
            LaunchedEffect(routeUiState.selectedRoute) {
                val route = routeUiState.selectedRoute
                if (!autoSyncLaunched && route != null) {
                    autoSyncLaunched = true
                    syncViewModel.autoSyncIfStale(route)
                }
            }

            MercaderistasTheme {
                Scaffold(
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                            )
                        )
                    },
                    contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                ) { innerPadding ->
                    MainScreen(
                        routeUiState = routeUiState,
                        syncUiState = syncUiState,
                        showUpdateBanner = showUpdateBanner,
                        updateCardState = updateState,
                        onUpdateNow = { updateViewModel.startUpdate() },
                        onUpdateLater = { updateViewModel.suppressUntilTomorrow() },
                        onCancelUpdate = { updateViewModel.cancelDownload() },
                        onRetryUpdate = { updateViewModel.retryDownload() },
                        onInstallUpdate = { updateViewModel.installApk() },
                        onRetryInstall = { updateViewModel.retryInstall() },
                        onCancelInstall = { updateViewModel.cancelInstall() },
                        restoreTab = restoreTab,
                        onTabSelected = onTabSelected,
                        destino = destino,
                        onDestinoConsumido = { destino = null },
                        onCheckUpdate = { updateViewModel.checkForUpdate(force = true) },
                        onSetCurrentDay = { routeViewModel.setCurrentDay(it) },
                        onSelectRoute = { routeViewModel.selectRoute(it) },
                        onInitialSync = { syncViewModel.syncFromDriveWithRouteReload(null) },
                        onHeaderRefresh = {
                            routeViewModel.updateSyncLabel()
                            syncViewModel.syncFromDriveWithRouteReload(routeUiState.selectedRoute)
                            updateViewModel.checkForUpdate(force = true)
                        },
                        onPullRefresh = {
                            syncViewModel.syncFromDriveWithRouteReload(routeUiState.selectedRoute)
                            updateViewModel.checkForUpdate(force = true)
                        },
                        onExportRoute = { routeViewModel.exportRoute() },
                        onBrandClick = { brandName ->
                            if (!brandReference.openPdfForBrand(ctx, brandName)) {
                                lifecycleScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        ctx.getString(R.string.pdf_marca_sin_ficha, brandName),
                                    )
                                }
                            }
                        },
                        onAddressClick = { address -> openMaps(ctx, address, transportMode) },
                        onShareLocal = { text ->
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, text)
                            }
                            ctx.startActivity(android.content.Intent.createChooser(intent, ctx.getString(R.string.compartir_local)))
                        },
                         onDismissSyncChanges = { syncViewModel.clearChanges() },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateViewModel.onActivityResumed()
        // El arranque frío ya consulta en LaunchedEffect(Unit); al volver
        // desde segundo plano se revisa con throttle de 15 min.
        if (firstResumeHandled) {
            updateViewModel.checkForUpdateIfStale()
        } else {
            firstResumeHandled = true
        }
    }

    private fun schedulePeriodicUpdateCheck() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(4, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "periodic_update_check",
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    private fun scheduleExtrasRefresh() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<ExtrasRefreshWorker>(1, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "periodic_extras_refresh",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    private fun schedulePeriodicSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val syncRequest = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "periodic_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            syncRequest,
        )
    }

    companion object {
        /** Extra de las notificaciones locales: qué pantalla abrir ([com.rutamercaderistas.util.AvisosLocales]). */
        const val EXTRA_DESTINO = "destino"
    }
}
