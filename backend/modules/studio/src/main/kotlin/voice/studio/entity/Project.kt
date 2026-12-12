package voice.studio.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import voice.contracts.studio.ProjectResponse
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "projects")
class Project(
    @Column(nullable = false, length = 200)
    var title: String,

    @Column(nullable = false, columnDefinition = "text")
    var description: String,

    @Column(nullable = false, updatable = false)
    val ownerSubject: String,

    @Column(updatable = false)
    val excludedSubject: String? = null,

    @Column(updatable = false)
    val sourceId: UUID? = null,

    @Column(updatable = false)
    val contestId: UUID? = null,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private var id: UUID? = null

    @Column(nullable = false, insertable = false, updatable = false)
    val revision: Long = 0

    var archivedAt: OffsetDateTime? = null
    var publishedAt: OffsetDateTime? = null

    fun toResponse() = ProjectResponse(
        id = checkNotNull(id),
        title = title,
        description = description,
    )
}
