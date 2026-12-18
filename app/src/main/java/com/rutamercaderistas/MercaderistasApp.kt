package com.rutamercaderistas

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.rutamercaderistas.data.preferences.BrandPagesRepository
import com.rutamercaderistas.data.preferences.PreferencesRepository
import com.rutamercaderistas.data.stock.DemoStockRepository
import com.rutamercaderistas.data.stock.sync.StockSyncNotifier
import com.rutamercaderistas.update.ApkDownloader
import com.rutamercaderistas.update.AppVersion
import com.rutamercaderistas.update.InstalledVersion
import com.rutamercaderistas.update.UpdateChecker
import com.rutamercaderistas.util.AvisosLocales
import com.rutamercaderistas.data.rutero.SYNC_CHANNEL_ID
import dagger.hilt.android.HiltAndroidApp
import io.sentry.android.core.SentryAndroid
import io.sentry.android.timber.SentryTimberIntegration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import timber.log.Timber

@HiltAndroidApp
class MercaderistasApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    @Inject
    lateinit var brandPagesRepository: BrandPagesRepository

    @Inject
    lateinit var demoStockRepository: DemoStockRepository

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        initSentry()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        createNotificationChannels()
        cleanTempApk()
        runUpgradeCleanup()
        // El snapshot de stock (~13k filas) se parsea fuera del hilo principal.
        applicationScope.launch { demoStockRepository.precargar() }
    }

    private fun initSentry() {
        val dsn = BuildConfig.SENTRY_DSN
        if (dsn.isBlank()) return
        try {
            SentryAndroid.init(this) { options ->
                options.dsn = dsn
                options.tracesSampleRate = 0.2
                options.environment = BuildConfig.BUILD_TYPE
                options.addIntegration(SentryTimberIntegration())
            }
        } catch (e: Exception) {
            Timber.w(e, "Sentry initialization failed")
        }
    }

    private fun cleanTempApk() {
        applicationScope.launch {
            val context = this@MercaderistasApp
            val installed = InstalledVersion.buildConfig()
            val pending = preferencesRepository.getPendingUpdate()
            val pendingNewer = pending != null && UpdateChecker.isPendingNewer(
                pending.versionTag,
                pending.versionCode,
                installed,
            )
            val dir = ApkDownloader.apkDir(context)
            val apk = ApkDownloader.apkFile(context)
            val apkInfo = if (apk.exists()) ApkDownloader.readApkInfo(context, apk) else null
            val apkValid = apkInfo != null &&
                AppVersion.isApkNewer(apkInfo.versionName, apkInfo.versionCode, installed)

            // Se conserva el APK listo o el .part de una descarga en curso.
            if (apkValid || pendingNewer) {
                Timber.i("Se conserva la descarga pendiente de instalación")
                if (!apkValid && apk.exists()) apk.delete()
                dir.listFiles()
                    ?.filter { it.name != ApkDownloader.APK_NAME && it.name != ApkDownloader.PART_NAME }
                    ?.forEach { it.deleteRecursively() }
            } else {
                dir.deleteRecursively()
            }
            // Ruta legacy de versiones anteriores.
            File(cacheDir, "apk").deleteRecursively()
        }
    }

    private fun runUpgradeCleanup() {
        applicationScope.launch {
            val lastVersion = preferencesRepository.getLastVersionCode()
            if (lastVersion != BuildConfig.VERSION_CODE) {
                Timber.i("Actualización detectada: $lastVersion → ${BuildConfig.VERSION_CODE}. Limpiando caché…")
                // Solo si venía de una versión instalada (no estreno) y no
                // es una downgrade: el aviso se muestra una vez al abrir.
                if (lastVersion in 1 until BuildConfig.VERSION_CODE) {
                    preferencesRepository.setPendingUpgradeNotice(BuildConfig.VERSION_NAME)
                }
                performUpgradeCleanup(lastVersion)
            }
        }
    }

    private suspend fun performUpgradeCleanup(previousVersion: Int) {
        // Ya hay una versión instalada: el aviso, el APK y la descarga sobran.
        File(filesDir, ApkDownloader.UPDATES_DIR).deleteRecursively()
        cacheDir.deleteRecursively()
        File(filesDir, "thumbnails").deleteRecursively()
        File(filesDir, com.rutamercaderistas.pdf.BrandReference.PDF_FILE_NAME).delete()
        brandPagesRepository.clearAll()
        preferencesRepository.clearPendingUpdate()
        preferencesRepository.clearUpdateState()
        preferencesRepository.setRejectedUpdateTag("")
        preferencesRepository.setUpdateSuppressedUntil(0)
        preferencesRepository.setLastVersionCode(BuildConfig.VERSION_CODE)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val promociones = NotificationChannel(
                "promociones",
                "Promociones",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notificaciones de promociones por vencer"
            }
            val sincronizacion = NotificationChannel(
                SYNC_CHANNEL_ID,
                getString(R.string.notif_canal_sync_nombre),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = getString(R.string.notif_canal_sync_desc)
            }
            val stock = NotificationChannel(
                StockSyncNotifier.CANAL,
                "Actualización de stock",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Progreso de la descarga de stock desde KPI One"
                setShowBadge(false)
            }
            val ofertas = NotificationChannel(
                AvisosLocales.CANAL_OFERTAS,
                "Ofertas Jumbo",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Ofertas nuevas de tus marcas y las que terminan mañana"
            }
            val novedades = NotificationChannel(
                AvisosLocales.CANAL_NOVEDADES,
                "Novedades KPI One",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Comunicados nuevos de KPI One"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(ofertas)
            manager.createNotificationChannel(novedades)
            manager.createNotificationChannel(promociones)
            manager.createNotificationChannel(sincronizacion)
            manager.createNotificationChannel(stock)
            // El actualizador ya no usa notificaciones: se elimina el canal
            // viejo para que no queden avisos "Actualización disponible".
            runCatching { manager.deleteNotificationChannel("app_updates") }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
