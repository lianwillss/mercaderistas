package com.rutamercaderistas.update

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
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
) {
    fun installedVersion(): InstalledVersion = InstalledVersion.provider(context)

    fun apkFile(): File = ApkDownloader.apkFile(context)

    /** Espacio libre en el almacenamiento interno de la app; 0 si no se puede medir. */
    fun usableSpace(): Long = context.filesDir?.usableSpace ?: 0L

    fun clearDownloadedApk() = ApkDownloader.clearDownloadedApk(context)

    fun clearPartial() = ApkDownloader.clearPartial(context)

    fun readApkInfo(apk: File): ApkInfo? = ApkDownloader.readApkInfo(context, apk)

    fun canInstallPackages(): Boolean = ApkDownloader.canInstallPackages(context)

    fun openInstallPermissionSettings(): Boolean = ApkDownloader.openInstallPermissionSettings(context)

    fun openStorageCleaner(): Boolean = ApkDownloader.openStorageCleaner(context)

    fun installApk(apk: File): InstallStart = ApkDownloader.installApk(context, apk)

    fun isInstallSessionActive(sessionId: Int): Boolean =
        ApkDownloader.isInstallSessionActive(context, sessionId)

    fun activeInstallSessionIds(): List<Int> = ApkDownloader.activeInstallSessionIds(context)

    fun abandonInstallSession(sessionId: Int) = ApkDownloader.abandonInstallSession(context, sessionId)

    fun abandonInstallSessions() = ApkDownloader.abandonInstallSessions(context)

    suspend fun download(
        apkUrl: String,
        expectedSize: Long = 0L,
        expectedSha256: String = "",
        expectedVersionName: String = "",
        expectedVersionCode: Int = 0,
        onProgress: suspend (DownloadProgress) -> Unit = {},
    ): DownloadResult = ApkDownloader.download(
        context, apkUrl, expectedSize, expectedSha256, expectedVersionName, expectedVersionCode, onProgress,
    )

    suspend fun validateApk(
        apkFile: File,
        expectedSize: Long,
        expectedSha256: String,
        expectedVersionName: String = "",
        expectedVersionCode: Int = 0,
    ): ApkValidation = ApkDownloader.validateApk(
        context, apkFile, expectedSize, expectedSha256, expectedVersionName, expectedVersionCode,
    )

    suspend fun installApkStreaming(
        apkUrl: String,
        expectedSize: Long,
        expectedSha256: String = "",
        expectedVersionName: String = "",
        expectedVersionCode: Int = 0,
        onProgress: ((Long, Long) -> Unit)? = null,
    ): InstallStart = ApkDownloader.installApkStreaming(
        context, apkUrl, expectedSize, expectedSha256, expectedVersionName, expectedVersionCode, onProgress,
    )
}
