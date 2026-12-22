package com.rutamercaderistas.ui.screens

import com.rutamercaderistas.util.direccionParaMapas
import com.rutamercaderistas.util.comunaVisible
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import com.rutamercaderistas.ui.components.MatchedBrandLine
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.rutamercaderistas.BuildConfig
import com.rutamercaderistas.R
import com.rutamercaderistas.domain.model.LocalDelDia
import com.rutamercaderistas.ui.components.CodigoChip
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource
import com.rutamercaderistas.util.matchedBrands
import com.rutamercaderistas.domain.model.diasLabel
import com.rutamercaderistas.domain.model.diasVisita
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.rutamercaderistas.ui.theme.LocalAppDimens
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun LocaleDetailPane(
    local: LocalDelDia,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit = {},
    searchQuery: String = "",
    onBrandSearch: (String) -> Unit = {},
) {
    val dimens = LocalAppDimens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(dimens.spacingLg),
    ) {
        LocaleDetailContent(
            local = local,
            onAddressClick = onAddressClick,
            onCopyAddress = onCopyAddress,
            searchQuery = searchQuery,
            onBrandSearch = onBrandSearch,
        )
    }
}

/**
 * Detalle compartido por el panel de tablet y la hoja de teléfono. Muestra
 * **una sola** lista de marcas (las que coinciden con la búsqueda primero),
 * sin la sección "Clientes" aparte que repetía las mismas marcas.
 *
 * Sin `mergeDescendants`: la dirección y el botón de copiar deben seguir
 * siendo nodos propios de TalkBack.
 */
@Composable
private fun LocaleDetailContent(
    local: LocalDelDia,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit = {},
    searchQuery: String = "",
    onBrandSearch: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dimens = LocalAppDimens.current
    val context = LocalContext.current
    val detailPress = rememberPressInteractionSource()
    val matched = remember(local, searchQuery) {
        matchedBrands(local, searchQuery, limit = Int.MAX_VALUE)
    }
    val brands = remember(local, matched) {
        val rest = local.clientes.filter { cliente -> matched.none { it.nombre == cliente.nombre } }
        (matched + rest).distinctBy { it.nombre }
    }
    val dias = remember(local) { local.diasVisita() }
    val diasTexto = diasLabel(dias)
    val localTitle = local.local.ifBlank { stringResource(R.string.sin_numero) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimens.spacingMd),
    ) {
        Text(
            text = localTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        if (local.codigo.isNotBlank()) {
            CodigoChip(codigo = local.codigo)
        }
        if (dias.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = diasTexto,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (local.direccion.isNotBlank() || local.comuna.isNotBlank()) {
            val addressText = buildString {
                if (local.direccion.isNotBlank()) append(local.direccion)
                if (local.comunaVisible.isNotBlank()) {
                    if (isNotEmpty()) append(", ")
                    append(local.comunaVisible)
                }
            }
            val abrirMapsCd = stringResource(R.string.abrir_maps_cd, addressText)
            val copiarDireccionCd = stringResource(R.string.copiar_direccion_cd)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale(detailPress)
                    .combinedClickable(
                        interactionSource = detailPress,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClickLabel = abrirMapsCd,
                        onLongClickLabel = stringResource(R.string.compartir_copiar_direccion),
                        onLongClick = {
                            copyAddressToClipboard(context, local)
                            onCopyAddress()
                        },
                        onClick = { onAddressClick(local.direccionParaMapas) },
                    )
                    .semantics {
                        contentDescription = abrirMapsCd
                    }
                    .padding(vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = addressText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        copyAddressToClipboard(context, local)
                        onCopyAddress()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = copiarDireccionCd },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (brands.isNotEmpty()) {
            Text(
                text = stringResource(R.string.locale_marcas_count, brands.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            brands.forEachIndexed { index, cliente ->
                MatchedBrandLine(
                    cliente = cliente,
                    daysLabel = diasLabel(local.marcasDias[cliente.nombre].orEmpty()),
                    query = searchQuery,
                    onBrandSearch = onBrandSearch,
                    brandNumber = index + 1,
                )
            }
        }
    }
}

/** Detalle en teléfono: hoja inferior con scroll, mismo contenido que la tablet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocaleDetailSheet(
    local: LocalDelDia,
    searchQuery: String,
    onDismiss: () -> Unit,
    onAddressClick: (String) -> Unit,
    onCopyAddress: () -> Unit,
    onBrandSearch: (String) -> Unit,
) {
    val dimens = LocalAppDimens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.spacingLg)
                .padding(bottom = dimens.spacingXl),
        ) {
            LocaleDetailContent(
                local = local,
                onAddressClick = onAddressClick,
                onCopyAddress = onCopyAddress,
                searchQuery = searchQuery,
                onBrandSearch = onBrandSearch,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AllLocalesScreenPreview() {
    if (BuildConfig.DEBUG) {
        com.rutamercaderistas.ui.theme.MercaderistasTheme {
            AllLocalesScreen(
                locales = emptyList(),
                onClose = {},
                onAddressClick = {},
            )
        }
    }
}
