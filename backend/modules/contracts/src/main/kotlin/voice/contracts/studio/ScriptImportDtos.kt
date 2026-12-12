package voice.contracts.studio

import com.fasterxml.jackson.annotation.JsonSetter
import com.fasterxml.jackson.annotation.Nulls
import jakarta.validation.Valid
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.OffsetDateTime

const val MAX_SCRIPT_SCENES = 100
const val MAX_SCRIPT_CHARACTERS = 100
const val MAX_SCRIPT_LINES = 500

private const val MAX_TIMECODE_DIGITS = 9
private const val CHARACTER_KEY_PATTERN = "[A-Za-z0-9_-]{1,40}"

data class ScriptImportRequest(
    @field:NotNull @field:PositiveOrZero val projectRevision: Long?,
    @field:Valid val script: ScriptDocument,
)

data class ScriptDocument(
    val dueAt: OffsetDateTime? = null,
    @param:JsonSetter(contentNulls = Nulls.FAIL)
    @field:Size(max = MAX_SCRIPT_CHARACTERS)
    @field:Valid
    val characters: List<ImportCharacter> = emptyList(),
    @param:JsonSetter(contentNulls = Nulls.FAIL)
    @field:Size(max = MAX_SCRIPT_SCENES)
    @field:Valid
    val scenes: List<ImportScene> = emptyList(),
)

data class ImportCharacter(
    @field:Pattern(regexp = CHARACTER_KEY_PATTERN) val key: String,
    @field:NotBlank @field:Size(max = MAX_CHARACTER_NAME_LENGTH) val name: String,
    @field:Size(max = MAX_CHARACTER_DESCRIPTION_LENGTH) val description: String = "",
)

data class ImportScene(
    @field:NotBlank @field:Size(max = MAX_SCENE_NAME_LENGTH) val name: String,
    @field:NotNull
    @field:PositiveOrZero
    @field:Digits(integer = MAX_TIMECODE_DIGITS, fraction = 0)
    val startMs: BigDecimal?,
    @field:NotNull
    @field:Positive
    @field:Digits(integer = MAX_TIMECODE_DIGITS, fraction = 0)
    val endMs: BigDecimal?,
    val dueAt: OffsetDateTime? = null,
    @param:JsonSetter(contentNulls = Nulls.FAIL)
    @field:Size(max = MAX_SCRIPT_LINES)
    @field:Valid
    val lines: List<ImportLine> = emptyList(),
)

data class ImportLine(
    @field:Pattern(regexp = CHARACTER_KEY_PATTERN) val character: String,
    @field:NotBlank @field:Size(max = MAX_LINE_TEXT_LENGTH) val text: String,
    @field:NotNull
    @field:PositiveOrZero
    @field:Digits(integer = MAX_TIMECODE_DIGITS, fraction = 0)
    val startMs: BigDecimal?,
    @field:NotNull
    @field:Positive
    @field:Digits(integer = MAX_TIMECODE_DIGITS, fraction = 0)
    val endMs: BigDecimal?,
    @param:JsonSetter(nulls = Nulls.FAIL) val required: Boolean = true,
    val dueAt: OffsetDateTime? = null,
)

data class ScriptImportResult(
    val scenes: Int,
    val charactersAdded: Int,
    val charactersReused: Int,
    val lines: Int,
)
