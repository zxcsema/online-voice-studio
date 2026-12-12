package voice.media.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.media.entity.MediaAssetEntity
import java.util.UUID

internal interface MediaAssetRepository : JpaRepository<MediaAssetEntity, UUID> {
    @Modifying
    @Query(
        value = """
            INSERT INTO media_assets(id,object_key,content_type,size_bytes,duration_ms)
            VALUES (:id,:key,:type,:size,:duration) ON CONFLICT (id) DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertOnce(id: UUID, key: String, type: String, size: Long, duration: Long): Int
}
