package com.rutamercaderistas.data.novedades

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Comunicado de KPI One (`GET /api/circulares/novedades`). Solo lectura: la app nunca registra
 * "leída"/"entendido" (`POST /api/circulares/:id/vista`), eso queda para KPI One.
 */
@Serializable
data class Novedad(
    val id: String,
    val titulo: String,
    val cuerpo: String = "",
    /** Epoch ms de vigencia desde; null si no trae fecha. */
    val desde: Long? = null,
    val adjuntos: List<Adjunto> = emptyList(),
    val cadenas: List<String> = emptyList(),
    val marcas: List<String> = emptyList(),
    val version: Int = 1,
    /** Ya no vigente (se ve con "Ver novedades anteriores"). */
    val anterior: Boolean = false,
    val entendido: Boolean = false,
) {
    @Serializable
    data class Adjunto(
        val key: String,
        val nombre: String,
        val tipo: Tipo,
        val url: String,
    ) {
        @Serializable
        enum class Tipo { IMAGEN, VIDEO, PDF, OTRO }
    }

    /** Como la web: vigente y sin "Entendido". */
    val pendiente: Boolean get() = !anterior && !entendido

    /** "CADENA · MARCA" o "General". */
    val alcance: String
        get() {
            val t = listOf(cadenas.joinToString(", "), marcas.joinToString(", "))
                .filter { it.isNotEmpty() }.joinToString(" · ")
            return t.ifEmpty { "General" }
        }

    companion object {
        /** `{ items: [...], pendientes: N }`; descarta lo que no traiga id y título. */
        fun leer(raiz: JsonElement): Respuesta {
            val o = raiz as? JsonObject
            val items = (o?.get("items") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::desdeJson) }
            val pendientes = (o?.get("pendientes") as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                ?: items.count { it.pendiente }
            return Respuesta(items, pendientes)
        }

        private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

        fun desdeJson(o: JsonObject): Novedad? {
            val id = texto(o["id"]) ?: return null
            val titulo = texto(o["titulo"]) ?: return null
            val adjuntos = (o["adjuntos"] as? JsonArray).orEmpty().mapNotNull { a ->
                val ao = a as? JsonObject ?: return@mapNotNull null
                val url = texto(ao["url"]) ?: return@mapNotNull null
                Adjunto(
                    key = texto(ao["key"]) ?: url,
                    nombre = texto(ao["nombre"]) ?: "Adjunto",
                    tipo = when (texto(ao["tipo"])) {
                        "imagen" -> Adjunto.Tipo.IMAGEN
                        "video" -> Adjunto.Tipo.VIDEO
                        "pdf" -> Adjunto.Tipo.PDF
                        else -> Adjunto.Tipo.OTRO
                    },
                    url = url,
                )
            }
            return Novedad(
                id = id,
                titulo = titulo,
                cuerpo = texto(o["cuerpo"]).orEmpty(),
                desde = fecha(o["desde"]),
                adjuntos = adjuntos,
                cadenas = lista(o["cadenas"]),
                marcas = lista(o["marcas"]),
                version = texto(o["version"])?.toDoubleOrNull()?.toInt() ?: 1,
                anterior = (o["anterior"] as? JsonPrimitive)?.content == "true",
                entendido = texto(o["entendidoAt"]) != null,
            )
        }

        private fun texto(v: JsonElement?): String? {
            val p = v as? JsonPrimitive ?: return null
            if (p is JsonNull) return null
            return p.content.takeIf { it.isNotEmpty() }
        }

        private fun lista(v: JsonElement?): List<String> =
            (v as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }

        private fun fecha(v: JsonElement?): Long? {
            val s = texto(v) ?: return null
            return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
                ?: runCatching { Instant.parse(s).toEpochMilli() }.getOrNull()
        }
    }

    data class Respuesta(val items: List<Novedad>, val pendientes: Int)
}

/** Texto completo para pegar en WhatsApp (título en negrita con `*`); al ser texto, se edita antes de enviar. */
fun textoCompartirNovedad(n: Novedad, fecha: String?): String {
    val sub = listOfNotNull(n.alcance, fecha).joinToString(" · ")
    val partes = mutableListOf("*${n.titulo}*", sub)
    if (n.cuerpo.isNotEmpty()) {
        partes.add("")
        partes.add(n.cuerpo)
    }
    return partes.joinToString("\n")
}
