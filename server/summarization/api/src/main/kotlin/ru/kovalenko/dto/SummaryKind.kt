package ru.kovalenko.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SummaryKind {
    @SerialName("short")
    SHORT,

    @SerialName("detailed")
    DETAILED,

    @SerialName("action_items")
    ACTION_ITEMS,

    @SerialName("custom")
    CUSTOM,
}
