package ru.kovalenko.client.ui.detail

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.TranscriptionShortDto
import ru.kovalenko.client.data.createAudioPlayer
import ru.kovalenko.client.di.AppGraph
import ru.kovalenko.client.navigation.Screen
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
fun RecordingDetailScreen(
    screen: Screen.RecordingDetail,
    onOpenTranscription: (String) -> Unit,
    onOpenChat: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: RecordingDetailViewModel =
        viewModel(key = "rec-${screen.recordingId}") { RecordingDetailViewModel(screen.recordingId, AppGraph.api) }
    val state = vm.state
    val snackbarHostState = remember { SnackbarHostState() }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    LaunchedEffect(state.message) {
        state.message?.let {
            vm.clearMessage()
            snackbarHostState.showSnackbar(it)
        }
    }
    LaunchedEffect(state.deleted) {
        if (state.deleted) onBack()
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0.dp),
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(start = 16.dp, top = 12.dp, end = 16.dp),
        ) {
            when {
                state.loading && state.recording == null -> Loading(Modifier.weight(1f))
                state.error != null && state.recording == null ->
                    ErrorState(state.error.orEmpty(), onRetry = vm::load, modifier = Modifier.weight(1f))
                else -> {
                    state.recording?.let { rec ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = rec.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            renameText = rec.title
                                            showRename = true
                                        },
                                    ) { Icon(AppIcons.Edit, contentDescription = "Переименовать") }
                                    IconButton(onClick = onOpenChat) {
                                        Icon(AppIcons.Chat, contentDescription = "Чат")
                                    }
                                    IconButton(onClick = { showDelete = true }) {
                                        Icon(
                                            AppIcons.Delete,
                                            contentDescription = "Удалить",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                Text(
                                    text =
                                        buildString {
                                            append(formatIsoDateTime(rec.createdAt))
                                            rec.durationMs?.let { append(" · ${formatDurationMs(it)}") }
                                            append(" · ${formatBytes(rec.sizeBytes)}")
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                AudioPlayerSection(recordingId = rec.id, mimeType = rec.mimeType)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    state.formError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        )
                    }

                    TranscriptionsTab(
                        state = state,
                        onTranscribe = vm::createTranscription,
                        onOpenTranscription = onOpenTranscription,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (showRename) {
        RenameDialog(
            initial = renameText,
            onConfirm = { newTitle ->
                vm.renameRecording(newTitle.trim())
                showRename = false
            },
            onDismiss = { showRename = false },
        )
    }
    if (showDelete) {
        ConfirmDialog(
            title = "Удалить запись?",
            text = "Запись и все её расшифровки будут удалены без возможности восстановления.",
            onConfirm = {
                vm.deleteRecording()
                showDelete = false
            },
            onDismiss = { showDelete = false },
        )
    }
}

@Composable
private fun TranscriptionsTab(
    state: RecordingDetailState,
    onTranscribe: () -> Unit,
    onOpenTranscription: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onTranscribe,
            enabled = !state.submittingTranscription,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.submittingTranscription) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text("Расшифровать")
            }
        }
        Spacer(Modifier.height(8.dp))

        when {
            state.transcriptionsLoading && state.transcriptions.isEmpty() -> Loading()
            state.transcriptions.isEmpty() ->
                EmptyState("Расшифровок ещё нет. Нажмите «Расшифровать».")
            else ->
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.transcriptions, key = { it.id }) { t ->
                        TranscriptionRow(t, onClick = { onOpenTranscription(t.id) })
                    }
                }
        }
    }
}

@Composable
private fun TranscriptionRow(
    transcription: TranscriptionShortDto,
    onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusChip(transcription.status)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = transcription.model,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = transcription.preview?.ifBlank { null } ?: "—",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatIsoDateTime(transcription.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RenameDialog(
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переименовать запись") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

private enum class AudioStatus { IDLE, LOADING, READY }

@Composable
private fun AudioPlayerSection(
    recordingId: String,
    mimeType: String,
) {
    var isPlaying by remember(recordingId) { mutableStateOf(false) }
    var positionMs by remember(recordingId) { mutableStateOf(0L) }
    var durationMs by remember(recordingId) { mutableStateOf(0L) }
    var status by remember(recordingId) { mutableStateOf(AudioStatus.IDLE) }
    var error by remember(recordingId) { mutableStateOf<String?>(null) }
    val player =
        remember(recordingId) {
            createAudioPlayer {
                isPlaying = false
                positionMs = 0L
            }
        }
    val scope = rememberCoroutineScope()

    DisposableEffect(recordingId) {
        onDispose { player.release() }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            positionMs = player.positionMs
            durationMs = player.durationMs
            delay(500)
        }
    }

    fun loadAndPlay() {
        if (status == AudioStatus.LOADING) return
        status = AudioStatus.LOADING
        error = null
        scope.launch {
            try {
                val bytes = AppGraph.api.downloadAudio(recordingId)
                player.setSource(bytes, mimeType)
                durationMs = player.durationMs
                status = AudioStatus.READY
                player.play()
                isPlaying = true
            } catch (e: Exception) {
                status = AudioStatus.IDLE
                error = "Не удалось загрузить аудио"
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    when {
                        status == AudioStatus.IDLE -> loadAndPlay()
                        isPlaying -> {
                            player.pause()
                            isPlaying = false
                        }

                        else -> {
                            player.play()
                            isPlaying = true
                        }
                    }
                },
                enabled = status != AudioStatus.LOADING,
            ) {
                when {
                    status == AudioStatus.LOADING ->
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)

                    isPlaying -> Icon(AppIcons.Pause, contentDescription = "Пауза")
                    else -> Icon(AppIcons.PlayArrow, contentDescription = "Воспроизвести")
                }
            }
            if (durationMs > 0) {
                Slider(
                    value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                    onValueChange = { value ->
                        player.seekTo(value.toLong())
                        positionMs = value.toLong()
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Text(
                text = "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
