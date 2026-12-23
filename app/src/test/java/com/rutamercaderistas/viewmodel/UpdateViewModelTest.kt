package com.rutamercaderistas.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.rutamercaderistas.BuildConfig
import com.rutamercaderistas.data.preferences.PendingUpdate
import com.rutamercaderistas.data.preferences.PreferencesRepository
import com.rutamercaderistas.update.ApkDownloader
import com.rutamercaderistas.update.ApkValidation
import com.rutamercaderistas.update.DownloadResult
import com.rutamercaderistas.update.InstallOutcome
import com.rutamercaderistas.update.InstallStart
import com.rutamercaderistas.update.UpdateChecker
import com.rutamercaderistas.update.UpdateGateway
import com.rutamercaderistas.util.AndroidStringProvider
import com.rutamercaderistas.update.UpdateInstallBus
import com.rutamercaderistas.update.UpdateInfo
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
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
import java.io.File

class UpdateViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var application: Application
    private lateinit var preferencesRepository: PreferencesRepository
    private lateinit var apkFile: File
    private lateinit var apkDownloader: ApkDownloader
    private lateinit var updateChecker: UpdateChecker
    private val installBus = UpdateInstallBus()
    private lateinit var viewModel: UpdateViewModel
    private val createdViewModels = mutableListOf<UpdateViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        application = mockk(relaxed = true)

        apkFile = File.createTempFile("update-test", ".apk").apply { delete() }

        // Almacenamiento en memoria: los tests de restauración dependen de que
        // lo que se persiste se pueda volver a leer, como en DataStore real.
        var pendingStore: PendingUpdate? = null
        var stateStore: UpdateState? = null
        var sessionStore = 0
        var attemptedStore = 0

        preferencesRepository = mockk {
            coEvery { getUpdateSuppressedUntil() } returns 0L
            coEvery { setUpdateSuppressedUntil(any()) } returns Unit
            coEvery { getPendingUpdate() } answers { pendingStore }
            coEvery { setPendingUpdate(any()) } answers { pendingStore = firstArg() }
            coEvery { clearPendingUpdate() } answers {
                pendingStore = null
                sessionStore = 0
                attemptedStore = 0
            }
            coEvery { getUpdateInstallAttemptedCode() } answers { attemptedStore }
            coEvery { setUpdateInstallAttemptedCode(any()) } answers { attemptedStore = firstArg() }
            coEvery { clearUpdateInstallAttemptedCode() } answers { attemptedStore = 0 }
            coEvery { getInstallSessionId() } answers { sessionStore }
            coEvery { setInstallSessionId(any()) } answers { sessionStore = firstArg() }
            coEvery { clearInstallSessionId() } answers { sessionStore = 0 }
            coEvery { getRejectedUpdateTag() } returns ""
            coEvery { setRejectedUpdateTag(any()) } returns Unit
            coEvery { getLastUpdateCheck() } returns 0L
            coEvery { setLastUpdateCheck(any()) } returns Unit
            coEvery { getUpdateState() } answers { stateStore }
            coEvery { setUpdateState(any()) } answers { stateStore = firstArg() }
            coEvery { clearUpdateState() } answers { stateStore = null }
        }

        apkDownloader = mockk()
        updateChecker = mockk()
        coEvery { updateChecker.check(any(), any()) } returns UpdateInfo(
            available = false,
            versionCode = 0,
            versionName = "",
            apkUrl = "",
            error = "sin red",
        )
        every { apkDownloader.apkFile() } returns apkFile
        every { apkDownloader.partialFile() } returns File(apkFile.parentFile, "update.apk.part")
        every { apkDownloader.readApkVersionCode(any()) } returns 0
        coEvery { apkDownloader.validateApk(any(), any(), any(), any(), any()) } returns
            ApkValidation.Ok
        every { apkDownloader.readApkInfo(any()) } returns
            com.rutamercaderistas.update.ApkInfo(
                packageName = "com.rutamercaderistas",
                versionCode = BuildConfig.VERSION_CODE + 1,
                versionName = "12.53",
            )
        every { apkDownloader.canInstallPackages() } returns true
        every { apkDownloader.installApk(any()) } returns InstallStart.Started(1)
        every { apkDownloader.activeInstallSessionIds() } returns emptyList()
        every { apkDownloader.isInstallSessionActive(any()) } returns false
        every { apkDownloader.abandonInstallSession(any()) } returns Unit
        every { apkDownloader.abandonInstallSessions() } returns Unit
        every { apkDownloader.openInstallPermissionSettings() } returns true
        every { apkDownloader.clearDownloadedApk() } returns Unit
        every { apkDownloader.clearPartial() } returns Unit
        coEvery { apkDownloader.installApkStreaming(any(), any(), any(), any(), any(), any()) } returns InstallStart.Started(99)
        coEvery {
            apkDownloader.download(any(), any(), any(), any(), any(), any())
        } returns DownloadResult.Success(apkFile)

        viewModel = track(UpdateViewModel(newGateway(), AndroidStringProvider(application), preferencesRepository))
    }

    private fun newGateway() = UpdateGateway(application, apkDownloader, updateChecker, installBus)

    private fun track(vm: UpdateViewModel): UpdateViewModel {
        createdViewModels.add(vm)
        return vm
    }

    @After
    fun tearDown() {
        createdViewModels.forEach { it.viewModelScope.cancel() }
        createdViewModels.clear()
        apkFile.delete()
        Dispatchers.resetMain()
    }

    private fun awaitOnMain(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10000
        while (System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.advanceUntilIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("Condición no cumplida dentro del timeout")
    }

    private suspend fun awaitCoVerify(timeoutMs: Long = 10000, verification: suspend () -> Unit) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var lastError: Throwable? = null
        while (System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.advanceUntilIdle()
            try {
                verification()
                return
            } catch (e: Throwable) {
                lastError = e
                Thread.sleep(10)
            }
        }
        throw lastError ?: AssertionError("coVerify no cumplido dentro del timeout")
    }

    private fun mockAvailableUpdate(code: Int = 12053, name: String = "12.53", tag: String = "v12.53") {
        coEvery {
            updateChecker.check(any(), any())
        } returns UpdateInfo(
            available = true,
            versionCode = code,
            versionName = name,
            apkUrl = "http://x.apk",
            tag = tag,
        )
    }

    @Test
    fun `initial state is Idle`() {
        assertEquals(UpdateState.Idle, viewModel.state.value)
        assertNull(viewModel.pendingUpdate.value)
    }

    @Test
    fun `available persists pending y descarga sola`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain {
            viewModel.pendingUpdate.value ==
                PendingUpdate("12.53", 12053, "http://x.apk", "v12.53")
        }
        awaitOnMain { viewModel.state.value is UpdateState.ReadyToInstall }
        awaitCoVerify {
            coVerify {
                preferencesRepository.setPendingUpdate(
                    PendingUpdate("12.53", 12053, "http://x.apk", "v12.53"),
                )
            }
        }
    }

    @Test
    fun `second check same version does not restart the download`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.state.value is UpdateState.ReadyToInstall }
        viewModel.checkForUpdate(force = true, showFeedback = false)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(UpdateState.ReadyToInstall::class.java, viewModel.state.value.javaClass)
        coVerify(exactly = 1) {
            apkDownloader.download(any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `restore shows banner for stored newer pending`() = runTest {
        val newer = PendingUpdate("99.99", BuildConfig.VERSION_CODE + 1, "http://x.apk")
        coEvery { preferencesRepository.getPendingUpdate() } returns newer
        val restored = track(UpdateViewModel(newGateway(), AndroidStringProvider(application), preferencesRepository))
        awaitOnMain { restored.pendingUpdate.value == newer }
        // Sin APK descargado, la restauración deja el pendiente pero no inventa estado
        awaitOnMain { restored.state.value == UpdateState.Idle }
    }

    @Test
    fun `stale stored pending is cleared`() = runTest {
        coEvery { preferencesRepository.getPendingUpdate() } returns
            PendingUpdate("11.00", 11000, "http://old.apk")
        val restored = track(UpdateViewModel(newGateway(), AndroidStringProvider(application), preferencesRepository))
        awaitCoVerify { coVerify { preferencesRepository.clearPendingUpdate() } }
        awaitOnMain { restored.pendingUpdate.value == null }
        assertEquals(UpdateState.Idle, restored.state.value)
    }

    @Test
    fun `suppress hides banner but keeps pending`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.state.value !is UpdateState.Idle }
        viewModel.suppressUntilTomorrow()
        awaitOnMain { viewModel.state.value is UpdateState.Idle }
        assertEquals(
            PendingUpdate("12.53", 12053, "http://x.apk", "v12.53"),
            viewModel.pendingUpdate.value,
        )
    }

    @Test
    fun `download verifies and waits for the user to install`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.state.value is UpdateState.ReadyToInstall }
        // La descarga NO abre el instalador por su cuenta.
        verify(exactly = 0) { apkDownloader.installApk(any()) }

        apkFile.writeBytes(ByteArray(2048))
        viewModel.installApk()
        awaitCoVerify {
            coVerify(exactly = 1) { apkDownloader.installApk(any()) }
        }
        awaitCoVerify {
            coVerify(exactly = 1) {
                preferencesRepository.setUpdateInstallAttemptedCode(12053)
            }
        }
        awaitCoVerify {
            coVerify(exactly = 1) { preferencesRepository.setInstallSessionId(1) }
        }
    }

    @Test
    fun `restore with a pending session does not create another`() = runTest {
        val code = BuildConfig.VERSION_CODE + 1
        val newer = PendingUpdate("99.99", code, "http://x.apk", "v99.99")
        coEvery { preferencesRepository.getPendingUpdate() } returns newer
        coEvery { preferencesRepository.getUpdateInstallAttemptedCode() } returns code
        every { apkDownloader.activeInstallSessionIds() } returns listOf(7)
        apkFile.writeBytes(ByteArray(2048))

        val restored = track(UpdateViewModel(newGateway(), AndroidStringProvider(application), preferencesRepository))
        awaitOnMain {
            restored.state.value is UpdateState.Installing
        }

        testDispatcher.scheduler.advanceUntilIdle()
        verify(exactly = 0) { apkDownloader.installApk(any()) }
    }

    @Test
    fun `restore finds a stored session when mySessions is empty`() = runTest {
        val code = BuildConfig.VERSION_CODE + 1
        val newer = PendingUpdate("99.99", code, "http://x.apk", "v99.99")
        coEvery { preferencesRepository.getPendingUpdate() } returns newer
        coEvery { preferencesRepository.getInstallSessionId() } returns 7
        every { apkDownloader.activeInstallSessionIds() } returns emptyList()
        every { apkDownloader.isInstallSessionActive(7) } returns true
        apkFile.writeBytes(ByteArray(2048))

        val restored = track(UpdateViewModel(newGateway(), AndroidStringProvider(application), preferencesRepository))
        awaitOnMain {
            restored.state.value is UpdateState.Installing
        }
        testDispatcher.scheduler.advanceUntilIdle()
        verify(exactly = 0) { apkDownloader.installApk(any()) }
    }

    @Test
    fun `retry install abandons the old session and starts a new one`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value != null }
        apkFile.writeBytes(ByteArray(2048))

        viewModel.retryInstall()
        awaitOnMain { viewModel.state.value is UpdateState.Installing }
        awaitCoVerify {
            coVerify(exactly = 1) { apkDownloader.installApk(any()) }
        }
        verify { apkDownloader.abandonInstallSessions() }
    }

    @Test
    fun `download error shows retryable failure`() = runTest {
        mockAvailableUpdate()
        coEvery {
            apkDownloader.download(any(), any(), any(), any(), any(), any())
        } returns DownloadResult.Error("Sin conexión", retryable = true)
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value != null }
        viewModel.startUpdate()
        awaitOnMain {
            (viewModel.state.value as? UpdateState.Error)?.message == "Sin conexión"
        }
        assertTrue((viewModel.state.value as UpdateState.Error).retryable)
    }

    @Test
    fun `release rejected is remembered so it never loops`() = runTest {
        mockAvailableUpdate()
        coEvery {
            apkDownloader.download(any(), any(), any(), any(), any(), any())
        } returns DownloadResult.Error(
            "La versión descargada no es más reciente",
            retryable = false,
            releaseRejected = true,
        )
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value != null }
        viewModel.startUpdate()
        awaitOnMain {
            (viewModel.state.value as? UpdateState.Error)?.retryable == false
        }
        awaitCoVerify {
            coVerify { preferencesRepository.setRejectedUpdateTag("v12.53") }
        }
    }

    @Test
    fun `cancel download clears partial and returns to available`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value != null }
        viewModel.startUpdate()
        viewModel.cancelDownload()
        awaitOnMain { viewModel.state.value == UpdateState.Idle }
        awaitCoVerify { coVerify { apkDownloader.clearPartial() } }
    }

    @Test
    fun `startUpdate with insufficient space shows message and does not download`() = runTest {
        coEvery {
            updateChecker.check(any(), any())
        } returns UpdateInfo(
            available = true,
            versionCode = 12053,
            versionName = "12.53",
            apkUrl = "http://x.apk",
            tag = "v12.53",
            apkSize = 50_000_000L, // 50 MB
        )
        viewModel.checkForUpdate(force = true, showFeedback = false)
        // Esperar la descarga automática: si se cancela antes de que arranque,
        // puede arrancar después y ganarle a la descarga manual.
        awaitCoVerify {
            coVerify(exactly = 1) { apkDownloader.download(any(), any(), any(), any(), any(), any()) }
        }
        viewModel.cancelDownload()
        awaitOnMain { viewModel.state.value == UpdateState.Idle }

        // El chequeo automático ya terminó; ahora se prueba el guard
        // específico de la acción manual de descarga.
        val mockFilesDir = mockk<File>(relaxed = true)
        every { mockFilesDir.usableSpace } returns 10_000_000L // 10 MB libre
        every { application.filesDir } returns mockFilesDir
        every { application.getString(any(), any(), any()) } returns
            "No hay espacio suficiente. Libera 110 MB e inténtalo de nuevo."

        viewModel.startUpdate()
        testDispatcher.scheduler.advanceUntilIdle()

        awaitOnMain { viewModel.message.value != null }
        assertTrue(viewModel.message.value!!.contains("No hay espacio suficiente"))
        // No debe haber iniciado una segunda descarga manual.
        awaitCoVerify {
            coVerify(exactly = 1) { apkDownloader.download(any(), any(), any(), any(), any(), any()) }
        }
        assertEquals(UpdateState.Idle, viewModel.state.value)
    }

    @Test
    fun `network error keeps pending and shows message`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value != null }
        coEvery {
            updateChecker.check(any(), any())
        } returns UpdateInfo(
            available = false,
            versionCode = 0,
            versionName = "",
            apkUrl = "",
            error = "Sin conexión a internet",
        )
        viewModel.checkForUpdate(force = true, showFeedback = true)
        awaitOnMain { viewModel.message.value != null }
        assertNotNull(viewModel.pendingUpdate.value)
        coVerify(exactly = 0) { preferencesRepository.clearPendingUpdate() }
    }

    @Test
    fun `up to date clears pending and apk`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value != null }
        coEvery {
            updateChecker.check(any(), any())
        } returns UpdateInfo(available = false, versionCode = 0, versionName = "", apkUrl = "")
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value == null }
        awaitCoVerify { coVerify { preferencesRepository.clearPendingUpdate() } }
        verify { apkDownloader.clearDownloadedApk() }
    }

    @Test
    fun `launch check auto starts the download`() = runTest {
        mockAvailableUpdate()
        apkFile.writeBytes(ByteArray(2048))
        viewModel.onActivityResumed()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.state.value is UpdateState.ReadyToInstall || viewModel.state.value is UpdateState.Installing }
        coVerify(exactly = 1) {
            apkDownloader.download(any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `install without permission opens settings`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value != null }
        apkFile.writeBytes(ByteArray(2048))
        every { apkDownloader.canInstallPackages() } returns false
        viewModel.installApk()
        awaitCoVerify { coVerify { apkDownloader.openInstallPermissionSettings() } }
        verify(exactly = 0) { apkDownloader.installApk(any()) }
    }

    @Test
    fun `pending stores published size and sha`() = runTest {
        val sha = "a".repeat(64)
        coEvery {
            updateChecker.check(any(), any())
        } returns UpdateInfo(
            available = true,
            versionCode = 12053,
            versionName = "12.53",
            apkUrl = "http://x.apk",
            tag = "v12.53",
            apkSize = 1234L,
            apkSha256 = sha,
        )
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain {
            viewModel.pendingUpdate.value ==
                PendingUpdate("12.53", 12053, "http://x.apk", "v12.53", 1234L, sha)
        }
        awaitCoVerify {
            coVerify {
                preferencesRepository.setPendingUpdate(
                    PendingUpdate("12.53", 12053, "http://x.apk", "v12.53", 1234L, sha),
                )
            }
        }
    }

    @Test
    fun `install blocks apk signed with another certificate`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.pendingUpdate.value != null }
        apkFile.writeBytes(ByteArray(2048))
        val message =
            "El APK está firmado con un certificado distinto al de esta app. Por seguridad no se instala."
        coEvery { apkDownloader.validateApk(any(), any(), any(), any(), any()) } returns
            ApkValidation.Failed(message, retryable = false)
        viewModel.installApk()
        awaitOnMain {
            (viewModel.state.value as? UpdateState.Error)?.message == message
        }
        verify(exactly = 0) { apkDownloader.installApk(any()) }
        verify { apkDownloader.clearDownloadedApk() }
    }

    @Test
    fun `restore does not mark invalid apk ready`() = runTest {
        val pending = PendingUpdate(
            "99.99",
            BuildConfig.VERSION_CODE + 1,
            "http://x.apk",
            "v99.99",
            2048L,
            "a".repeat(64),
        )
        coEvery { preferencesRepository.getPendingUpdate() } returns pending
        apkFile.writeBytes(ByteArray(2048))
        coEvery { apkDownloader.validateApk(any(), any(), any(), any(), any()) } returns
            ApkValidation.Failed("La verificación SHA-256 del APK falló")
        val restored = track(UpdateViewModel(newGateway(), AndroidStringProvider(application), preferencesRepository))
        awaitOnMain {
            (restored.state.value as? UpdateState.Error)?.message?.contains("SHA-256") == true
        }
        verify { apkDownloader.clearDownloadedApk() }
    }

    @Test
    fun `integrity error surfaces its specific message`() = runTest {
        coEvery {
            updateChecker.check(any(), any())
        } returns UpdateInfo(
            available = false,
            versionCode = 0,
            versionName = "",
            apkUrl = "",
            error = "El release no publica el SHA-256 del APK",
        )
        viewModel.checkForUpdate(force = true, showFeedback = true)
        awaitOnMain {
            viewModel.message.value == "El release no publica el SHA-256 del APK"
        }
    }

    @Test
    fun `launch check respects suppress until tomorrow`() = runTest {
        mockAvailableUpdate()
        coEvery { preferencesRepository.getUpdateSuppressedUntil() } returns Long.MAX_VALUE
        viewModel.checkForUpdateOnLaunch()
        awaitOnMain { viewModel.pendingUpdate.value != null }
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(UpdateState.Idle, viewModel.state.value)
        coVerify(exactly = 0) {
            apkDownloader.download(any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `stale install session outcome is ignored`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.state.value is UpdateState.ReadyToInstall }
        apkFile.writeBytes(ByteArray(2048))
        viewModel.installApk()
        awaitOnMain { (viewModel.state.value as? UpdateState.Installing)?.sessionId == 1 }

        installBus.post(InstallOutcome.Failed(sessionId = 99, message = "sesión vieja"))
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.state.value is UpdateState.Installing)

        installBus.post(InstallOutcome.Failed(sessionId = 1, message = "cancelada"))
        awaitOnMain { viewModel.state.value is UpdateState.Error }
    }

    @Test
    fun `install success clears persisted state`() = runTest {
        mockAvailableUpdate()
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.state.value is UpdateState.ReadyToInstall }
        apkFile.writeBytes(ByteArray(2048))
        viewModel.installApk()
        awaitOnMain { (viewModel.state.value as? UpdateState.Installing)?.sessionId == 1 }

        installBus.post(InstallOutcome.Success(1))
        awaitOnMain { viewModel.state.value is UpdateState.Installed }
        awaitCoVerify { coVerify { preferencesRepository.clearPendingUpdate() } }
        awaitCoVerify { coVerify { preferencesRepository.clearUpdateState() } }
    }

    @Test
    fun `install falls back to streaming when normal install fails due to space`() = runTest {
        mockAvailableUpdate()
        coEvery {
            updateChecker.check(any(), any())
        } returns UpdateInfo(
            available = true,
            versionCode = 12053,
            versionName = "12.53",
            apkUrl = "http://x.apk",
            tag = "v12.53",
            apkSize = 2048L,
            apkSha256 = "a".repeat(64),
        )
        viewModel.checkForUpdate(force = true, showFeedback = false)
        awaitOnMain { viewModel.state.value is UpdateState.ReadyToInstall }
        apkFile.writeBytes(ByteArray(2048))

        // Primera llamada falla por espacio, segunda (streaming) ok
        var callCount = 0
        every { apkDownloader.installApk(any()) } answers {
            callCount++
            if (callCount == 1) {
                InstallStart.Error("No hay espacio suficiente. Libera 100 MB e inténtalo de nuevo.")
            } else {
                InstallStart.Started(2)
            }
        }
        coEvery { apkDownloader.installApkStreaming(any(), any(), any(), any(), any(), any()) } returns InstallStart.Started(2)

        viewModel.installApk()
        awaitCoVerify {
            coVerify(exactly = 1) { apkDownloader.installApk(any()) }
            coVerify(exactly = 1) { apkDownloader.installApkStreaming(any(), any(), any(), any(), any(), any()) }
        }
        awaitOnMain { (viewModel.state.value as? UpdateState.Installing)?.sessionId == 2 }
    }
}
