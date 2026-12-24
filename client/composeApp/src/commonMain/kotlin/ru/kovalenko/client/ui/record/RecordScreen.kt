package ru.kovalenko.client.ui.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.PickedFile
import ru.kovalenko.client.data.createAudioRecorder
import ru.kovalenko.client.data.hasRecordAudioPermission
import ru.kovalenko.client.data.requestRecordAudioPermission
import ru.kovalenko.client.di.AppGraph
import ru.kovalenko.client.ui.components.AppIcons
import ru.kovalenko.client.util.formatDurationMs

@Composable
fun RecordScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isRecording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingFile by remember { mutableStateOf<PickedFile?>(null) }
    var fileName by remember { mutableStateOf("") }
    val recorder = remember { createAudioRecorder() }
    val scope = rememberCoroutineScope()

    recorder.setOnFinished { file ->
        isRecording = false
        if (file != null) {
            fileName = "Запись"
            pendingFile = file
        } else {
            onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose { if (isRecording) recorder.stop() }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(500)
            elapsedMs += 500
        }
    }

    fun start() {
        if (hasRecordAudioPermission()) {
            elapsedMs = 0L
            isRecording = true
            recorder.start()
        } else {
            requestRecordAudioPermission { granted ->
                if (granted) {
                    elapsedMs = 0L
                    isRecording = true
                    recorder.start()
                } else {
                    error = "Нет доступа к микрофону"
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = if (isRecording) "Идёт запись" else "Запись аудио",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = formatDurationMs(elapsedMs),
            style = MaterialTheme.typography.displaySmall,
            color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(24.dp))
        FilledIconButton(
            onClick = { if (isRecording) recorder.stop() else start() },
            modifier = Modifier.size(72.dp),
            colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor =
                        if (isRecording) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                ),
        ) {
            if (isRecording) {
                Icon(AppIcons.Stop, contentDescription = "Остановить")
            } else {
                Icon(AppIcons.Mic, contentDescription = "Начать запись")
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (isRecording) "Нажмите, чтобы остановить" else "Нажмите, чтобы начать запись",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }

    pendingFile?.let { file ->
        AlertDialog(
            onDismissRequest = {
                pendingFile = null
                onBack()
            },
            title = { Text("Сохранить запись") },
            text = {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = fileName.trim().ifBlank { "Запись" }
                        scope.launch {
                            runCatching { AppGraph.api.uploadRecording(name, file) }
                            onBack()
                        }
                        pendingFile = null
                    },
                ) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingFile = null
                        onBack()
                    },
                ) { Text("Отмена") }
            },
        )
    }
}
