package com.rutamercaderistas.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import com.rutamercaderistas.R
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import timber.log.Timber

/**
 * Recibe el estado de la sesión de PackageInstaller. Si el sistema exige
 * confirmación, abre el intent de usuario que devuelve en EXTRA_INTENT;
 * si no, reporta éxito o el motivo del fallo al ViewModel.
 *
 * El mensaje de Android (EXTRA_STATUS_MESSAGE) no se muestra: se traduce el
 * código a un texto claro y el original queda solo en el log.
 */
class UpdateInstallReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    internal interface BusEntryPoint {
        fun installBus(): UpdateInstallBus
    }

    override fun onReceive(context: Context, intent: Intent) {
        val bus = EntryPointAccessors
            .fromApplication(context.applicationContext, BusEntryPoint::class.java)
            .installBus()
        if (intent.action != ApkDownloader.ACTION_INSTALL_STATUS) return

        // Identidad de la sesión: un estado atrasado de una sesión abandonada
        // no debe marcar como fallido el intento en curso.
        val sessionId = intent.getIntExtra(ApkDownloader.EXTRA_SESSION_ID, 0)
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE,
        )
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java,
                )
                if (confirmation == null) {
                    Timber.w("Instalación sin intent de confirmación del sistema")
                    bus.post(
                        InstallOutcome.Failed(
                            sessionId = sessionId,
                            message = context.getString(R.string.update_instalacion_error),
                        ),
                    )
                    return
                }
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirmation) }.onFailure {
                    Timber.w(it, "No se pudo abrir la confirmación de instalación")
                    bus.post(
                        InstallOutcome.Failed(
                            sessionId = sessionId,
                            message = context.getString(R.string.update_instalacion_error),
                        ),
                    )
                }
            }
            PackageInstaller.STATUS_SUCCESS ->
                bus.post(InstallOutcome.Success(sessionId))
            else -> {
                val raw = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Timber.w(
                    "Instalación fallida: %s (%d)",
                    UpdateInstallErrors.statusName(status),
                    status,
                )
                Timber.d("Mensaje técnico del instalador: %s", raw)
                bus.post(
                    InstallOutcome.Failed(
                        sessionId = sessionId,
                        message = context.getString(UpdateInstallErrors.messageRes(status)),
                    ),
                )
            }
        }
    }
}
