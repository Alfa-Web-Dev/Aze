package dev.aze.types

/** Where a piece of information came from. */
enum class Origin { USER, OBSERVED, WEB, INFERRED }

/** How widely a piece of information may travel. Declared from least to most restricted. */
enum class Sensitivity { PUBLIC, PERSONAL, SECRET }

enum class Status { CANDIDATE, ACTIVE, SUPERSEDED, QUARANTINED }

data class Observation(
    val id: String,
    val text: String,
    val origin: Origin,
    val sensitivity: Sensitivity,
    val atMillis: Long,
)

data class Statement(
    val id: String,
    val subject: String,
    val predicate: String,
    val obj: String,
    val origin: Origin,
    val sensitivity: Sensitivity,
    val confidence: Double,
    val validFrom: Long,
    val recordedAt: Long,
    val validTo: Long? = null,
    val status: Status = Status.CANDIDATE,
    val sourceIds: Set<String> = emptySet(),
) {
    init {
        require(confidence in 0.0..1.0) { "confidence must be between 0 and 1" }
    }
}

/** A value handed to a tool, carrying where it came from so policy can follow it. */
data class Value(val text: String, val origin: Origin, val sensitivity: Sensitivity)

/** What the reasoner wants done. It is only a request; policy decides. */
data class ActionRequest(
    val action: String,
    val arguments: Map<String, Value> = emptyMap(),
    val targetPackage: String? = null,
)
