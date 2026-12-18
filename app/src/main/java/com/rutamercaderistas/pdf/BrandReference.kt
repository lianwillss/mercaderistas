package com.rutamercaderistas.pdf

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.rutamercaderistas.PdfViewerActivity
import timber.log.Timber
import javax.inject.Inject

/**
 * Frontera Android del manual de marcas: abre el visor en la ficha de una
 * marca. Qué páginas le tocan lo decide [ManualIndex].
 */
class BrandReference @Inject constructor() {

    /**
     * Abre el visor en la ficha de [brandName]. Devuelve false, sin abrir
     * nada, si el manual no trae esa marca: el llamador avisa al usuario.
     */
    fun openPdfForBrand(context: Context, brandName: String): Boolean {
        val pages = ManualIndex.paginas(brandName) ?: return false
        val intent = Intent(context, PdfViewerActivity::class.java).apply {
            putExtra(PdfViewerActivity.EXTRA_BRAND, brandName)
            putExtra(PdfViewerActivity.EXTRA_PAGE_START, pages.first)
            putExtra(PdfViewerActivity.EXTRA_PAGE_END, pages.last)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Timber.e(e, "Error abriendo el manual de marcas")
            false
        }
    }
}
