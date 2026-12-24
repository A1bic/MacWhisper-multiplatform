package ru.kovalenko.client.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.kovalenko.client.data.JobStatus
import ru.kovalenko.client.data.SummaryDto
import ru.kovalenko.client.data.SummaryKind
import ru.kovalenko.client.di.AppGraph
import ru.kovalenko.client.ui.components.AppIcons
import ru.kovalenko.client.ui.components.EmptyState
import ru.kovalenko.client.ui.components.Loading
import ru.kovalenko.client.util.label

@Composable
fun ChatScreen(
    recordingId: String,
    onTitleChange: (String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val vm: ChatViewModel =
        viewModel(key = "chat-$recordingId") { ChatViewModel(recordingId, AppGraph.api) }
    val state = vm.state

    LaunchedEffect(Unit) { vm.load() }
    LaunchedEffect(state.recordingTitle) { onTitleChange(state.recordingTitle) }

    var question by remember { mutableStateOf("") }
    var showPrompts by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val messages = state.summaries.sortedBy { it.createdAt }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.size - 1)
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .collect { if (it) showPrompts = false }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            when {
                state.loading && state.summaries.isEmpty() -> Loading(Modifier.weight(1f))
                !state.hasDone && !state.loading ->
                    EmptyState(
                        "Сначала расшифруйте запись — после этого здесь можно задавать вопросы и делать сводки.",
                        Modifier.weight(1f),
                    )
                else -> {
                    state.formError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        )
                    }

                    when {
                        state.summariesLoading && state.summaries.isEmpty() -> Loading(Modifier.weight(1f))
                        state.summaries.isEmpty() ->
                            EmptyState("Задайте вопрос или выберите тип сводки.", Modifier.weight(1f))
                        else ->
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                items(messages, key = { it.id }) { summary ->
                                    SummaryBubble(summary)
                                }
                            }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) {
                        OutlinedTextField(
                            value = question,
                            onValueChange = { question = it },
                            placeholder = { Text("Сообщение…") },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { showPrompts = !showPrompts }) {
                            Icon(AppIcons.AutoAwesome, contentDescription = "Готовые промпты")
                        }
                        FilledIconButton(
                            onClick = {
                                vm.createSummary(SummaryKind.CUSTOM, question.trim())
                                question = ""
                            },
                            enabled = !state.submittingSummary && question.isNotBlank(),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(AppIcons.Send, contentDescription = "Отправить")
                        }
                    }
                }
            }
        }

        if (showPrompts) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { showPrompts = false },
            )
        }

        AnimatedVisibility(
            visible = showPrompts,
            enter = fadeIn() + scaleIn(transformOrigin = TransformOrigin(1f, 1f)),
            exit = fadeOut() + scaleOut(transformOrigin = TransformOrigin(1f, 1f)),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = 88.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(selected = false, onClick = { vm.createSummary(SummaryKind.SHORT, null); showPrompts = false }, enabled = !state.submittingSummary, label = { Text("Кратко") }, colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface))
                FilterChip(selected = false, onClick = { vm.createSummary(SummaryKind.DETAILED, null); showPrompts = false }, enabled = !state.submittingSummary, label = { Text("Подробно") }, colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface))
                FilterChip(selected = false, onClick = { vm.createSummary(SummaryKind.ACTION_ITEMS, null); showPrompts = false }, enabled = !state.submittingSummary, label = { Text("Дела") }, colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface))
            }
        }
    }
}

@Composable
private fun SummaryBubble(summary: SummaryDto) {
    val isQuestion = !summary.prompt.isNullOrBlank()
    Column(Modifier.fillMaxWidth()) {
        if (isQuestion) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                ) {
                    Text(
                        text = summary.prompt.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (!isQuestion) {
                        Text(
                            text = summary.kind.label(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    when (summary.status) {
                        JobStatus.DONE ->
                            Text(
                                text = summary.content.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                            )

                        JobStatus.FAILED ->
                            Text(
                                text = summary.errorMessage ?: "Не удалось выполнить",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )

                        else ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Готовлю ответ…", style = MaterialTheme.typography.bodyMedium)
                            }
                    }
                }
            }
        }
    }
}
