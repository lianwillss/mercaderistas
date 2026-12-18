package com.rutamercaderistas.util

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import com.rutamercaderistas.BuildConfig
import com.rutamercaderistas.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Latido anónimo (ID de instalación, plataforma y versión) hacia el endpoint de Apps Script que
 * lee el módulo "Uso de la app" de iOS. Solo con la app en primer plano; falla en silencio y no
 * muestra nada al usuario. Sin URL o token en [Constants] no envía nada.
 */
class Presencia(
    private val context: Context,
    private val url: String = Constants.PRESENCIA_URL,
    private val token: String = Constants.PRESENCIA_TOKEN,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    internal fun idInstalacion(): String =
        prefs.getString(KEY_ID, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(KEY_ID, it).apply()
        }

    internal fun cuerpo(): String = JSONObject()
        .put("t", token)
        .put("id", idInstalacion())
        .put("p", "android")
        .put("v", BuildConfig.VERSION_NAME)
        .put("c", BuildConfig.VERSION_CODE)
        .put("m", modelo())
        .toString()

    /** "samsung SM-A135F", "Google Pixel 8": fabricante + modelo, sin repetir el fabricante. */
    private fun modelo(): String {
        val fabricante = Build.MANUFACTURER.orEmpty().trim()
        val modelo = Build.MODEL.orEmpty().trim()
        return if (modelo.startsWith(fabricante, ignoreCase = true)) modelo else "$fabricante $modelo".trim()
    }

    /** Envía un latido. Devuelve false si no hay configuración o falla la red. */
    fun latido(): Boolean {
        if (url.isBlank() || token.isBlank()) return false
        val req = Request.Builder()
            .url(url)
            .post(cuerpo().toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .build()
        return runCatching { client.newCall(req).execute().use { it.isSuccessful } }
            .onFailure { Timber.d(it, "Latido de presencia fallido") }
            .getOrDefault(false)
    }

    /** Un latido al abrir y otro cada ~4 min mientras haya alguna actividad visible. */
    fun iniciar(app: Application) {
        if (url.isBlank() || token.isBlank()) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var visibles = 0
        var tarea: Job? = null
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (visibles++ == 0) {
                    tarea = scope.launch {
                        while (isActive) {
                            latido()
                            delay(INTERVALO_MS)
                        }
                    }
                }
            }

            override fun onActivityStopped(activity: Activity) {
                if (--visibles == 0) tarea?.cancel()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    companion object {
        const val INTERVALO_MS = 240_000L
        private const val PREFS = "presencia"
        private const val KEY_ID = "id"
    }
}
