package com.manuelcoso.potenciaantenas.ui.measure

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.domain.SignalTestSource
import com.manuelcoso.potenciaantenas.domain.SignalTestSummary
import com.manuelcoso.potenciaantenas.domain.SignalTestWindow
import com.manuelcoso.potenciaantenas.domain.model.CellSnapshot
import com.manuelcoso.potenciaantenas.domain.model.NetworkType
import com.manuelcoso.potenciaantenas.domain.model.SimInfo
import com.manuelcoso.potenciaantenas.telephony.SelectedCell
import com.manuelcoso.potenciaantenas.ui.components.SectionCard
import com.manuelcoso.potenciaantenas.ui.components.SignalReadout
import com.manuelcoso.potenciaantenas.ui.components.StatCell
import com.manuelcoso.potenciaantenas.ui.components.networkLabel
import com.manuelcoso.potenciaantenas.ui.theme.PotenciaAntenasTheme
import java.text.NumberFormat

@Composable
fun SignalMeasureScreen(viewModel: SignalMeasureViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.resume()
        onPauseOrDispose { viewModel.pause() }
    }
    val view = LocalView.current
    val testing = state.secondsLeft != null
    DisposableEffect(view, testing) {
        val wasKeepingScreenOn = view.keepScreenOn
        if (testing) view.keepScreenOn = true
        onDispose { if (testing) view.keepScreenOn = wasKeepingScreenOn }
    }

    val context = LocalContext.current
    val title = stringResource(R.string.measure_share_title)
    val shareText = state.results.orEmpty().map { result ->
        stringResource(
            R.string.measure_share_line,
            sourceLabel(result.source),
            medianLabel(result.medianDbm),
            stringResource(R.string.metric_dbm, result.weakestDbm),
            result.count,
        )
    }.joinToString("\n\n", prefix = title + "\n\n")

    MeasureContent(
        state = state,
        onBack = onBack,
        onStart = viewModel::startTest,
        onCancel = viewModel::cancelTest,
        onShare = {
            runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(intent, title))
            }.onFailure {
                Toast.makeText(context, R.string.measure_share_error, Toast.LENGTH_SHORT).show()
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MeasureContent(
    state: SignalMeasureState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onShare: () -> Unit,
) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopAppBar(
            title = { Text(stringResource(R.string.measure_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
                }
            },
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (state.blockedByRecording) R.string.measure_blocked else R.string.measure_no_route),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SectionCard {
                val reading = state.reading
                val cell = reading?.cell
                reading?.let {
                    Text(
                        sourceLabel(SignalTestSource(it.sim, it.networkType)),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                SignalReadout(cell?.rsrpDbm, Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    StatCell(stringResource(R.string.live_rsrq), dbLabel(cell?.rsrqDb))
                    StatCell(stringResource(R.string.live_sinr), dbLabel(cell?.sinrDb ?: cell?.rssnrDb))
                    StatCell(stringResource(R.string.live_band), cell?.band ?: "—")
                }
                val age = state.ageSeconds
                Text(
                    text = when (age) {
                        null -> stringResource(R.string.measure_waiting)
                        0 -> stringResource(R.string.measure_age_now)
                        else -> stringResource(R.string.measure_age, age)
                    },
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val secondsLeft = state.secondsLeft
            if (secondsLeft == null) {
                Button(onClick = onStart, enabled = state.available, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.measure_start_test))
                }
            } else {
                SectionCard {
                    Text(
                        stringResource(R.string.measure_seconds_left, secondsLeft),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    LinearProgressIndicator(
                        progress = { 1f - secondsLeft.toFloat() / SignalTestWindow.DURATION_SECONDS },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                    Text(stringResource(R.string.measure_new_readings) + " · " + state.count)
                    OutlinedButton(onClick = onCancel, modifier = Modifier.padding(top = 8.dp)) {
                        Text(stringResource(R.string.measure_cancel_test))
                    }
                }
            }

            state.results?.let { results ->
                Text(stringResource(R.string.measure_results), style = MaterialTheme.typography.titleLarge)
                if (results.isEmpty()) {
                    Text(stringResource(R.string.measure_no_new_data), style = MaterialTheme.typography.bodyMedium)
                } else {
                    results.forEach { result -> ResultCard(result) }
                    OutlinedButton(onClick = onShare, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.measure_share))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultCard(result: SignalTestSummary) {
    SectionCard(title = sourceLabel(result.source)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            StatCell(stringResource(R.string.measure_median), medianLabel(result.medianDbm))
            StatCell(stringResource(R.string.measure_weakest), stringResource(R.string.metric_dbm, result.weakestDbm))
            StatCell(stringResource(R.string.measure_new_readings), result.count.toString())
        }
    }
}

@Composable
private fun sourceLabel(source: SignalTestSource): String {
    val slot = source.sim?.slotIndex?.takeIf { it >= 0 }
    return listOfNotNull(
        source.sim?.carrierName ?: stringResource(R.string.common_unknown),
        networkLabel(source.network.name),
        if (slot != null) stringResource(R.string.measure_sim, slot + 1) else null,
    ).joinToString(" · ")
}

@Composable
private fun dbLabel(value: Int?): String =
    if (value == null) "—" else stringResource(R.string.metric_db, value)

@Composable
private fun medianLabel(value: Double): String {
    val label = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(value)
    return stringResource(R.string.measure_median_value, label)
}

@Preview(name = "Medición puntual", showBackground = true, widthDp = 360)
@Preview(name = "Medición puntual · letra grande", showBackground = true, widthDp = 360, fontScale = 1.4f)
@Preview(name = "Medición puntual · oscuro", showBackground = true, widthDp = 360, uiMode = 0x20)
@Composable
private fun MeasurePreview() {
    val sim = SimInfo(1, 0, "DIGI ES", null)
    val cell = CellSnapshot(NetworkType.LTE, -91, -12, null, 9, 3, 42, 1300, "B3", true)
    PotenciaAntenasTheme {
        MeasureContent(
            state = SignalMeasureState(
                available = true,
                reading = SelectedCell(sim, cell, cell.networkType),
                ageSeconds = 2,
                results = listOf(SignalTestSummary(SignalTestSource(sim, cell.networkType), 7, -93.5, -107)),
            ),
            onBack = {},
            onStart = {},
            onCancel = {},
            onShare = {},
        )
    }
}
