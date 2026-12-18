package com.rutamercaderistas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rutamercaderistas.R
import com.rutamercaderistas.ui.components.AppButton
import com.rutamercaderistas.ui.components.AppButtonVariant
import com.rutamercaderistas.ui.components.IosModal
import com.rutamercaderistas.ui.components.InfoTooltip
import com.rutamercaderistas.ui.theme.LocalAppDimens
import com.rutamercaderistas.viewmodel.PlanillaChanges

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SyncErrorBanner(message: String, onRetry: () -> Unit) {
    val dimens = LocalAppDimens.current
    val cd = stringResource(R.string.sync_error_banner_cd)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.spacingLg, vertical = dimens.spacingXs)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.errorContainer)
            // Error de sync: interrumpe para que no pase inadvertido.
            .semantics {
                contentDescription = "$cd: $message"
                liveRegion = LiveRegionMode.Assertive
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        AppButton(
            text = stringResource(R.string.reintentar),
            onClick = onRetry,
            variant = AppButtonVariant.Text,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
internal fun SyncChangesBanner(changes: PlanillaChanges, onDismiss: () -> Unit) {
    val dimens = LocalAppDimens.current
    var showDetail by remember { mutableStateOf(false) }
    val cd = stringResource(R.string.sync_cambios_cd)
    val summary = buildList {
        if (changes.added.isNotEmpty()) add(stringResource(R.string.sync_cambios_agregados, changes.added.size))
        if (changes.removed.isNotEmpty()) add(stringResource(R.string.sync_cambios_eliminados, changes.removed.size))
        if (changes.moved.isNotEmpty()) add(stringResource(R.string.sync_cambios_movidos, changes.moved.size))
        if (changes.changedAddress.isNotEmpty()) {
            add(stringResource(R.string.sync_cambios_direcciones, changes.changedAddress.size))
        }
        if (changes.changedBrands.isNotEmpty()) {
            add(stringResource(R.string.sync_cambios_marcas, changes.changedBrands.size))
        }
    }.joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.spacingLg, vertical = dimens.spacingXs)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics { contentDescription = "$cd: $summary" }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.SwapHoriz,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sync_cambios_titulo),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                InfoTooltip(
                    helper = {
                        Text(
                            text = stringResource(R.string.ayuda_planilla),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AppButton(
            text = stringResource(R.string.ver_detalle),
            onClick = { showDetail = true },
            variant = AppButtonVariant.Text,
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cerrar),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (showDetail) {
        IosModal(
            visible = true,
            onDismiss = { showDetail = false },
            title = stringResource(R.string.sync_cambios_titulo),
            subtitle = summary.ifBlank { null },
        ) {
            androidx.compose.foundation.lazy.LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
            ) {
                if (changes.affectsToday.isNotEmpty()) {
                    item {
                        ChangesSection(
                            title = stringResource(R.string.sync_sec_hoy),
                            lines = changes.affectsToday,
                            highlight = true,
                        )
                    }
                }
                if (changes.added.isNotEmpty()) {
                    item {
                        ChangesSection(
                            title = stringResource(R.string.sync_sec_agregados),
                            lines = changes.added.sorted(),
                        )
                    }
                }
                if (changes.removed.isNotEmpty()) {
                    item {
                        ChangesSection(
                            title = stringResource(R.string.sync_sec_quitados),
                            lines = changes.removed.sorted(),
                        )
                    }
                }
                if (changes.moved.isNotEmpty()) {
                    item {
                        ChangesSection(
                            title = stringResource(R.string.sync_sec_movidos),
                            lines = changes.moved.map { m ->
                                buildString {
                                    append(m.local)
                                    append(": ")
                                    append(if (m.fromDays.isNotBlank()) m.fromDays else "—")
                                    append(" → ")
                                    append(if (m.toDays.isNotBlank()) m.toDays else "—")
                                    if (m.fromRoute.isNotBlank() || m.toRoute.isNotBlank()) {
                                        append(" (")
                                        append(stringResource(R.string.sync_movido_ruta, m.fromRoute.ifBlank { "—" }, m.toRoute.ifBlank { "—" }))
                                        append(")")
                                    }
                                }
                            },
                        )
                    }
                }
                if (changes.changedAddress.isNotEmpty()) {
                    item {
                        ChangesSection(
                            title = stringResource(R.string.sync_sec_direcciones),
                            lines = changes.changedAddress.map { "${it.local}: ${it.oldAddress} → ${it.newAddress}" },
                        )
                    }
                }
                if (changes.changedBrands.isNotEmpty()) {
                    item {
                        ChangesSection(
                            title = stringResource(R.string.sync_sec_marcas),
                            lines = changes.changedBrands.map { b ->
                                buildString {
                                    append(b.local)
                                    if (b.added.isNotEmpty()) append(" (+${b.added.joinToString(", ")})")
                                    if (b.removed.isNotEmpty()) append(" (−${b.removed.joinToString(", ")})")
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangesSection(
    title: String,
    lines: List<String>,
    highlight: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (highlight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        lines.forEach { line ->
            Text(
                text = "• $line",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
