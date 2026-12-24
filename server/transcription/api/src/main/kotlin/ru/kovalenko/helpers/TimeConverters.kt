package ru.kovalenko.helpers

import com.google.protobuf.Timestamp
import com.google.protobuf.timestamp
import kotlin.time.Instant

fun Instant.toProto(): Timestamp =
    timestamp {
        seconds = epochSeconds
        nanos = nanos
    }

fun Timestamp.toInstant(): Instant = Instant.fromEpochSeconds(seconds, nanos.toLong())
