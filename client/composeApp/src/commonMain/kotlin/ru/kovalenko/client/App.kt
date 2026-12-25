package ru.kovalenko.client

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import ru.kovalenko.client.data.SystemBackHandler
import ru.kovalenko.client.di.AppGraph
import ru.kovalenko.client.navigation.Navigator
import ru.kovalenko.client.navigation.Screen
import ru.kovalenko.client.ui.auth.AuthScreen
import ru.kovalenko.client.ui.chat.ChatScreen
import ru.kovalenko.client.ui.chats.ChatsScreen
import ru.kovalenko.client.ui.components.AppIcons
import ru.kovalenko.client.ui.donate.DonateScreen
import ru.kovalenko.client.ui.detail.RecordingDetailScreen
import ru.kovalenko.client.ui.detail.TranscriptionDetailScreen
import ru.kovalenko.client.ui.record.RecordScreen
import ru.kovalenko.client.ui.recordings.RecordingsScreen
import ru.kovalenko.client.ui.settings.SettingsScreen
import ru.kovalenko.client.ui.theme.AppTheme
import ru.kovalenko.client.ui.transcriptions.TranscriptionsScreen

private data class TabEntry(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val screen: Screen,
)

@Composable
fun App() {
    AppTheme {
        val session by AppGraph.session.collectAsState()
        if (session) {
            MainApp()
        } else {
            AuthScreen()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainApp() {
    val navigator = remember { Navigator() }
    var chatTitle by remember { mutableStateOf<String?>(null) }

    SystemBackHandler(enabled = navigator.stack.size > 1) {
        navigator.back()
    }

    val entries =
        listOf(
            TabEntry("recordings", "Записи", AppIcons.Mic, Screen.Recordings),
            TabEntry("transcriptions", "Расшифровки", AppIcons.Description, Screen.Transcriptions),
            TabEntry("chats", "Чаты", AppIcons.Chat, Screen.Chats),
            TabEntry("settings", "Настройки", AppIcons.Settings, Screen.Settings),
        )

    fun select(entry: TabEntry) {
        navigator.switchTop(entry.screen)
    }

    val screen = navigator.current
    val selectedSection =
        when (screen) {
            Screen.Recordings -> "recordings"
            Screen.Transcriptions, is Screen.TranscriptionDetail -> "transcriptions"
            Screen.Chats, is Screen.Chat -> "chats"
            Screen.Settings, Screen.Donate -> "settings"
            Screen.Record, is Screen.RecordingDetail -> "recordings"
        }
    val isTop =
        screen == Screen.Recordings ||
            screen == Screen.Transcriptions ||
            screen == Screen.Chats ||
            screen == Screen.Settings

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text =
                            if (screen is Screen.Chat) {
                                chatTitle?.ifBlank { null } ?: "Чат"
                            } else {
                                titleFor(screen)
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (!isTop) {
                        IconButton(onClick = navigator::back) {
                            Icon(AppIcons.ArrowBack, contentDescription = "Назад")
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                entries.forEach { entry ->
                    NavigationBarItem(
                        selected = selectedSection == entry.id,
                        onClick = { select(entry) },
                        icon = { Icon(entry.icon, contentDescription = entry.label) },
                        label = {
                            Text(entry.label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                        },
                    )
                }
            }
        },
    ) { padding ->
        val contentModifier = Modifier.padding(padding)
        when (screen) {
            is Screen.Recordings ->
                RecordingsScreen(
                    onOpenRecording = { navigator.open(Screen.RecordingDetail(it.id)) },
                    onOpenRecord = { navigator.open(Screen.Record) },
                    modifier = contentModifier,
                )

            is Screen.Transcriptions ->
                TranscriptionsScreen(
                    onOpenTranscription = { recordingId, transcriptionId ->
                        navigator.open(Screen.TranscriptionDetail(recordingId, transcriptionId))
                    },
                    modifier = contentModifier,
                )

            is Screen.Chats ->
                ChatsScreen(
                    onOpenRecording = { navigator.open(Screen.Chat(it)) },
                    modifier = contentModifier,
                )

            is Screen.Settings ->
                SettingsScreen(
                    onDonate = { navigator.open(Screen.Donate) },
                    modifier = contentModifier,
                )

            is Screen.Donate -> DonateScreen(modifier = contentModifier)

            is Screen.Record -> RecordScreen(onBack = navigator::back, modifier = contentModifier)

            is Screen.RecordingDetail ->
                RecordingDetailScreen(
                    screen = screen,
                    onOpenTranscription = { navigator.open(Screen.TranscriptionDetail(screen.recordingId, it)) },
                    onOpenChat = { navigator.open(Screen.Chat(screen.recordingId)) },
                    onBack = navigator::back,
                    modifier = contentModifier,
                )

            is Screen.Chat ->
                ChatScreen(
                    recordingId = screen.recordingId,
                    onTitleChange = { chatTitle = it },
                    modifier = contentModifier,
                )

            is Screen.TranscriptionDetail ->
                TranscriptionDetailScreen(
                    screen = screen,
                    onBack = navigator::back,
                    modifier = contentModifier,
                )
        }
    }
}

private fun titleFor(screen: Screen): String =
    when (screen) {
        Screen.Recordings -> "Записи"
        Screen.Transcriptions -> "Расшифровки"
        Screen.Chats -> "Чаты"
        Screen.Settings -> "Настройки"
        Screen.Donate -> "Донат"
        is Screen.RecordingDetail -> "Запись"
        is Screen.Chat -> "Чат"
        is Screen.Record -> "Запись"
        is Screen.TranscriptionDetail -> "Расшифровка"
    }
