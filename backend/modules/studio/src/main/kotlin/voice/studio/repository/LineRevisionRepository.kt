package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.studio.entity.LineRevisionEntity
import voice.studio.entity.LineRevisionId
import java.util.UUID

internal interface LineRevisionRepository : JpaRepository<LineRevisionEntity, LineRevisionId> {
    @Query(
        """
        select count(v) > 0 from LineRevisionEntity v join ScriptLineEntity l
            on l.id = v.id.lineId and l.currentVersion = v.id.version
        where l.projectId = :project and v.sceneId = :scene and (v.startMs < :start or v.endMs > :end)
        """,
    )
    fun hasLineOutside(project: UUID, scene: UUID, start: Long, end: Long): Boolean

    fun existsBySceneId(sceneId: UUID): Boolean

    @Modifying
    @Query(
        value = """
        UPDATE line_versions v SET selected_take_id = NULL
        FROM script_lines l
        WHERE l.project_id = :project AND l.id = v.line_id AND l.current_version = v.version
        AND v.selected_take_id IS NOT NULL
        """,
        nativeQuery = true,
    )
    fun resetSelections(project: UUID): Int
}
