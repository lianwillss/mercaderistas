package com.rutamercaderistas

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.rutamercaderistas.pdf.ManualFile
import com.rutamercaderistas.data.preferences.PreferencesRepository
import com.rutamercaderistas.data.stock.sync.StockSyncNotifier
import com.rutamercaderistas.update.ApkDownloader
import com.rutamercaderistas.update.AppVersion
import com.rutamercaderistas.update.InstalledVersion
import com.rutamercaderistas.update.UpdateChecker
import com.rutamercaderistas.util.AvisosLocales
import com.rutamercaderistas.util.Presencia
import com.rutamercaderistas.worker.ManualDownloadWorker
import com.rutamercaderistas.data.rutero.SYNC_CHANNEL_ID
import dagger.hilt.android.HiltAndroidApp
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
    lateinit var apkDownloader: ApkDownloader

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        createNotificationChannels()
        Presencia(this).iniciar(this)
        cleanTempApk()
        runUpgradeCleanup()
        // El manual de marcas no va en el APK: se baja una vez, en cuanto haya red.
        applicationScope.launch {
            val app = this@MercaderistasApp
            if (!ManualFile.isReady(ManualFile.file(app))) ManualDownloadWorker.enqueue(app)
        }
    }

    private fun cleanTempApk() {
        applicationScope.launch {
            val installed = InstalledVersion.buildConfig()
            val pending = preferencesRepository.getPendingUpdate()
            val pendingNewer = pending != null && UpdateChecker.isPendingNewer(
                pending.versionTag,
                pending.versionCode,
                installed,
            )
            val dir = apkDownloader.apkDir()
            val apk = apkDownloader.apkFile()
            val apkInfo = if (apk.exists()) apkDownloader.readApkInfo(apk) else null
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
        // El manual de otra versión no sirve (su índice de páginas cambia); el vigente se conserva.
        ManualFile.file(this).let { if (!ManualFile.isReady(it)) it.delete() }
        // Promociones y el escaneo OCR de marcas se eliminaron: se borran sus restos.
        File(filesDir, "datastore/brand_pages.preferences_pb").delete()
        WorkManager.getInstance(this).apply {
            cancelUniqueWork("promotion_refresh")
            cancelUniqueWork("daily_promotion_notification")
        }
        preferencesRepository.clearPendingUpdate()
        preferencesRepository.clearUpdateState()
        preferencesRepository.setRejectedUpdateTag("")
        preferencesRepository.setUpdateSuppressedUntil(0)
        preferencesRepository.setLastVersionCode(BuildConfig.VERSION_CODE)
    }

    private fun createNotificationChannels() {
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
        manager.createNotificationChannel(sincronizacion)
        manager.createNotificationChannel(stock)
        // El actualizador ya no usa notificaciones: se elimina el canal
        // viejo para que no queden avisos "Actualización disponible".
        runCatching { manager.deleteNotificationChannel("app_updates") }
        runCatching { manager.deleteNotificationChannel("promociones") }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
