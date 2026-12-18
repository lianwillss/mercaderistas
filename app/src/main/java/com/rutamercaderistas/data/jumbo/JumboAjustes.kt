package com.rutamercaderistas.data.jumbo

import android.content.Context
import androidx.core.content.edit
import android.content.SharedPreferences
import com.rutamercaderistas.util.AvisosLocales
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Preferencias chicas del módulo Ofertas (las pruebas usan una versión en memoria). */
interface JumboAjustes {
    /** Vínculos manuales marca del rutero → marca de Jumbo. */
    fun alias(): Map<String, String>
    fun guardarAlias(alias: Map<String, String>)

    /** Epoch ms del último intento automático (0 = nunca). */
    fun ultimoIntentoAuto(): Long
    fun setUltimoIntentoAuto(ms: Long)

    /** Día ("yyyy-MM-dd") en que se avisó por última vez que algo termina mañana. */
    fun avisoVence(): String?
    fun setAvisoVence(dia: String)

    /** ¿Ya se pidió el permiso de notificaciones desde Ofertas? (se pide una sola vez) */
    fun permisoPedido(): Boolean
    fun setPermisoPedido()
}

/** Avisos locales de Ofertas: "ofertas nuevas" y "termina mañana". */
interface JumboAvisos {
    fun nuevas(titulo: String, cuerpo: String)
    fun vence(titulo: String, cuerpo: String)
}

@Singleton
class PrefsJumboAjustes @Inject constructor(
    @ApplicationContext context: Context,
) : JumboAjustes {
    private val prefs: SharedPreferences = context.getSharedPreferences("jumbo_ofertas", Context.MODE_PRIVATE)

    override fun alias(): Map<String, String> = runCatching {
        val json = JSONObject(prefs.getString(KEY_ALIAS, null) ?: return emptyMap())
        json.keys().asSequence().associateWith { json.getString(it) }
    }.getOrDefault(emptyMap())

    override fun guardarAlias(alias: Map<String, String>) {
        val json = JSONObject()
        alias.forEach { (k, v) -> json.put(k, v) }
        prefs.edit { putString(KEY_ALIAS, json.toString()) }
    }

    override fun ultimoIntentoAuto(): Long = prefs.getLong(KEY_ULTIMO_INTENTO, 0L)

    override fun setUltimoIntentoAuto(ms: Long) {
        prefs.edit { putLong(KEY_ULTIMO_INTENTO, ms) }
    }

    override fun avisoVence(): String? = prefs.getString(KEY_AVISO_VENCE, null)

    override fun setAvisoVence(dia: String) {
        prefs.edit { putString(KEY_AVISO_VENCE, dia) }
    }

    override fun permisoPedido(): Boolean = prefs.getBoolean(KEY_PERMISO_PEDIDO, false)

    override fun setPermisoPedido() {
        prefs.edit { putBoolean(KEY_PERMISO_PEDIDO, true) }
    }

    private companion object {
        const val KEY_PERMISO_PEDIDO = "permiso_pedido"
        const val KEY_ALIAS = "alias"
        const val KEY_ULTIMO_INTENTO = "ultimo_intento_auto"
        const val KEY_AVISO_VENCE = "aviso_vence"
    }
}

@Singleton
class NotificacionesJumbo @Inject constructor(
    @ApplicationContext private val context: Context,
) : JumboAvisos {
    override fun nuevas(titulo: String, cuerpo: String) = AvisosLocales.publicar(
        context, AvisosLocales.CANAL_OFERTAS, ID_NUEVAS, titulo, cuerpo, AvisosLocales.DESTINO_OFERTAS,
    )

    override fun vence(titulo: String, cuerpo: String) = AvisosLocales.publicar(
        context, AvisosLocales.CANAL_OFERTAS, ID_VENCE, titulo, cuerpo, AvisosLocales.DESTINO_OFERTAS,
    )

    private companion object {
        const val ID_NUEVAS = 2001
        const val ID_VENCE = 2002
    }
}
