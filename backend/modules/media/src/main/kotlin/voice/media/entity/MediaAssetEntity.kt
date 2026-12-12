package voice.media.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import voice.media.api.Asset
import java.util.UUID

@Entity
@Table(name = "media_assets")
internal class MediaAssetEntity(
    @Id val id: UUID,
    @Column(nullable = false, columnDefinition = "text") val objectKey: String,
    @Column(nullable = false, columnDefinition = "text") val contentType: String,
    @Column(nullable = false) val sizeBytes: Long,
    @Column(nullable = false) val durationMs: Long,
) {
    fun toAsset() = Asset(id, objectKey, contentType, sizeBytes, durationMs)
}
