UPDATE assignments a
SET ended_at = now()
FROM projects p
WHERE a.project_id = p.id AND a.subject = p.owner_subject AND a.ended_at IS NULL;

UPDATE invitations i
SET status = 'CANCELLED'
FROM projects p
WHERE i.project_id = p.id AND i.subject = p.owner_subject AND i.status = 'PENDING';
