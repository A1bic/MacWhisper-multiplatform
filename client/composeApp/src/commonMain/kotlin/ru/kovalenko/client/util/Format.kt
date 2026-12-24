package ru.kovalenko.client.util

import ru.kovalenko.client.data.JobStatus
import ru.kovalenko.client.data.SummaryKind
import kotlin.math.roundToInt

fun JobStatus.label(): String =
    when (this) {
        JobStatus.QUEUED -> "В очереди"
        JobStatus.PROCESSING -> "Обрабатывается"
        JobStatus.DONE -> "Готово"
        JobStatus.FAILED -> "Ошибка"
    }

fun SummaryKind.label(): String =
    when (this) {
        SummaryKind.SHORT -> "Краткая"
        SummaryKind.DETAILED -> "Подробная"
        SummaryKind.ACTION_ITEMS -> "Список действий"
        SummaryKind.CUSTOM -> "Вопрос"
    }

// "2026-12-20T15:30:00.123Z" -> "20.12.2026 15:30"
fun formatIsoDateTime(iso: String?): String {
    if (iso.isNullOrBlank()) return "—"
    val date = iso.take(10).split("-")
    val time = iso.drop(11).take(5)
    return if (date.size == 3) "${date[2]}.${date[1]}.${date[0]} $time" else "$date $time"
}

fun formatDurationMs(ms: Long?): String {
    if (ms == null || ms <= 0) return "—"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val ss = seconds.toString().padStart(2, '0')
    return if (minutes >= 60) {
        val hh = (minutes / 60).toString().padStart(2, '0')
        val mm = (minutes % 60).toString().padStart(2, '0')
        "$hh:$mm:$ss"
    } else {
        "$minutes:$ss"
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes Б"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${round1(kb)} КБ"
    val mb = kb / 1024.0
    if (mb < 1024) return "${round1(mb)} МБ"
    return "${round1(mb / 1024.0)} ГБ"
}

private fun round1(value: Double): String {
    val rounded = (value * 10).roundToInt() / 10.0
    return if (rounded == rounded.toLong().toDouble()) {
        rounded.toLong().toString()
    } else {
        rounded.toString()
    }
}
