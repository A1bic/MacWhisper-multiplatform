package ru.kovalenko.client.ui.detail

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.kovalenko.client.data.JobStatus
import ru.kovalenko.client.di.AppGraph
import ru.kovalenko.client.navigation.Screen
import ru.kovalenko.client.ui.components.ConfirmDialog
import ru.kovalenko.client.ui.components.ErrorState
import ru.kovalenko.client.ui.components.Loading
import ru.kovalenko.client.ui.components.StatusChip
import ru.kovalenko.client.util.formatIsoDateTime

@Composable
fun TranscriptionDetailScreen(
    screen: Screen.TranscriptionDetail,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: TranscriptionDetailViewModel =
        viewModel(key = "tr-${screen.transcriptionId}") {
            TranscriptionDetailViewModel(screen.transcriptionId, AppGraph.api)
        }
    val state = vm.state
    val snackbarHostState = remember { SnackbarHostState() }
    var showDelete by remember { mutableStateOf(false) }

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
        when {
            state.loading && state.transcription == null -> Loading(Modifier.padding(padding))
            state.error != null && state.transcription == null ->
                ErrorState(state.error.orEmpty(), onRetry = vm::load, modifier = Modifier.padding(padding))
            else ->
                Column(
                    modifier =
                        Modifier
                            .padding(padding)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                ) {
                    state.transcription?.let { t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusChip(t.status)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = t.model,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Создана: ${formatIsoDateTime(t.createdAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))

                        when (t.status) {
                            JobStatus.DONE -> {
                                if (state.editing) {
                                    OutlinedTextField(
                                        value = state.editText,
                                        onValueChange = vm::onEditTextChange,
                                        modifier = Modifier.fillMaxWidth().height(300.dp),
                                    )
                                    Row {
                                        Button(
                                            onClick = vm::saveEdit,
                                            enabled = !state.saving,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            if (state.saving) {
                                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            } else {
                                                Text("Сохранить")
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        OutlinedButton(onClick = vm::cancelEdit, modifier = Modifier.weight(1f)) {
                                            Text("Отмена")
                                        }
                                    }
                                } else {
                                    SelectionContainer {
                                        Text(
                                            text = t.fullText?.ifBlank { null } ?: "(пусто)",
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }

                            JobStatus.FAILED -> {
                                Text(
                                    text = t.errorMessage ?: "Не удалось расшифровать",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }

                            else -> {
                                Text(
                                    text = "Идёт расшифровка… Обновление каждые 2 секунды.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(12.dp))
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(onClick = vm::load) { Text("Обновить") }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Row {
                            if (!state.editing && t.status == JobStatus.DONE) {
                                TextButton(onClick = vm::startEdit) { Text("Редактировать") }
                            }
                            if (!state.editing && t.status == JobStatus.DONE) {
                                TextButton(onClick = vm::export, enabled = !state.exporting) {
                                    if (state.exporting) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Экспорт TXT")
                                    }
                                }
                            }
                        }
                        if (!state.editing && t.status == JobStatus.FAILED) {
                            Button(onClick = vm::retry, enabled = !state.retrying) {
                                if (state.retrying) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Повторить")
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showDelete = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Удалить расшифровку", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
        }
    }

    if (showDelete) {
        ConfirmDialog(
            title = "Удалить расшифровку?",
            text = "Текст и все сводки этой расшифровки будут удалены.",
            onConfirm = {
                vm.delete()
                showDelete = false
            },
            onDismiss = { showDelete = false },
        )
    }
}
