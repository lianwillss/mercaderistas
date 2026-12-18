package com.rutamercaderistas.data.rutero

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rutamercaderistas.MainActivity
import com.rutamercaderistas.R
import com.rutamercaderistas.util.StringProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

const val SYNC_CHANNEL_ID = "sincronizacion"

/** Avisa que un sync del rutero cambió algo de la ruta de hoy. */
interface RutaHoyNotifier {
    fun avisar(locales: List<String>)
}

@Singleton
class AndroidRutaHoyNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val strings: StringProvider,
) : RutaHoyNotifier {

    override fun avisar(locales: List<String>) {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val names = locales.take(3).joinToString(", ") +
            if (locales.size > 3) " " + strings.get(R.string.notif_y_mas, locales.size - 3) else ""
        val notification = NotificationCompat.Builder(context, SYNC_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_foreground)
            .setContentTitle(strings.get(R.string.sync_ruta_hoy_titulo))
            .setContentText(names)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(strings.get(R.string.sync_ruta_hoy_texto, locales.joinToString("\n• ", prefix = "• ")))
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(1002, notification)
    }
}
