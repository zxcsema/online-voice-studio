package voice.studio.controller

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.validation.Errors
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import voice.contracts.studio.CharacterInput
import voice.contracts.studio.LineInput
import voice.contracts.studio.SceneInput
import voice.contracts.studio.ScriptImportRequest
import voice.contracts.studio.ScriptImportResult
import voice.contracts.web.invalid
import voice.studio.service.ScriptCommands
import voice.studio.service.ScriptQueries
import java.util.UUID

@RestController
@RequestMapping("/api/workspace/projects/{id}")
internal class ScriptController(private val commands: ScriptCommands, private val queries: ScriptQueries) {
    @PostMapping("/sources")
    @ResponseStatus(HttpStatus.CREATED)
    fun source(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @RequestParam file: MultipartFile) =
        commands.source(id, user.subject, file)

    @PutMapping("/sources/{asset}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun selectSource(@PathVariable id: UUID, @PathVariable asset: UUID, @AuthenticationPrincipal user: Jwt) =
        commands.selectSource(id, user.subject, asset)

    @PostMapping("/scenes")
    @ResponseStatus(HttpStatus.CREATED)
    fun scene(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @Valid @RequestBody body: SceneInput) =
        commands.scene(id, user.subject, null, body)

    @PutMapping("/scenes/{scene}")
    fun editScene(
        @PathVariable id: UUID,
        @PathVariable scene: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: SceneInput,
    ) = commands.scene(id, user.subject, scene, body)

    @PostMapping("/characters")
    @ResponseStatus(HttpStatus.CREATED)
    fun character(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: CharacterInput,
    ) = commands.character(id, user.subject, null, body)

    @PutMapping("/characters/{character}")
    fun editCharacter(
        @PathVariable id: UUID,
        @PathVariable character: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: CharacterInput,
    ) = commands.character(id, user.subject, character, body)

    @PostMapping("/lines")
    @ResponseStatus(HttpStatus.CREATED)
    fun line(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @Valid @RequestBody body: LineInput) =
        commands.line(id, user.subject, null, body)

    @PutMapping("/lines/{line}")
    fun editLine(
        @PathVariable id: UUID,
        @PathVariable line: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: LineInput,
    ) = commands.line(id, user.subject, line, body)

    @DeleteMapping("/lines/{line}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeLine(@PathVariable id: UUID, @PathVariable line: UUID, @AuthenticationPrincipal user: Jwt) =
        commands.removeLine(id, line, user.subject)

    @DeleteMapping("/scenes/{scene}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeScene(@PathVariable id: UUID, @PathVariable scene: UUID, @AuthenticationPrincipal user: Jwt) =
        commands.removeScene(id, scene, user.subject)

    @PostMapping("/script/import")
    @ResponseStatus(HttpStatus.CREATED)
    fun importScript(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: ScriptImportRequest,
        errors: Errors,
    ): ScriptImportResult {
        if (errors.hasErrors()) {
            val field = errors.fieldError?.field ?: "script"
            invalid("Проверьте поле «$field» в сценарии")
        }
        return commands.importScript(id, user.subject, body)
    }

    @GetMapping("/lines/{line}/versions")
    fun versions(@PathVariable id: UUID, @PathVariable line: UUID, @AuthenticationPrincipal user: Jwt) =
        queries.history(id, line, user.subject)
}
