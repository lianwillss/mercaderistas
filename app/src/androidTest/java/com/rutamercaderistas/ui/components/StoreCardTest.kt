package com.rutamercaderistas.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.rutamercaderistas.domain.model.ClienteInfo
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.ui.theme.MercaderistasTheme
import org.junit.Rule
import org.junit.Test

class StoreCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testLocal = LocalDelDia(
        codigo = "001",
        local = "Supermercado Central",
        direccion = "Av. Siempre Viva 123",
        comuna = "Santiago",
        region = "RM",
        cadena = "Jumbo",
        formato = "Supermercado",
        clientes = listOf(
            ClienteInfo(nombre = "Coca-Cola", esPrioritaria = true, frecuencia = 7),
            ClienteInfo(nombre = "Nestlé", esPrioritaria = false, frecuencia = 3),
        ),
    )

    @Test
    fun showsStoreName() {
        composeTestRule.setContent {
            MercaderistasTheme {
                StoreCard(
                    local = testLocal,
                    marcaResaltada = null,
                    onBrandClick = {},
                    onAddressClick = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Supermercado Central").assertIsDisplayed()
    }

    @Test
    fun showsBrandNames() {
        composeTestRule.setContent {
            MercaderistasTheme {
                StoreCard(
                    local = testLocal,
                    marcaResaltada = null,
                    onBrandClick = {},
                    onAddressClick = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Coca-Cola").assertDoesNotExist()

        composeTestRule.onNodeWithContentDescription("2 marcas", substring = true).performClick()

        composeTestRule.onNodeWithText("Coca-Cola").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nestlé").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("2 marcas", substring = true).performClick()

        composeTestRule.onNodeWithText("Coca-Cola").assertDoesNotExist()
    }

    @Test
    fun cardTapExpandsButAddressAndShareDoNot() {
        composeTestRule.setContent {
            MercaderistasTheme {
                StoreCard(
                    local = testLocal,
                    marcaResaltada = null,
                    onBrandClick = {},
                    onAddressClick = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Av. Siempre Viva 123", useUnmergedTree = true)
            .performTouchInput { click() }
        composeTestRule.onNodeWithText("Av. Siempre Viva 123", useUnmergedTree = true)
            .performTouchInput { longClick() }
        composeTestRule.onNodeWithText("Coca-Cola").assertDoesNotExist()

        composeTestRule.onNodeWithContentDescription("Compartir").performClick()
        composeTestRule.onNodeWithText("Coca-Cola").assertDoesNotExist()
    }

    @Test
    fun tappingStoreNameExpands() {
        composeTestRule.setContent {
            MercaderistasTheme {
                StoreCard(
                    local = testLocal,
                    marcaResaltada = null,
                    onBrandClick = {},
                    onAddressClick = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Supermercado Central").performTouchInput { click() }

        composeTestRule.onNodeWithText("Coca-Cola").assertIsDisplayed()
    }
}
