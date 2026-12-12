package voice.production.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import voice.production.MAX_EXTRA_TRACK_NAME_LENGTH
import java.util.UUID

@Entity
@Table(name = "extra_tracks")
internal class ExtraTrackEntity(
    @Column(nullable = false, updatable = false) val projectId: UUID,
    @Column(nullable = false, updatable = false) val assetId: UUID,
    @Column(nullable = false, updatable = false, length = MAX_EXTRA_TRACK_NAME_LENGTH) val name: String,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null
}
