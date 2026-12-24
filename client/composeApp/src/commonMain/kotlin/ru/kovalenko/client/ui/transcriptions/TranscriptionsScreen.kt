package ru.kovalenko.client.ui.transcriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.kovalenko.client.di.AppGraph
import ru.kovalenko.client.ui.components.EmptyState
import ru.kovalenko.client.ui.components.ErrorState
import ru.kovalenko.client.ui.components.Loading
import ru.kovalenko.client.ui.components.StatusChip
import ru.kovalenko.client.util.formatIsoDateTime

@Composable
fun TranscriptionsScreen(
    onOpenTranscription: (recordingId: String, transcriptionId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: TranscriptionsViewModel = viewModel { TranscriptionsViewModel(AppGraph.api) }
    val state = vm.state

    LaunchedEffect(Unit) { vm.load() }

    when {
        state.loading && state.items.isEmpty() -> Loading(modifier)
        state.error != null && state.items.isEmpty() ->
            ErrorState(state.error.orEmpty(), onRetry = vm::load, modifier = modifier)
        state.items.isEmpty() -> EmptyState("Расшифровок пока нет.", modifier)
        else ->
            LazyColumn(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(16.dp),
            ) {
                items(state.items, key = { it.transcription.id }) { item ->
                    Card(
                        onClick = { onOpenTranscription(item.recordingId, item.transcription.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(
                                text = item.recordingTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusChip(item.transcription.status)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = item.transcription.model,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = item.transcription.preview?.ifBlank { null } ?: "—",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = formatIsoDateTime(item.transcription.createdAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
    }
}
