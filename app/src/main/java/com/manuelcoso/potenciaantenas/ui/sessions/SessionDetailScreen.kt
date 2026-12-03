package com.manuelcoso.potenciaantenas.ui.sessions

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.export.ExportFormat
import com.manuelcoso.potenciaantenas.ui.LocalAppContainer
import com.manuelcoso.potenciaantenas.ui.components.ConfirmDialog
import com.manuelcoso.potenciaantenas.ui.live.downsample
import com.manuelcoso.potenciaantenas.ui.map.TelemetryMap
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
    var weakOnly by rememberSaveable { mutableStateOf(false) }
    var showPoints by rememberSaveable { mutableStateOf(false) }
    var recenterKey by remember { mutableIntStateOf(0) }

    val session = state.session
    val mapPoints = remember(state.samples) { downsample(state.samples, 4_000) }

    fun export(format: ExportFormat) {
        val currentSession = session ?: return
        if (busy) return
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
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                    )
                }
            },
            title = {
                Column {
                    Text(
                        text = session?.name ?: stringResource(R.string.detail_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (session != null) {
                        Text(
                            text = "${formatDate(session.startedAt)} · ${session.operatorName ?: "—"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            actions = {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(20.dp),
                        strokeWidth = 2.dp,
                    )
                }
                IconButton(
                    onClick = { export(ExportFormat.PNG) },
                    enabled = session != null && !busy,
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.detail_share_image),
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, enabled = session != null) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.detail_export),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_png)) },
                            onClick = {
                                menuOpen = false
                                export(ExportFormat.PNG)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_pdf)) },
                            onClick = {
                                menuOpen = false
                                export(ExportFormat.PDF)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_html)) },
                            onClick = {
                                menuOpen = false
                                export(ExportFormat.HTML)
                            },
                        )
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
                    }
                }
                IconButton(
                    onClick = { confirmDelete = true },
                    enabled = session?.isOpen == false,
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.sessions_delete),
                    )
                }
            },
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                session == null || mapPoints.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.detail_no_samples),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                    )
                }

                else -> {
                    TelemetryMap(
                        points = mapPoints,
                        current = null,
                        follow = false,
                        weakOnly = weakOnly,
                        showPoints = showPoints,
                        showLegend = true,
                        fitToRoute = true,
                        recenterKey = recenterKey,
                        modifier = Modifier.fillMaxSize(),
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, end = 96.dp, bottom = 48.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = weakOnly,
                            onClick = { weakOnly = !weakOnly },
                            label = { Text(stringResource(R.string.live_weak_only)) },
                        )
                        FilterChip(
                            selected = showPoints,
                            onClick = { showPoints = !showPoints },
                            label = { Text(stringResource(R.string.live_points)) },
                        )
                        FilterChip(
                            selected = false,
                            onClick = { recenterKey++ },
                            label = { Text(stringResource(R.string.detail_center_route)) },
                        )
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
