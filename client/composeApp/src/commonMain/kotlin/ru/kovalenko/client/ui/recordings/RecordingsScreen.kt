package ru.kovalenko.client.ui.recordings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.kovalenko.client.data.RecordingDto
import ru.kovalenko.client.data.pickAudioFile
import ru.kovalenko.client.di.AppGraph
import ru.kovalenko.client.ui.components.AppIcons
import ru.kovalenko.client.ui.components.ConfirmDialog
import ru.kovalenko.client.ui.components.EmptyState
import ru.kovalenko.client.ui.components.ErrorState
import ru.kovalenko.client.ui.components.Loading
import ru.kovalenko.client.ui.components.StatusChip
import ru.kovalenko.client.util.formatBytes
import ru.kovalenko.client.util.formatDurationMs
import ru.kovalenko.client.util.formatIsoDateTime

@Composable
fun RecordingsScreen(
    onOpenRecording: (RecordingDto) -> Unit,
    onOpenRecord: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: RecordingsViewModel = viewModel { RecordingsViewModel(AppGraph.api) }
    val state = vm.state
    val snackbarHostState = remember { SnackbarHostState() }
    var deleteTarget by remember { mutableStateOf<RecordingDto?>(null) }
    var fabExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.refresh() }

    LaunchedEffect(state.message) {
        state.message?.let {
            vm.clearMessage()
            snackbarHostState.showSnackbar(it)
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End) {
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = fadeIn() + scaleIn(transformOrigin = TransformOrigin(1f, 1f)),
                    exit = fadeOut() + scaleOut(transformOrigin = TransformOrigin(1f, 1f)),
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        SmallFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                pickAudioFile { file -> file?.let(vm::upload) }
                            },
                        ) { Icon(AppIcons.Description, contentDescription = "Выбрать файл") }
                        Spacer(Modifier.height(8.dp))
                        SmallFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                onOpenRecord()
                            },
                        ) { Icon(AppIcons.Mic, contentDescription = "Записать аудио") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FloatingActionButton(
                    onClick = { fabExpanded = !fabExpanded },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    if (state.uploading) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(AppIcons.Add, contentDescription = "Добавить")
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::onQueryChange,
                placeholder = { Text("Поиск по названию и тексту") },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            when {
                state.loading && state.items.isEmpty() -> Loading(Modifier.weight(1f))
                state.error != null && state.items.isEmpty() ->
                    ErrorState(state.error.orEmpty(), onRetry = vm::refresh, modifier = Modifier.weight(1f))
                state.items.isEmpty() ->
                    EmptyState(
                        "Записей пока нет.\nНажмите «+», чтобы загрузить аудио.",
                        Modifier.weight(1f),
                    )
                else ->
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
                    ) {
                        items(state.items, key = { it.id }) { recording ->
                            RecordingRow(
                                recording = recording,
                                deleting = state.deletingId == recording.id,
                                onClick = { onOpenRecording(recording) },
                                onDelete = { deleteTarget = recording },
                            )
                        }
                        if (state.nextCursor != null) {
                            item {
                                TextButton(
                                    onClick = vm::loadMore,
                                    enabled = !state.loadingMore,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (state.loadingMore) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Показать ещё")
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Удалить запись?",
            text = "«${target.title}» будет удалена без возможности восстановления.",
            onConfirm = {
                vm.delete(target)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun RecordingRow(
    recording: RecordingDto,
    deleting: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = recording.title,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text =
                        buildString {
                            append(formatIsoDateTime(recording.createdAt))
                            recording.durationMs?.let { append(" · ${formatDurationMs(it)}") }
                            append(" · ${formatBytes(recording.sizeBytes)}")
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                recording.latestTranscription?.let { latest ->
                    Spacer(Modifier.height(8.dp))
                    StatusChip(latest.status)
                }
            }
            IconButton(onClick = onDelete, enabled = !deleting) {
                if (deleting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(AppIcons.Delete, contentDescription = "Удалить")
                }
            }
        }
    }
}
