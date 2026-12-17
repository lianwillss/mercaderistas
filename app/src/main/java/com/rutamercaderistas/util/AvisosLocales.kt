package com.rutamercaderistas.util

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

/** Notificaciones locales que abren la app en una pantalla concreta ([MainActivity.EXTRA_DESTINO]). */
object AvisosLocales {
    const val CANAL_OFERTAS = "ofertas_jumbo"
    const val CANAL_NOVEDADES = "novedades_kpi"

    const val DESTINO_OFERTAS = "ofertas"
    const val DESTINO_NOVEDADES = "novedades"

    fun publicar(
        context: Context,
        canal: String,
        id: Int,
        titulo: String,
        cuerpo: String,
        destino: String,
    ) {
        // Sin el permiso (Android 13+) no se avisa: la pantalla muestra lo mismo al abrirla.
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_DESTINO, destino)
        }
        val pendiente = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notificacion = NotificationCompat.Builder(context, canal)
            .setSmallIcon(R.mipmap.ic_launcher_foreground)
            .setContentTitle(titulo)
            .setContentText(cuerpo)
            .setStyle(NotificationCompat.BigTextStyle().bigText(cuerpo))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendiente)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notificacion)
    }
}
