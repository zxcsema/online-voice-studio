package voice.contests.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "contest_entries")
internal class ContestEntryEntity(
    @Column(nullable = false, updatable = false) val contestId: UUID,
    @Column(nullable = false, updatable = false) val projectId: UUID,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(nullable = false)
    var currentVersion: Int = 1

    @Column(nullable = false)
    var withdrawn: Boolean = false
}
