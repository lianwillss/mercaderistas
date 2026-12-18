package com.rutamercaderistas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.BuildConfig
import com.rutamercaderistas.R
import com.rutamercaderistas.domain.model.RouteBrand
import com.rutamercaderistas.pdf.ManualIndex
import com.rutamercaderistas.ui.components.GlobalSearchAction
import com.rutamercaderistas.ui.components.ScreenHeader
import com.rutamercaderistas.ui.theme.ComponentShapes
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.MercaderistasTheme
import com.rutamercaderistas.util.cleanBrand
import com.rutamercaderistas.util.fuzzyMatches

/** Una marca de la ruta junto a cuántas páginas tiene en el manual (null: sin ficha). */
private data class MarcaFila(val marca: RouteBrand, val paginas: Int?)

/**
 * Marcas de la ruta activa. Tocar una abre su ficha en el manual de marcas;
 * las que el manual no trae igual se pueden tocar (el aviso lo da el llamador).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarcasScreen(
    marcas: List<RouteBrand>,
    onBrandClick: (String) -> Unit,
    onClose: () -> Unit,
    onGlobalSearch: () -> Unit,
) {
    val dimens = LocalAppDimens.current
    val focusManager = LocalFocusManager.current
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())
    var query by rememberSaveable { mutableStateOf("") }

    val filas = remember(marcas) {
        marcas.map { MarcaFila(it, ManualIndex.paginas(it.nombre)?.count()) }
    }
    val visibles = remember(filas, query) {
        if (query.isBlank()) filas else filas.filter { fuzzyMatches(query, it.marca.nombre) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        ScreenHeader(
            onBack = onClose,
            title = stringResource(R.string.marcas_title),
            modifier = Modifier.background(MaterialTheme.colorScheme.surface),
            scrollBehavior = scrollBehavior,
            trailingContent = { GlobalSearchAction(onGlobalSearch) },
        )

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spacingXl)) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.marcas_buscar_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.buscar_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            focusManager.clearFocus()
                        }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.limpiar_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = ComponentShapes.textField,
                colors = TextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = pluralStringResource(R.plurals.marcas_count, visibles.size, visibles.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = dimens.spacingMd),
            )
        }

        if (visibles.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(dimens.spacingXl),
                contentAlignment = Alignment.TopCenter,
            ) {
                Text(
                    text = if (query.isBlank()) {
                        stringResource(R.string.marcas_vacio)
                    } else {
                        stringResource(R.string.sin_resultados_para, query)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = dimens.routeGridMinWidth),
                contentPadding = PaddingValues(
                    start = dimens.spacingXl,
                    end = dimens.spacingXl,
                    bottom = dimens.scrollBottomPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(dimens.spacingSm),
                verticalArrangement = Arrangement.spacedBy(dimens.spacingSm),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    items = visibles,
                    key = { it.marca.nombre.cleanBrand() },
                    contentType = { "marca" },
                ) { fila ->
                    MarcaRow(fila = fila, onClick = { onBrandClick(fila.marca.nombre) })
                }
            }
        }
    }
}

@Composable
private fun MarcaRow(fila: MarcaFila, onClick: () -> Unit) {
    val dimens = LocalAppDimens.current
    val marca = fila.marca
    val locales = pluralStringResource(R.plurals.brand_locales_count, marca.locales, marca.locales)
    val ficha = if (fila.paginas != null) {
        pluralStringResource(R.plurals.marcas_paginas_count, fila.paginas, fila.paginas)
    } else {
        stringResource(R.string.marcas_sin_ficha)
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dimens.touchMin)
                .padding(horizontal = dimens.spacingMd, vertical = dimens.spacingSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                tint = if (fila.paginas != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
                modifier = Modifier.size(dimens.iconMd),
            )
            Spacer(modifier = Modifier.width(dimens.spacingMd))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = marca.nombre,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (marca.esPrioritaria) {
                        Spacer(modifier = Modifier.width(dimens.spacingXs))
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.prioritaria_cd),
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(dimens.iconSm),
                        )
                    }
                }
                Text(
                    text = "$locales · $ficha",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(dimens.iconSm),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun MarcasScreenPreview() {
    if (BuildConfig.DEBUG) {
        MercaderistasTheme {
            MarcasScreen(
                marcas = listOf(
                    RouteBrand("CUK", esPrioritaria = true, locales = 7),
                    RouteBrand("OLIMPIA", esPrioritaria = true, locales = 3),
                    RouteBrand("Wild Lama", esPrioritaria = false, locales = 2),
                    RouteBrand("Kombuchacha", esPrioritaria = false, locales = 1),
                ),
                onBrandClick = {},
                onClose = {},
                onGlobalSearch = {},
            )
        }
    }
}
