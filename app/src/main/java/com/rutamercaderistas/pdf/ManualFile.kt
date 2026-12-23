package com.rutamercaderistas.pdf

import android.content.Context
import com.rutamercaderistas.Constants
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * El manual de marcas no va en el APK: se descarga una vez a `filesDir` y desde
 * ahí sirve sin conexión. Se verifica tamaño y SHA-256, así una descarga cortada
 * o ajena nunca queda como si fuera el manual.
 */
object ManualFile {
    const val NAME = "manual_marcas.pdf"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun file(context: Context): File = File(context.filesDir, NAME)

    fun isReady(file: File, size: Long = Constants.MANUAL_BYTES): Boolean = file.length() == size

    /**
     * Deja el manual listo y devuelve el archivo, o null si no se pudo descargar.
     * Bloquea (~14 MB): llamar fuera del hilo principal. Sincronizado para que la
     * descarga en segundo plano y el visor no bajen dos veces a la vez.
     */
    @Synchronized
    fun ensure(
        dest: File,
        url: String = Constants.MANUAL_URL,
        size: Long = Constants.MANUAL_BYTES,
        sha256: String = Constants.MANUAL_SHA256,
    ): File? {
        if (isReady(dest, size)) return dest
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val digest = MessageDigest.getInstance("SHA-256")
                DigestInputStream(response.body.byteStream(), digest).use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                if (tmp.length() != size || hash != sha256) throw IOException("El manual descargado no coincide")
            }
            if (!tmp.renameTo(dest)) throw IOException("No se pudo renombrar ${tmp.name}")
            dest
        } catch (e: Exception) {
            Timber.w(e, "No se pudo descargar el manual")
            tmp.delete()
            null
        }
    }
}
