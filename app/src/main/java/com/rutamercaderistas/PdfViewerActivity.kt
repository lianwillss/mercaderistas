package com.rutamercaderistas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.rutamercaderistas.pdf.ManualFile
import com.rutamercaderistas.ui.screens.PdfViewerScreen
import com.rutamercaderistas.ui.theme.MercaderistasTheme

/** Visor de la ficha de una marca en el manual de marcas (páginas 1-based en los extras). */
class PdfViewerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val brandName = intent.getStringExtra(EXTRA_BRAND)
        val pageStart = intent.getIntExtra(EXTRA_PAGE_START, 1) - 1
        val pageEnd = intent.getIntExtra(EXTRA_PAGE_END, pageStart + 1) - 1
        val context = applicationContext

        setContent {
            MercaderistasTheme {
                PdfViewerScreen(
                    pdfFile = ManualFile.file(context),
                    brandName = brandName,
                    pageStart = pageStart.coerceAtLeast(0),
                    pageEnd = pageEnd.coerceAtLeast(pageStart),
                    onClose = { finish() },
                    prepareFile = { ManualFile.ensure(ManualFile.file(context)) },
                )
            }
        }
    }

    companion object {
        const val EXTRA_BRAND = "brand_name"
        const val EXTRA_PAGE_START = "page_start"
        const val EXTRA_PAGE_END = "page_end"
    }
}
