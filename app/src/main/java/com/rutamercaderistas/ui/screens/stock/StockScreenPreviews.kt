package com.rutamercaderistas.ui.screens.stock

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.rutamercaderistas.data.stock.StockItem
import com.rutamercaderistas.ui.theme.MercaderistasTheme

@Preview(showBackground = true)
@Composable
internal fun StockSearchBarPreview() {
    MercaderistasTheme {
        StockSearchBar(value = "Aceite", onValueChange = {}, onScan = {})
    }
}

@Preview(showBackground = true)
@Composable
internal fun StockItemCardPreview() {
    MercaderistasTheme {
        StockItemCard(
            item = StockItem(
                storeCode = "AL3083",
                storeName = "JUMBO NUNOA",
                brand = "CASO Y CIA",
                product = "N\u00e9ctar Jumex 335 cc Durazno",
                sku = "192829",
                stockUnits = 94.0,
                transitUnits = 0.0,
                snapshotDate = "2026-11-12",
                quiebre = false,
            ),
            mostrarLocal = false,
            mostrarSinOsa = false,
            fraccion = 0.6f,
        )
    }
}

@Preview(showBackground = true)
@Composable
internal fun StockItemCardNegativoPreview() {
    MercaderistasTheme {
        StockItemCard(
            item = StockItem(
                storeCode = "HI45",
                storeName = "LIDER MAIPU",
                brand = "SUK",
                product = "Falafel",
                sku = "555001",
                stockUnits = -2.0,
                transitUnits = 4.0,
                snapshotDate = "2026-11-12",
                quiebre = false,
            ),
            mostrarLocal = true,
            mostrarSinOsa = true,
            fraccion = 0f,
        )
    }
}
