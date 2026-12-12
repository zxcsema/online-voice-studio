package voice.identity.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.identity.entity.ProfileEntity

internal interface ProfileRepository : JpaRepository<ProfileEntity, String> {
    fun findByUsername(username: String): ProfileEntity?

    @Modifying
    @Query(
        value = """
            INSERT INTO profiles(subject, username, name) VALUES (:subject, :username, :name)
            ON CONFLICT DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertIfAbsent(subject: String, username: String, name: String): Int
}
