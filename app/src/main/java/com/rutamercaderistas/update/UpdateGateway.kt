package com.rutamercaderistas.update

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharedFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Única frontera con Android del flujo de actualización: archivos del APK,
 * espacio en disco, versión instalada y sesiones de PackageInstaller. El
 * ViewModel solo habla con esta clase, así no necesita un `Context` y las
 * piezas de abajo ([ApkDownloader], [InstalledVersion]) pueden cambiar sin tocarlo.
 */
@Singleton
class UpdateGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apkDownloader: ApkDownloader,
    private val updateChecker: UpdateChecker,
    private val installBus: UpdateInstallBus,
) {
    fun installedVersion(): InstalledVersion = InstalledVersion.provider(context)

    /** Resultados asíncronos de la sesión de PackageInstaller (sin notificaciones). */
    val installEvents: SharedFlow<InstallOutcome> get() = installBus.events

    suspend fun check(installed: InstalledVersion, rejectedTag: String = ""): UpdateInfo =
        updateChecker.check(installed, rejectedTag)

    fun apkFile(): File = apkDownloader.apkFile()

    /** Espacio libre en el almacenamiento interno de la app; 0 si no se puede medir. */
    fun usableSpace(): Long = context.filesDir?.usableSpace ?: 0L

    fun clearDownloadedApk() = apkDownloader.clearDownloadedApk()

    fun clearPartial() = apkDownloader.clearPartial()

    fun readApkInfo(apk: File): ApkInfo? = apkDownloader.readApkInfo(apk)

    fun canInstallPackages(): Boolean = apkDownloader.canInstallPackages()

    fun openInstallPermissionSettings(): Boolean = apkDownloader.openInstallPermissionSettings()

    fun openStorageCleaner(): Boolean = apkDownloader.openStorageCleaner()

    fun installApk(apk: File): InstallStart = apkDownloader.installApk(apk)

    fun isInstallSessionActive(sessionId: Int): Boolean =
        apkDownloader.isInstallSessionActive(sessionId)

    fun activeInstallSessionIds(): List<Int> = apkDownloader.activeInstallSessionIds()

    fun abandonInstallSession(sessionId: Int) = apkDownloader.abandonInstallSession(sessionId)

    fun abandonInstallSessions() = apkDownloader.abandonInstallSessions()

    suspend fun download(
        apkUrl: String,
        expectedSize: Long = 0L,
        expectedSha256: String = "",
        expectedVersionName: String = "",
        expectedVersionCode: Int = 0,
        onProgress: suspend (DownloadProgress) -> Unit = {},
    ): DownloadResult = apkDownloader.download(
        apkUrl, expectedSize, expectedSha256, expectedVersionName, expectedVersionCode, onProgress,
    )

    suspend fun validateApk(
        apkFile: File,
        expectedSize: Long,
        expectedSha256: String,
        expectedVersionName: String = "",
        expectedVersionCode: Int = 0,
    ): ApkValidation = apkDownloader.validateApk(
        apkFile, expectedSize, expectedSha256, expectedVersionName, expectedVersionCode,
    )

    suspend fun installApkStreaming(
        apkUrl: String,
        expectedSize: Long,
        expectedSha256: String = "",
        expectedVersionName: String = "",
        expectedVersionCode: Int = 0,
        onProgress: ((Long, Long) -> Unit)? = null,
    ): InstallStart = apkDownloader.installApkStreaming(
        apkUrl, expectedSize, expectedSha256, expectedVersionName, expectedVersionCode, onProgress,
    )
}
