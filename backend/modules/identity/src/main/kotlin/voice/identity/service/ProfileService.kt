package voice.identity.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contracts.identity.MAX_PROFILE_NAME_LENGTH
import voice.contracts.identity.Profile
import voice.contracts.identity.ProfileInput
import voice.contracts.web.conflict
import voice.contracts.web.missing
import voice.identity.api.ProfileDirectory
import voice.identity.api.synchronize
import voice.identity.entity.ProfileEntity
import voice.identity.repository.ProfileRepository

@Service
@Transactional(readOnly = true)
internal class ProfileService(private val repository: ProfileRepository) : ProfileDirectory {
    @Transactional
    override fun synchronize(subject: String, username: String, name: String): Profile {
        val profile = repository.findByIdOrNull(subject) ?: run {
            repository.insertIfAbsent(subject, username, name.take(MAX_PROFILE_NAME_LENGTH))
            repository.findByIdOrNull(subject) ?: conflict("Это имя пользователя уже занято")
        }
        profile.username = username
        return profile.toProfile()
    }

    override fun byUsername(username: String): Profile = repository.findByUsername(username.trim())?.toProfile()
        ?: missing("Пользователь не найден. Профиль появится после первого входа.")

    override fun bySubjects(subjects: Collection<String>): Map<String, Profile> =
        repository.findAllById(subjects).associate { it.subject to it.toProfile() }

    @Transactional
    fun change(user: Jwt, input: ProfileInput): Profile {
        synchronize(user)
        val profile = find(user.subject)
        profile.name = input.name.trim()
        profile.bio = input.bio.trim()

        return profile.toProfile()
    }

    private fun find(subject: String): ProfileEntity =
        repository.findByIdOrNull(subject) ?: missing("Профиль не найден")
}
