package com.manuelcoso.potenciaantenas.ui.live

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.service.TrackingController
import com.manuelcoso.potenciaantenas.service.TrackingService
import com.manuelcoso.potenciaantenas.service.TrackingStatus
import com.manuelcoso.potenciaantenas.ui.components.RouteFilters
import com.manuelcoso.potenciaantenas.ui.components.SignalReadout
import com.manuelcoso.potenciaantenas.ui.components.StatCell
import com.manuelcoso.potenciaantenas.ui.components.formatDistance
import com.manuelcoso.potenciaantenas.ui.components.networkLabel
import com.manuelcoso.potenciaantenas.ui.map.MapPosition
import com.manuelcoso.potenciaantenas.ui.map.TelemetryMap
import com.manuelcoso.potenciaantenas.ui.theme.PotenciaAntenasTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(viewModel: LiveViewModel, onMeasure: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var weakOnly by rememberSaveable { mutableStateOf(false) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var showPoints by rememberSaveable { mutableStateOf(false) }

    val status = state.status
    val mapPoints = remember(state.points) { downsample(state.points) }
    val error = status.errorMessage
    LaunchedEffect(error) {
        if (error != null) {
            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
            TrackingController.dismissError(error)
        }
    }
    val livePosition = status.lastFix?.let { MapPosition(it.lat, it.lon, it.accuracyM) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelHeight = maxHeight * 0.62f
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.live_title))
                        Text(
                            text = stringResource(
                                when {
                                    status.saving -> R.string.live_saving
                                    status.starting -> R.string.live_starting
                                    status.running -> R.string.live_running
                                    else -> R.string.live_idle
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (status.running) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (status.simulation && status.running) {
                        Text(
                            stringResource(R.string.session_simulated),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    }
                },
            )

            Box(Modifier.weight(1f).fillMaxWidth()) {
                TelemetryMap(
                    points = mapPoints,
                    routeSamples = state.points,
                    current = livePosition,
                    follow = follow,
                    weakOnly = weakOnly,
                    showPoints = showPoints,
                    onUserGesture = { follow = false },
                    modifier = Modifier.fillMaxSize(),
                )
                if (mapPoints.isNotEmpty()) {
                    RouteFilters(
                        weakOnly = weakOnly,
                        showPoints = showPoints,
                        onWeakOnlyChange = { weakOnly = it },
                        onShowPointsChange = { showPoints = it },
                        modifier = Modifier.align(Alignment.BottomStart)
                            .padding(start = 12.dp, end = 82.dp, bottom = 54.dp),
                    )
                }
                if (!follow && livePosition != null) {
                    SmallFloatingActionButton(
                        onClick = { follow = true },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 58.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = stringResource(R.string.live_center))
                    }
                }
            }

            LiveControls(
                status = status,
                modifier = Modifier.heightIn(max = panelHeight),
                onMeasure = onMeasure,
                onStart = {
                    runCatching { TrackingService.start(context) }.onFailure {
                        Toast.makeText(context, R.string.live_start_error, Toast.LENGTH_LONG).show()
                    }
                    follow = true
                },
                onStop = { runCatching { TrackingService.stop(context) } },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveControls(
    status: TrackingStatus,
    onMeasure: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sample = status.lastSample
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (status.running) {
                val network = sample?.let { networkLabel(it.networkType) }
                val radio = listOfNotNull(status.operatorName, network, sample?.band).joinToString(" · ")
                Text(
                    text = radio.ifEmpty {
                        stringResource(if (status.waitingForFix) R.string.live_searching_gps else R.string.live_no_radio)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                SignalReadout(sample?.rsrpDbm)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val rsrq = sample?.rsrqDb
                    val sinr = sample?.sinrDb ?: sample?.rssnrDb
                    StatCell(stringResource(R.string.live_rsrq), if (rsrq == null) "—" else stringResource(R.string.metric_db, rsrq))
                    StatCell(stringResource(R.string.live_sinr), if (sinr == null) "—" else stringResource(R.string.metric_db, sinr))
                    StatCell(stringResource(R.string.live_samples), status.sampleCount.toString())
                    StatCell(stringResource(R.string.live_distance), formatDistance(status.distanceMeters))
                }
                Button(
                    onClick = onStop,
                    enabled = !status.saving,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(if (status.saving) R.string.live_saving else R.string.live_stop))
                }
            } else {
                val enabled = !status.starting && !status.saving
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onStart,
                        enabled = enabled,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.live_record_route))
                    }
                    OutlinedButton(
                        onClick = onMeasure,
                        enabled = enabled,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.measure_title))
                    }
                }
            }
        }
    }
}

@Preview(name = "Inicio · acciones", showBackground = true, widthDp = 360)
@Preview(name = "Inicio · letra grande", showBackground = true, widthDp = 320, fontScale = 1.6f)
@Composable
private fun IdleControlsPreview() {
    PotenciaAntenasTheme {
        LiveControls(TrackingStatus(), onMeasure = {}, onStart = {}, onStop = {})
    }
}
