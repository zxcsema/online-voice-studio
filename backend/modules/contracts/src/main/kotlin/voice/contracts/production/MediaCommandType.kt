package voice.contracts.production

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonValue

enum class MediaCommandType(@get:JsonValue val wireValue: String) {
    BUILD_REQUESTED("BuildRequested"),
    CANCEL_BUILD("CancelBuild"),
    UNKNOWN("Unknown");

    companion object {
        @JvmStatic
        @JsonCreator
        fun fromWire(value: String): MediaCommandType = entries.firstOrNull { it.wireValue == value } ?: UNKNOWN
    }
}
