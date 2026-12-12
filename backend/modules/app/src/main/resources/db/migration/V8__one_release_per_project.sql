ALTER TABLE releases
    ADD COLUMN canonical_release_id uuid REFERENCES releases (id),
    ADD COLUMN reissued_at timestamptz;

ALTER TABLE release_comments ADD COLUMN build_id uuid REFERENCES builds (id);

UPDATE release_comments c
SET build_id = r.build_id
FROM releases r
WHERE r.id = c.release_id;

ALTER TABLE release_comments ALTER COLUMN build_id SET NOT NULL;

-- Keep the latest visible release as the main page, and keep old URLs as aliases.
WITH ranked_releases AS (
    SELECT id, first_value(id) OVER (
        PARTITION BY project_id
        ORDER BY visible DESC, created_at DESC, id DESC
    ) AS canonical_id
    FROM releases
)
UPDATE releases r
SET canonical_release_id = ranked.canonical_id
FROM ranked_releases ranked
WHERE r.id = ranked.id AND ranked.id <> ranked.canonical_id;

UPDATE release_comments c
SET release_id = r.canonical_release_id
FROM releases r
WHERE r.id = c.release_id AND r.visible AND r.canonical_release_id IS NOT NULL;

CREATE UNIQUE INDEX releases_one_per_project
    ON releases (project_id)
    WHERE canonical_release_id IS NULL;
