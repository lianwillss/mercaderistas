package com.rutamercaderistas.ui.screens

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.rutamercaderistas.R
import com.rutamercaderistas.ui.theme.MercaderistasTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File

class PdfViewerScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val created = mutableListOf<File>()

    @After
    fun tearDown() {
        created.forEach { it.delete() }
    }

    @Test
    fun showsError_whenPdfFileIsNull() {
        composeTestRule.setContent {
            PdfViewerScreen(
                pdfFile = null,
                brandName = null,
                pageStart = 0,
                pageEnd = 0,
                onClose = {},
            )
        }
        composeTestRule.onNodeWithText(
            appString(R.string.pdf_no_disponible)
        ).assertIsDisplayed()
    }

    @Test
    fun showsError_whenPdfFileDoesNotExist() {
        composeTestRule.setContent {
            PdfViewerScreen(
                pdfFile = File("/no/exist/file.pdf"),
                brandName = null,
                pageStart = 0,
                pageEnd = 0,
                onClose = {},
            )
        }
        composeTestRule.onNodeWithText(
            appString(R.string.pdf_archivo_no_encontrado)
        ).assertIsDisplayed()
    }

    @Test
    fun showsBrandName_whenProvided() {
        composeTestRule.setContent {
            PdfViewerScreen(
                pdfFile = null,
                brandName = "Marca Test",
                pageStart = 0,
                pageEnd = 0,
                onClose = {},
            )
        }
        composeTestRule.onNodeWithText("Marca Test").assertIsDisplayed()
    }

    @Test
    fun preparesTheFile_whenItDoesNotExistYet() {
        val target = File(context().cacheDir, "preparado_${System.nanoTime()}.pdf").also { created += it }
        composeTestRule.setContent {
            MercaderistasTheme {
                PdfViewerScreen(
                    pdfFile = target,
                    brandName = "CUK",
                    pageStart = 0,
                    pageEnd = 0,
                    onClose = {},
                    prepareFile = { buildPdf(1).copyTo(target, overwrite = true) },
                )
            }
        }
        composeTestRule.waitUntilExists { composeTestRule.onNodeWithContentDescription(appString(R.string.pdf_pagina_cd, 1)) }
        composeTestRule.onNodeWithContentDescription(appString(R.string.pdf_pagina_cd, 1)).assertIsDisplayed()
    }

    @Test
    fun swipingMovesBetweenThePagesOfTheBrand() {
        val pdf = buildPdf(pages = 5)
        composeTestRule.setContent {
            MercaderistasTheme {
                // Ficha de las páginas 2 a 4 del documento (índices 1..3).
                PdfViewerScreen(pdfFile = pdf, brandName = "CUK", pageStart = 1, pageEnd = 3, onClose = {})
            }
        }
        composeTestRule.waitUntilExists { composeTestRule.onNodeWithText(appString(R.string.pdf_pagina_formato, 1, 3)) }
        composeTestRule.onNodeWithContentDescription(appString(R.string.pdf_pagina_cd, 2)).assertIsDisplayed()

        composeTestRule.onRoot().performTouchInput { swipeLeft() }

        composeTestRule.waitUntilExists { composeTestRule.onNodeWithText(appString(R.string.pdf_pagina_formato, 2, 3)) }
        composeTestRule.onNodeWithContentDescription(appString(R.string.pdf_pagina_cd, 3)).assertIsDisplayed()
    }

    @Test
    fun gridJumpsToTheChosenPageOfTheDocument() {
        val pdf = buildPdf(pages = 6)
        composeTestRule.setContent {
            MercaderistasTheme {
                // Páginas 3 a 5 del documento: elegir la 5 debe dejar el visor en la 3.ª de 3.
                PdfViewerScreen(pdfFile = pdf, brandName = "CUK", pageStart = 2, pageEnd = 4, onClose = {})
            }
        }
        composeTestRule.waitUntilExists { composeTestRule.onNodeWithText(appString(R.string.pdf_pagina_formato, 1, 3)) }
        composeTestRule.onNodeWithContentDescription(appString(R.string.pdf_vista_cuadricula_cd)).performClick()
        composeTestRule.onNodeWithTag("pdf_miniatura_5").performClick()

        composeTestRule.waitUntilExists { composeTestRule.onNodeWithText(appString(R.string.pdf_pagina_formato, 3, 3)) }
        composeTestRule.onNodeWithContentDescription(appString(R.string.pdf_pagina_cd, 5)).assertIsDisplayed()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun appString(resId: Int, vararg args: Any): String = context().getString(resId, *args)

    /** PDF de [pages] hojas 960×540, como las del manual de marcas. */
    private fun buildPdf(pages: Int): File {
        val file = File(context().cacheDir, "visor_${System.nanoTime()}.pdf").also { created += it }
        val doc = PdfDocument()
        val paint = Paint().apply { textSize = 64f }
        repeat(pages) { index ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(960, 540, index + 1).create())
            page.canvas.drawText("Hoja ${index + 1}", 80f, 200f, paint)
            doc.finishPage(page)
        }
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }
}

/** Espera a que el nodo exista: el visor abre el PDF y renderiza en IO, fuera del reloj de Compose. */
private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.waitUntilExists(
    node: () -> androidx.compose.ui.test.SemanticsNodeInteraction,
) {
    waitUntil(timeoutMillis = 10_000) { runCatching { node().assertExists() }.isSuccess }
}
