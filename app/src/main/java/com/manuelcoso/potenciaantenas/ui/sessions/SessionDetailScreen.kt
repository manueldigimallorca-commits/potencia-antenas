package com.manuelcoso.potenciaantenas.ui.sessions

import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.data.local.SampleEntity
import com.manuelcoso.potenciaantenas.data.local.SessionEntity
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import com.manuelcoso.potenciaantenas.domain.model.SignalQuality
import com.manuelcoso.potenciaantenas.export.ExportFormat
import com.manuelcoso.potenciaantenas.ui.LocalAppContainer
import com.manuelcoso.potenciaantenas.ui.components.ConfirmDialog
import com.manuelcoso.potenciaantenas.ui.components.RsrpBadge
import com.manuelcoso.potenciaantenas.ui.components.SectionCard
import com.manuelcoso.potenciaantenas.ui.components.StatCell
import com.manuelcoso.potenciaantenas.ui.components.formatDistance
import com.manuelcoso.potenciaantenas.ui.components.formatDuration
import com.manuelcoso.potenciaantenas.ui.components.networkLabel
import com.manuelcoso.potenciaantenas.ui.live.downsample
import com.manuelcoso.potenciaantenas.ui.map.TelemetryMap
import com.manuelcoso.potenciaantenas.ui.theme.qualityColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(
    viewModel: SessionDetailViewModel,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var menuOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val session = state.session
    val stats = state.stats
    val mapPoints = remember(state.samples) { downsample(state.samples, 3_000) }

    fun export(format: ExportFormat) {
        val currentSession = session ?: return
        scope.launch {
            busy = true
            try {
                val file = withContext(Dispatchers.IO) {
                    container.exportManager.export(currentSession.id, format)
                }
                shareFile(
                    context = context,
                    uri = container.exportManager.uriFor(file),
                    mimeType = format.mimeType,
                    subject = context.getString(R.string.export_subject, currentSession.name),
                )
            } catch (_: Exception) {
                Toast.makeText(context, R.string.export_error, Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                }
            },
            title = { Text(session?.name ?: stringResource(R.string.detail_title)) },
            actions = {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(20.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Box {
                    TextButton(onClick = { menuOpen = true }) {
                        Text(stringResource(R.string.detail_export))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_csv)) },
                            onClick = {
                                menuOpen = false
                                export(ExportFormat.CSV)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_geojson)) },
                            onClick = {
                                menuOpen = false
                                export(ExportFormat.GEOJSON)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_html)) },
                            onClick = {
                                menuOpen = false
                                export(ExportFormat.HTML)
                            },
                        )
                    }
                }
                IconButton(onClick = { confirmDelete = true }, enabled = session?.isOpen == false) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.sessions_delete),
                    )
                }
            },
        )

        if (state.loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (session == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.detail_no_samples))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SectionCard(title = stringResource(R.string.detail_map)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        ) {
                            TelemetryMap(
                                points = mapPoints,
                                current = null,
                                follow = false,
                                weakOnly = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Text(
                            text = stringResource(R.string.live_attribution),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }

                item {
                    SectionCard(title = stringResource(R.string.detail_summary)) {
                        Text(
                            text = "${formatDate(session.startedAt)} · ${session.operatorName ?: "—"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            StatCell(stringResource(R.string.detail_samples), session.sampleCount.toString())
                            StatCell(stringResource(R.string.detail_duration), formatDuration(session.durationMs))
                            StatCell(stringResource(R.string.detail_distance), formatDistance(session.distanceMeters))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            StatCell(
                                label = stringResource(R.string.detail_avg),
                                value = session.avgRsrp?.let { String.format(Locale.getDefault(), "%.0f dBm", it) } ?: "—",
                            )
                            StatCell(
                                label = stringResource(R.string.detail_min),
                                value = session.minRsrp?.let { "$it dBm" } ?: "—",
                            )
                            StatCell(
                                label = stringResource(R.string.detail_weak_pct),
                                value = String.format(Locale.getDefault(), "%.0f%%", session.weakPercent),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            StatCell(stringResource(R.string.detail_nr), session.nrSamples.toString())
                            StatCell(stringResource(R.string.detail_lte), session.lteSamples.toString())
                            StatCell(stringResource(R.string.detail_max), session.maxRsrp?.let { "$it dBm" } ?: "—")
                        }
                    }
                }

                if (stats != null) {
                    item {
                        SectionCard(title = stringResource(R.string.detail_distribution)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DistributionRow(
                                    label = stringResource(R.string.quality_excellent),
                                    count = stats.excellent,
                                    total = stats.qualityTotal,
                                    color = qualityColor(SignalQuality.EXCELLENT),
                                )
                                DistributionRow(
                                    label = stringResource(R.string.quality_good),
                                    count = stats.good,
                                    total = stats.qualityTotal,
                                    color = qualityColor(SignalQuality.GOOD),
                                )
                                DistributionRow(
                                    label = stringResource(R.string.quality_fair),
                                    count = stats.fair,
                                    total = stats.qualityTotal,
                                    color = qualityColor(SignalQuality.FAIR),
                                )
                                DistributionRow(
                                    label = stringResource(R.string.quality_critical),
                                    count = stats.critical,
                                    total = stats.qualityTotal,
                                    color = qualityColor(SignalQuality.CRITICAL),
                                )
                                DistributionRow(
                                    label = stringResource(R.string.quality_unknown),
                                    count = stats.unknown,
                                    total = stats.qualityTotal,
                                    color = qualityColor(SignalQuality.UNKNOWN),
                                )
                            }
                        }
                    }

                    item {
                        SectionCard(title = stringResource(R.string.detail_worst)) {
                            Text(
                                text = stringResource(R.string.detail_worst_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                stats.worst.take(20).forEach { sample ->
                                    WorstRow(sample)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.sessions_delete_title),
            text = stringResource(R.string.sessions_delete_body),
            confirmLabel = stringResource(R.string.sessions_delete),
            onConfirm = { viewModel.delete(onDeleted) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DistributionRow(label: String, count: Int, total: Int, color: Color) {
    val fraction = if (total == 0) 0f else count.toFloat() / total
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                text = "$count",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.width(48.dp),
                textAlign = TextAlign.End,
            )
            Text(
                text = String.format(Locale.getDefault(), "%.0f%%", fraction * 100),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(52.dp),
                textAlign = TextAlign.End,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(color),
            )
        }
    }
}

@Composable
private fun WorstRow(sample: SampleEntity) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = formatTime(sample.timestampMs),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        RsrpBadge(sample.rsrpDbm)
        Text(
            text = sample.band ?: "—",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = networkLabel(sample.networkType),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun shareFile(context: Context, uri: Uri, mimeType: String, subject: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        clipData = ClipData.newUri(context.contentResolver, "sesion", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_title)))
}

private fun formatDate(epochMs: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))

private fun formatTime(epochMs: Long): String =
    DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))
