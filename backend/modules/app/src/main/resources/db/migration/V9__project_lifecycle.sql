ALTER TABLE projects
    ADD COLUMN archived_at timestamptz,
    ADD COLUMN published_at timestamptz;

UPDATE projects p SET published_at = initial_release.created_at
FROM (
    SELECT project_id, min(created_at) AS created_at FROM releases GROUP BY project_id
) initial_release
WHERE p.id = initial_release.project_id;

ALTER TABLE builds ADD COLUMN credits jsonb;

INSERT INTO entry_version_members (version_id, subject)
SELECT v.id, b.engineer_subject FROM entry_versions v JOIN builds b ON b.id = v.build_id
WHERE b.engineer_subject IS NOT NULL
ON CONFLICT DO NOTHING;

-- Preserve the existing programme. Resolve duplicate entries only while its programme is still editable.
WITH duplicates AS (
    SELECT e.id, row_number() OVER (
        PARTITION BY e.contest_id, p.owner_subject
        ORDER BY (v.status = 'ADMITTED') DESC, v.submitted_at DESC, e.id
    ) AS priority
    FROM contest_entries e
    JOIN projects p ON p.id = e.project_id
    JOIN contests c ON c.id = e.contest_id
    JOIN entry_versions v ON v.entry_id = e.id AND v.version = e.current_version
    WHERE c.status = 'OPEN' AND NOT e.withdrawn
)
UPDATE contest_entries e SET withdrawn = true
FROM duplicates d WHERE d.id = e.id AND d.priority > 1;
