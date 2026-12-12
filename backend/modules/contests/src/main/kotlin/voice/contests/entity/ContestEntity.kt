package voice.contests.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import voice.contracts.contests.ContestSummary
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "contests")
internal class ContestEntity(
    @Column(nullable = false, updatable = false) val organizer: String,
    @Column(nullable = false, length = 200) var title: String,
    @Column(nullable = false, columnDefinition = "text") var rules: String,
    @Column(nullable = false) var sourceId: UUID,
    @Column(nullable = false) var deadline: OffsetDateTime,
    @Column(nullable = false) var premiereAt: OffsetDateTime,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(nullable = false, columnDefinition = "text")
    var status: String = "DRAFT"

    fun accepting() = status == "OPEN" && Instant.now() < deadline.toInstant()

    fun summary() = ContestSummary(checkNotNull(id), title, rules, deadline, premiereAt, status, accepting())
}
