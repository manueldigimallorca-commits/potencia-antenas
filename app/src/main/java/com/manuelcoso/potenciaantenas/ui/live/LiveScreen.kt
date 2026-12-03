package com.manuelcoso.potenciaantenas.ui.live

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.domain.SignalThresholds
import com.manuelcoso.potenciaantenas.service.TrackingService
import com.manuelcoso.potenciaantenas.ui.components.RsrpBadge
import com.manuelcoso.potenciaantenas.ui.components.StatCell
import com.manuelcoso.potenciaantenas.ui.components.formatDistance
import com.manuelcoso.potenciaantenas.ui.components.networkLabel
import com.manuelcoso.potenciaantenas.ui.components.qualityLabel
import com.manuelcoso.potenciaantenas.ui.map.MapPosition
import com.manuelcoso.potenciaantenas.ui.map.TelemetryMap
import com.manuelcoso.potenciaantenas.ui.theme.rsrpColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(viewModel: LiveViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var weakOnly by rememberSaveable { mutableStateOf(false) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var showPoints by rememberSaveable { mutableStateOf(false) }

    val mapPoints = remember(state.points) { downsample(state.points) }
    val sample = state.status.lastSample
    val livePosition = state.status.lastFix?.let {
        MapPosition(lat = it.lat, lon = it.lon, accuracyM = it.accuracyM)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(stringResource(R.string.live_title))
                    Text(
                        text = if (state.status.running) {
                            stringResource(R.string.live_running)
                        } else {
                            stringResource(R.string.live_stopped)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                if (state.status.simulation && state.status.running) {
                    Text(
                        text = stringResource(R.string.live_simulation_chip),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                }
            },
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            TelemetryMap(
                points = mapPoints,
                current = livePosition,
                follow = follow,
                weakOnly = weakOnly,
                showPoints = showPoints,
                onUserGesture = { follow = false },
                modifier = Modifier.fillMaxSize(),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoChip(state.status.operatorName ?: stringResource(R.string.common_unknown))
                InfoChip(networkLabel(sample?.networkType ?: "UNKNOWN"))
                sample?.band?.let { InfoChip(it) }
            }

            if (!follow) {
                SmallFloatingActionButton(
                    onClick = { follow = true },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = stringResource(R.string.live_center),
                    )
                }
            }

        }

        ControlPanel(
            state = state,
            weakOnly = weakOnly,
            onWeakOnlyChange = { weakOnly = it },
            showPoints = showPoints,
            onShowPointsChange = { showPoints = it },
            onStart = {
                runCatching { TrackingService.start(context) }
                    .onFailure {
                        Toast.makeText(context, R.string.live_start_error, Toast.LENGTH_LONG).show()
                    }
                follow = true
            },
            onStop = { runCatching { TrackingService.stop(context) } },
        )
    }
}

@Composable
private fun InfoChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(999.dp),
        shadowElevation = 1.dp,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun ControlPanel(
    state: LiveUiState,
    weakOnly: Boolean,
    onWeakOnlyChange: (Boolean) -> Unit,
    showPoints: Boolean,
    onShowPointsChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val status = state.status
    val sample = status.lastSample

    Surface(tonalElevation = 3.dp, shadowElevation = 8.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (status.running) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.live_rsrp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = sample?.rsrpDbm?.let { "$it dBm" }
                                ?: stringResource(R.string.live_no_radio),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (sample?.rsrpDbm != null) {
                                rsrpColor(sample.rsrpDbm)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    RsrpBadge(sample?.rsrpDbm)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatCell(
                        label = stringResource(R.string.live_rsrq),
                        value = sample?.rsrqDb?.let { "$it dB" } ?: "—",
                    )
                    StatCell(
                        label = stringResource(R.string.live_sinr),
                        value = (sample?.sinrDb ?: sample?.rssnrDb)?.let { "$it dB" } ?: "—",
                    )
                    StatCell(
                        label = stringResource(R.string.live_samples),
                        value = status.sampleCount.toString(),
                    )
                    StatCell(
                        label = stringResource(R.string.live_distance),
                        value = formatDistance(status.distanceMeters),
                    )
                }

                if (status.waitingForFix) {
                    Text(
                        text = stringResource(R.string.live_waiting_fix),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (sample?.rsrpDbm != null) {
                    Text(
                        text = qualityLabel(SignalThresholds.qualityOf(sample.rsrpDbm)),
                        style = MaterialTheme.typography.labelLarge,
                        color = rsrpColor(sample.rsrpDbm),
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.live_idle_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = weakOnly,
                    onClick = { onWeakOnlyChange(!weakOnly) },
                    label = { Text(stringResource(R.string.live_weak_only)) },
                )
                FilterChip(
                    selected = showPoints,
                    onClick = { onShowPointsChange(!showPoints) },
                    label = { Text(stringResource(R.string.live_points)) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(modifier = Modifier.weight(1f))
                if (status.running) {
                    Button(
                        onClick = onStop,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(stringResource(R.string.live_stop))
                    }
                } else {
                    Button(onClick = onStart) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.live_start))
                    }
                }
            }
        }
    }
}
