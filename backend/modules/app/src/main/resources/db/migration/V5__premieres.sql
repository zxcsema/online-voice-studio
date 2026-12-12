ALTER TABLE contests DROP CONSTRAINT contests_status_check;
ALTER TABLE contests ADD CHECK (status IN ('DRAFT','OPEN','PROGRAM','FINISHED','CANCELLED'));

CREATE TABLE premieres (
    id uuid PRIMARY KEY REFERENCES contests ON DELETE CASCADE,
    status text NOT NULL CHECK (status IN ('WAITING','RUNNING','PAUSED','FINISHED','CANCELLED')),
    elapsed_ms bigint NOT NULL DEFAULT 0 CHECK (elapsed_ms >= 0),
    running_since timestamptz,
    current_phase integer NOT NULL DEFAULT -1,
    revision bigint NOT NULL DEFAULT 0,
    published_segment integer NOT NULL DEFAULT -1
);

INSERT INTO premieres (id, status)
SELECT id, 'WAITING' FROM contests WHERE status = 'PROGRAM';

CREATE TABLE premiere_preparations (
    version_id uuid PRIMARY KEY REFERENCES entry_versions,
    premiere_id uuid NOT NULL REFERENCES premieres ON DELETE CASCADE,
    attempt uuid NOT NULL UNIQUE,
    status text NOT NULL CHECK (status IN ('QUEUED','PROCESSING','READY','FAILED')),
    manifest jsonb,
    queued_at timestamptz NOT NULL,
    error text
);
CREATE INDEX premiere_preparations_queue ON premiere_preparations (queued_at) WHERE status IN ('QUEUED','PROCESSING');

CREATE TABLE premiere_windows (
    id uuid PRIMARY KEY REFERENCES entry_versions,
    premiere_id uuid NOT NULL REFERENCES premieres ON DELETE CASCADE,
    status text NOT NULL CHECK (status IN ('WAITING','OPEN','PAUSED','CLOSED','CANCELLED')),
    opens_at timestamptz,
    closes_at timestamptz
);
CREATE INDEX premiere_windows_premiere ON premiere_windows (premiere_id);

CREATE TABLE entry_version_members (
    version_id uuid NOT NULL REFERENCES entry_versions ON DELETE CASCADE,
    subject varchar(255) NOT NULL,
    PRIMARY KEY (version_id, subject)
);

INSERT INTO entry_version_members (version_id, subject)
SELECT DISTINCT v.id, credit ->> 'subject'
FROM entry_versions v CROSS JOIN LATERAL jsonb_array_elements(v.credits) AS credit
WHERE credit ->> 'subject' IS NOT NULL;

CREATE TABLE premiere_votes (
    window_id uuid NOT NULL REFERENCES premiere_windows ON DELETE CASCADE,
    subject varchar(255) NOT NULL,
    acting_score smallint NOT NULL CHECK (acting_score BETWEEN 1 AND 5),
    timing_score smallint NOT NULL CHECK (timing_score BETWEEN 1 AND 5),
    sound_score smallint NOT NULL CHECK (sound_score BETWEEN 1 AND 5),
    PRIMARY KEY (window_id, subject)
);

CREATE TABLE premiere_commands (
    id uuid PRIMARY KEY,
    premiere_id uuid NOT NULL REFERENCES premieres ON DELETE CASCADE,
    subject varchar(255) NOT NULL,
    action text NOT NULL CHECK (action IN ('PAUSE','RESUME','CANCEL','RETRY_PREPARATION')),
    status text NOT NULL CHECK (status IN ('PENDING','APPLIED','REJECTED')),
    created_at timestamptz NOT NULL,
    message text
);
CREATE INDEX premiere_commands_queue ON premiere_commands (premiere_id, created_at) WHERE status = 'PENDING';
