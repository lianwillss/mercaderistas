package com.rutamercaderistas.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.rutamercaderistas.domain.model.ClienteInfo
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.domain.model.RouteBrand
import com.rutamercaderistas.ui.screens.AllLocalesScreen
import com.rutamercaderistas.ui.screens.ManualScreen
import com.rutamercaderistas.ui.screens.MarcasScreen
import com.rutamercaderistas.ui.theme.MercaderistasTheme

@Preview(name = "Phone", device = Devices.PHONE, showBackground = true)
@Preview(name = "Foldable", device = Devices.FOLDABLE, showBackground = true)
@Preview(name = "Tablet", device = Devices.TABLET, showBackground = true)
@Preview(name = "Desktop", device = Devices.DESKTOP, showBackground = true)
annotation class FormFactorPreviews

private val sampleMarcas = listOf(
    RouteBrand("CUK", esPrioritaria = true, locales = 7),
    RouteBrand("OLIMPIA", esPrioritaria = true, locales = 3),
    RouteBrand("Wild Lama", esPrioritaria = false, locales = 2),
)

private val sampleLocales = listOf(
    LocalDelDia(
        codigo = "123",
        local = "Local A",
        direccion = "Av. Siempre Viva 123",
        clientes = listOf(ClienteInfo("CUK", true, 7)),
    ),
    LocalDelDia(
        codigo = "124",
        local = "Local B",
        direccion = "Calle Falsa 456",
        clientes = listOf(ClienteInfo("OLIMPIA", false, 3)),
    ),
)

@FormFactorPreviews
@Composable
fun ManualScreenPreview() {
    MercaderistasTheme {
        ManualScreen(onClose = {})
    }
}

@FormFactorPreviews
@Composable
fun MarcasScreenFormFactorPreview() {
    MercaderistasTheme {
        MarcasScreen(
            marcas = sampleMarcas,
            onBrandClick = {},
            onClose = {},
            onGlobalSearch = {},
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@FormFactorPreviews
@Composable
fun AllLocalesScreenPreview() {
    MercaderistasTheme {
        AllLocalesScreen(
            locales = sampleLocales,
            onClose = {},
            onAddressClick = {},
        )
    }
}
