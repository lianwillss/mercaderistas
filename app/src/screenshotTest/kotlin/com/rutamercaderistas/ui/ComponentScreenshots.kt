package com.rutamercaderistas.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.rutamercaderistas.ui.components.DaySelectorPreview
import com.rutamercaderistas.ui.components.StatsCardsPreview
import com.rutamercaderistas.ui.components.StatsCardsPreviewNoPromos
import com.rutamercaderistas.ui.screens.stock.StockItemCardNegativoPreview
import com.rutamercaderistas.ui.screens.stock.StockItemCardPreview
import com.rutamercaderistas.ui.screens.stock.StockSearchBarPreview

/**
 * Capturas de referencia de componentes clave. Reutilizan los `@Preview` de
 * `main` (hechos `internal`), así cada preview nuevo se puede cubrir con una
 * línea. Regenerar con `:app:updateDebugScreenshotTest`; validar con
 * `:app:validateDebugScreenshotTest`.
 */

@PreviewTest
@Preview(showBackground = true)
@Composable
fun DaySelectorScreenshot() = DaySelectorPreview()

@PreviewTest
@Preview(showBackground = true)
@Composable
fun StatsCardsScreenshot() = StatsCardsPreview()

@PreviewTest
@Preview(showBackground = true)
@Composable
fun StatsCardsSinPromosScreenshot() = StatsCardsPreviewNoPromos()

@PreviewTest
@Preview(showBackground = true)
@Composable
fun StockSearchBarScreenshot() = StockSearchBarPreview()

@PreviewTest
@Preview(showBackground = true)
@Composable
fun StockItemCardScreenshot() = StockItemCardPreview()

@PreviewTest
@Preview(showBackground = true)
@Composable
fun StockItemCardNegativoScreenshot() = StockItemCardNegativoPreview()
