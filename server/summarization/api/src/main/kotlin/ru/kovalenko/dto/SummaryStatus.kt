package ru.kovalenko.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SummaryStatus {
    @SerialName("queued")
    QUEUED,

    @SerialName("processing")
    PROCESSING,

    @SerialName("done")
    DONE,

    @SerialName("failed")
    FAILED,
}
