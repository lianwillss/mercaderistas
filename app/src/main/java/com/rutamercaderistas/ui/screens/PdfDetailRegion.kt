package com.rutamercaderistas.ui.screens

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Margen extra (fracción de la caja) alrededor de lo visible: un arrastre corto no destapa lo borroso.
private const val DETAIL_MARGIN = 0.25f
private const val MAX_DETAIL_SIDE_PX = 4096
private const val MAX_DETAIL_PIXELS = 10_000_000L

/**
 * Zona de la página que se vuelve a renderizar a resolución de pantalla cuando el zoom
 * supera la del bitmap base: el rectángulo ([x], [y], [width] x [height]) px de la página
 * completa dibujada a [pageWidthPx] de ancho.
 */
internal data class DetailRegion(
    val pageWidthPx: Int,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    /** Si esta zona ya incluye a [other] a la misma escala (no hace falta renderizar de nuevo). */
    fun covers(other: DetailRegion): Boolean =
        pageWidthPx == other.pageWidthPx &&
            x <= other.x && y <= other.y &&
            x + width >= other.x + other.width && y + height >= other.y + other.height
}

/**
 * Qué renderizar para que lo visible se vea nítido, con la página ajustada a una caja de
 * [boxWidth] x [boxHeight] px, ampliada [scale] veces y desplazada ([offsetX], [offsetY])
 * desde el centro. Devuelve null si el bitmap base ([baseWidthPx] de ancho) ya alcanza o si
 * la zona no cabe en los límites de textura.
 */
internal fun detailRegion(
    boxWidth: Int,
    boxHeight: Int,
    aspectRatio: Float,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    baseWidthPx: Int,
    margin: Float = DETAIL_MARGIN,
): DetailRegion? {
    if (boxWidth <= 0 || boxHeight <= 0 || aspectRatio <= 0f) return null
    if (!scale.isFinite() || !offsetX.isFinite() || !offsetY.isFinite()) return null
    val fitWidth = min(boxWidth.toFloat(), boxHeight * aspectRatio)
    val pageWidth = (fitWidth * scale).roundToInt()
    if (pageWidth <= baseWidthPx) return null
    val pageHeight = (pageWidth / aspectRatio).roundToInt()
    // Esquina superior izquierda de lo visible, en píxeles de la página ya ampliada.
    val viewLeft = (pageWidth - boxWidth) / 2f - offsetX
    val viewTop = (pageHeight - boxHeight) / 2f - offsetY
    for (m in if (margin > 0f) floatArrayOf(margin, 0f) else floatArrayOf(0f)) {
        val x0 = floor(max(0f, viewLeft - boxWidth * m)).toInt()
        val y0 = floor(max(0f, viewTop - boxHeight * m)).toInt()
        val x1 = ceil(min(pageWidth.toFloat(), viewLeft + boxWidth * (1f + m))).toInt()
        val y1 = ceil(min(pageHeight.toFloat(), viewTop + boxHeight * (1f + m))).toInt()
        val width = x1 - x0
        val height = y1 - y0
        if (width <= 0 || height <= 0) return null
        if (width <= MAX_DETAIL_SIDE_PX && height <= MAX_DETAIL_SIDE_PX &&
            width.toLong() * height <= MAX_DETAIL_PIXELS
        ) {
            return DetailRegion(pageWidth, x0, y0, width, height)
        }
    }
    return null
}
