package com.rutamercaderistas.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.rutamercaderistas.R
import com.rutamercaderistas.data.local.EanProductEntity
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.IosModal
import com.rutamercaderistas.ui.components.rememberBarcodeScannerLauncher
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.ui.theme.pressScale
import com.rutamercaderistas.ui.theme.rememberPressInteractionSource
import com.rutamercaderistas.viewmodel.EanSearchUiState
import com.rutamercaderistas.viewmodel.EanSearchViewModel

@Composable
fun EanSearchScreen(
    viewModel: EanSearchViewModel = hiltViewModel(),
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val catalogMeta by viewModel.catalogMeta.collectAsStateWithLifecycle()
    val catalogBrands by viewModel.catalogBrands.collectAsStateWithLifecycle()
    val dimens = LocalAppDimens.current
    val context = LocalContext.current

    var zoomProduct by remember { mutableStateOf<EanProductEntity?>(null) }
    var showFlejes by remember { mutableStateOf(false) }
    var showAyudaEan by remember { mutableStateOf(false) }

    val launchScanner = rememberBarcodeScannerLauncher { viewModel.onBarcodeScanned(it) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                MaterialTheme.colorScheme.background.let { c ->
                    Color(c.red * 0.85f, c.green * 0.85f, c.blue * 0.85f, c.alpha)
                },
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.spacingMd, vertical = dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.volver_cd),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.width(dimens.spacingSm))
                Text(
                    text = stringResource(R.string.ean_search_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                val ayudaEanCd = stringResource(R.string.ayuda_inline_cd)
                val pressEan = rememberPressInteractionSource()
                Box(
                    modifier = Modifier
                        .size(dimens.touchMin)
                        .pressScale(pressEan)
                        .clickable(
                            interactionSource = pressEan,
                            indication = LocalIndication.current,
                            onClick = { showAyudaEan = true },
                            role = Role.Button,
                        )
                        .semantics { contentDescription = ayudaEanCd },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "(i)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            when (val state = uiState) {
                is EanSearchUiState.Loading -> EanLoadingContent(state.progress)
                is EanSearchUiState.Error -> EanErrorContent(state.message, viewModel::retryLoad)
                is EanSearchUiState.Ready -> EanSearchContent(
                    state = state,
                    viewModel = viewModel,
                    catalogMeta = catalogMeta,
                    catalogBrands = catalogBrands,
                    onScan = launchScanner,
                    onShowFlejes = { showFlejes = true },
                    onBarcodeClick = { zoomProduct = it },
                )
            }
        }
    }

    zoomProduct?.let { product ->
        EanBarcodeZoom(
            product = product,
            onDismiss = { zoomProduct = null },
        )
    }

    if (showFlejes) {
        EanFlejesDialog(onDismiss = { showFlejes = false })
    }

    if (showAyudaEan) {
        IosModal(
            visible = true,
            onDismiss = { showAyudaEan = false },
            title = stringResource(R.string.ayuda_inline_titulo),
            dismissText = stringResource(R.string.ayuda_entendido),
        ) {
            Text(
                text = stringResource(R.string.ayuda_ean),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun EanLoadingContent(progress: String) {
    val dimens = LocalAppDimens.current
    val loadingCd = stringResource(R.string.ean_loading_cd)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(dimens.spacingXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(48.dp),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(dimens.spacingMd))
        Text(
            text = progress,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics {
                contentDescription = loadingCd
                liveRegion = LiveRegionMode.Polite
            },
        )
    }
}

@Composable
private fun EanErrorContent(message: String, onRetry: () -> Unit) {
    val dimens = LocalAppDimens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(dimens.spacingXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(dimens.spacingMd))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = dimens.spacingLg),
        )
        Spacer(modifier = Modifier.height(dimens.spacingLg))
        AppButton(
            text = stringResource(R.string.reintentar_carga),
            onClick = onRetry,
        )
    }
}
