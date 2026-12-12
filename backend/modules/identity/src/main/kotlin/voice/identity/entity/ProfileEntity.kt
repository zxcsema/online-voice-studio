package voice.identity.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.DynamicUpdate
import voice.contracts.identity.MAX_PROFILE_BIO_LENGTH
import voice.contracts.identity.MAX_PROFILE_NAME_LENGTH
import voice.contracts.identity.Profile

@Entity
@Table(name = "profiles")
@DynamicUpdate
internal class ProfileEntity(
    @Id val subject: String,
    @Column(nullable = false) var username: String,
    @Column(nullable = false, length = MAX_PROFILE_NAME_LENGTH) var name: String,
    @Column(nullable = false, length = MAX_PROFILE_BIO_LENGTH) var bio: String,
) {
    fun toProfile() = Profile(subject, username, name, bio)
}
