package voice.contests.entity

import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.io.Serializable
import java.util.UUID

@Embeddable
internal data class PremiereVoteId(val windowId: UUID, val subject: String) : Serializable

@Entity
@Table(name = "premiere_votes")
internal class PremiereVote(
    @EmbeddedId val id: PremiereVoteId,
    val actingScore: Short,
    val timingScore: Short,
    val soundScore: Short,
)
