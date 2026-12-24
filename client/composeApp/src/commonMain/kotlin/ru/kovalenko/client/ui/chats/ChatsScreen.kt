package ru.kovalenko.client.ui.chats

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
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.kovalenko.client.data.JobStatus
import ru.kovalenko.client.data.SummaryDto
import ru.kovalenko.client.di.AppGraph
import ru.kovalenko.client.ui.components.EmptyState
import ru.kovalenko.client.ui.components.ErrorState
import ru.kovalenko.client.ui.components.Loading
import ru.kovalenko.client.util.formatIsoDateTime
import ru.kovalenko.client.util.label

@Composable
fun ChatsScreen(
    onOpenRecording: (recordingId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: ChatsViewModel = viewModel { ChatsViewModel(AppGraph.api) }
    val state = vm.state

    LaunchedEffect(Unit) { vm.load() }

    when {
        state.loading && state.items.isEmpty() -> Loading(modifier)
        state.error != null && state.items.isEmpty() ->
            ErrorState(state.error.orEmpty(), onRetry = vm::load, modifier = modifier)
        state.items.isEmpty() -> EmptyState("Сводок и вопросов пока нет.", modifier)
        else -> {
            val grouped = state.items.groupBy { it.recordingId }
            LazyColumn(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(16.dp),
            ) {
                grouped.forEach { (recordingId, items) ->
                    val last = items.map { it.summary }.sortedBy { it.createdAt }.lastOrNull()
                    item(key = recordingId) {
                        if (last != null) {
                            RecordingChatCard(
                                title = items.first().recordingTitle,
                                summary = last,
                                onClick = { onOpenRecording(recordingId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingChatCard(
    title: String,
    summary: SummaryDto,
    onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            SummaryPreview(summary)
        }
    }
}

@Composable
private fun SummaryPreview(summary: SummaryDto) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = summary.prompt?.ifBlank { null }?.let { "Вопрос" } ?: summary.kind.label(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatIsoDateTime(summary.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!summary.prompt.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = summary.prompt.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text =
                when (summary.status) {
                    JobStatus.DONE -> summary.content.orEmpty()
                    JobStatus.FAILED -> summary.errorMessage ?: "Ошибка"
                    else -> "Обрабатывается…"
                },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
        )
    }
}
