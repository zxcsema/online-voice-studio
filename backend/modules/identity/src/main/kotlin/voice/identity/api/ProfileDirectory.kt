package voice.identity.api

import voice.contracts.identity.Profile

interface ProfileDirectory {
    fun synchronize(subject: String, username: String, name: String): Profile
    fun byUsername(username: String): Profile
    fun bySubjects(subjects: Collection<String>): Map<String, Profile>
}
