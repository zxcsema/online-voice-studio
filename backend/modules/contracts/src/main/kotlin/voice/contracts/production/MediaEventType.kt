package voice.contracts.production

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonValue

enum class MediaEventType(@get:JsonValue val wireValue: String) {
    BUILD_PROGRESS("BuildProgress"),
    BUILD_READY("BuildReady"),
    BUILD_FAILED("BuildFailed"),
    UNKNOWN("Unknown");

    companion object {
        @JvmStatic
        @JsonCreator
        fun fromWire(value: String): MediaEventType = entries.firstOrNull { it.wireValue == value } ?: UNKNOWN
    }
}
