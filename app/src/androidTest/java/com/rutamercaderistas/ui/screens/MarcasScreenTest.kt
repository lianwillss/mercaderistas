package com.rutamercaderistas.ui.screens

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.rutamercaderistas.R
import com.rutamercaderistas.domain.model.RouteBrand
import com.rutamercaderistas.ui.theme.MercaderistasTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MarcasScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val marcas = listOf(
        RouteBrand("CUK", esPrioritaria = true, locales = 7),
        RouteBrand("Wild Lama", esPrioritaria = false, locales = 2),
        RouteBrand("Kombuchacha", esPrioritaria = false, locales = 1),
    )

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun show(onBrandClick: (String) -> Unit = {}, brands: List<RouteBrand> = marcas) {
        composeTestRule.setContent {
            MercaderistasTheme {
                MarcasScreen(marcas = brands, onBrandClick = onBrandClick, onClose = {}, onGlobalSearch = {})
            }
        }
    }

    @Test
    fun listsTheBrandsOfTheRouteWithTheirManualPages() {
        show()
        composeTestRule.onNodeWithText("CUK").assertIsDisplayed()
        composeTestRule.onNodeWithText("Wild Lama").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "${context().resources.getQuantityString(R.plurals.brand_locales_count, 7, 7)} · " +
                context().resources.getQuantityString(R.plurals.marcas_paginas_count, 5, 5),
        ).assertIsDisplayed()
    }

    @Test
    fun brandsWithoutManualPageSayTheyHaveNone() {
        show()
        composeTestRule.onNodeWithText(
            "${context().resources.getQuantityString(R.plurals.brand_locales_count, 1, 1)} · " +
                context().getString(R.string.marcas_sin_ficha),
        ).assertIsDisplayed()
    }

    @Test
    fun tappingABrandReportsItsName() {
        var clicked: String? = null
        show(onBrandClick = { clicked = it })
        composeTestRule.onNodeWithText("Wild Lama").performClick()
        assertEquals("Wild Lama", clicked)
    }

    @Test
    fun searchFiltersTheList() {
        show()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("wild")
        composeTestRule.onNodeWithText("Wild Lama").assertIsDisplayed()
        composeTestRule.onNodeWithText("CUK").assertDoesNotExist()
    }

    @Test
    fun emptyRouteShowsTheHint() {
        show(brands = emptyList())
        composeTestRule.onNodeWithText(context().getString(R.string.marcas_vacio)).assertIsDisplayed()
    }
}
