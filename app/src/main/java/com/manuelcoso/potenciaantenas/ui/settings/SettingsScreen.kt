package com.manuelcoso.potenciaantenas.ui.settings

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.manuelcoso.potenciaantenas.BuildConfig
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.domain.model.AppSettings
import com.manuelcoso.potenciaantenas.service.TrackingController
import com.manuelcoso.potenciaantenas.ui.LocalAppContainer
import com.manuelcoso.potenciaantenas.ui.components.ConfirmDialog
import com.manuelcoso.potenciaantenas.ui.components.SectionCard
import com.manuelcoso.potenciaantenas.ui.isGranted
import com.manuelcoso.potenciaantenas.ui.openAppSettings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val tracking by TrackingController.status.collectAsStateWithLifecycle()
    val canDelete = !tracking.starting && !tracking.running && !tracking.saving

    var operatorText by remember(settings.preferredOperator) { mutableStateOf(settings.preferredOperator) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    val locationGranted = isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION)
    val phoneGranted = isGranted(context, Manifest.permission.READ_PHONE_STATE)
    val notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        isGranted(context, Manifest.permission.POST_NOTIFICATIONS)

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.settings_title)) })

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(title = stringResource(R.string.settings_sampling)) {
                    StepperRow(
                        title = stringResource(R.string.settings_interval),
                        description = stringResource(R.string.settings_interval_desc),
                        valueLabel = stringResource(R.string.common_seconds, settings.intervalSeconds),
                        canDecrease = settings.intervalSeconds > 1,
                        canIncrease = settings.intervalSeconds < 10,
                        onDecrease = {
                            scope.launch {
                                container.settingsRepository.setIntervalSeconds(settings.intervalSeconds - 1)
                            }
                        },
                        onIncrease = {
                            scope.launch {
                                container.settingsRepository.setIntervalSeconds(settings.intervalSeconds + 1)
                            }
                        },
                    )
                    Spacer(Modifier.height(16.dp))
                    StepperRow(
                        title = stringResource(R.string.settings_distance),
                        description = stringResource(R.string.settings_distance_desc),
                        valueLabel = stringResource(R.string.common_meters, settings.minDistanceMeters),
                        canDecrease = settings.minDistanceMeters > 0,
                        canIncrease = settings.minDistanceMeters < 100,
                        onDecrease = {
                            scope.launch {
                                container.settingsRepository.setMinDistanceMeters(settings.minDistanceMeters - 5)
                            }
                        },
                        onIncrease = {
                            scope.launch {
                                container.settingsRepository.setMinDistanceMeters(settings.minDistanceMeters + 5)
                            }
                        },
                    )
                    Text(
                        text = stringResource(R.string.settings_applies_next),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }

            item {
                SectionCard(title = stringResource(R.string.settings_operator)) {
                    OutlinedTextField(
                        value = operatorText,
                        onValueChange = { value ->
                            operatorText = value
                            scope.launch { container.settingsRepository.setPreferredOperator(value) }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.settings_operator_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (settings.preferredOperator.isNotBlank()) {
                        SwitchRow(
                            title = stringResource(R.string.settings_allow_other_operators),
                            description = stringResource(R.string.settings_allow_other_operators_desc),
                            checked = settings.allowOtherOperators,
                            onCheckedChange = { value ->
                                scope.launch { container.settingsRepository.setAllowOtherOperators(value) }
                            },
                        )
                    }
                }
            }

            item {
                SectionCard {
                    SwitchRow(
                        title = stringResource(R.string.settings_simulation),
                        description = stringResource(R.string.settings_simulation_desc),
                        checked = settings.simulationMode,
                        onCheckedChange = { value ->
                            scope.launch { container.settingsRepository.setSimulationMode(value) }
                        },
                    )
                }
            }

            item {
                SectionCard(title = stringResource(R.string.settings_permissions)) {
                    Text(
                        text = stringResource(R.string.settings_permissions_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    PermissionStatus(stringResource(R.string.perm_location), locationGranted)
                    PermissionStatus(stringResource(R.string.perm_phone), phoneGranted)
                    PermissionStatus(stringResource(R.string.perm_notifications), notificationsGranted)
                    OutlinedButton(
                        onClick = { openAppSettings(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Text(stringResource(R.string.settings_open_settings))
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.settings_data)) {
                    TextButton(
                        onClick = { confirmDeleteAll = true },
                        enabled = canDelete,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_delete_all),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.settings_about)) {
                    Text(
                        text = stringResource(R.string.settings_about_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }

    if (confirmDeleteAll && canDelete) {
        ConfirmDialog(
            title = stringResource(R.string.settings_delete_all_title),
            text = stringResource(R.string.settings_delete_all_body),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { scope.launch { container.sessionRepository.deleteAll() } },
            onDismiss = { confirmDeleteAll = false },
        )
    }
}

@Composable
private fun StepperRow(
    title: String,
    description: String,
    valueLabel: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onDecrease, enabled = canDecrease) {
                Text("−", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(64.dp),
            )
            OutlinedButton(onClick = onIncrease, enabled = canIncrease) {
                Text("+", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionStatus(label: String, granted: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (granted) Icons.Default.Check else Icons.Default.Close,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
        )
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(
            text = if (granted) {
                stringResource(R.string.perm_granted)
            } else {
                stringResource(R.string.perm_state_denied)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
