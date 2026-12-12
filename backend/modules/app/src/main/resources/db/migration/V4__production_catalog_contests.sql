CREATE TABLE mixes (
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    version integer NOT NULL,
    settings jsonb NOT NULL,
    PRIMARY KEY (project_id, version)
);
CREATE TABLE extra_tracks (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    asset_id uuid NOT NULL REFERENCES media_assets,
    name varchar(160) NOT NULL
);

CREATE TABLE builds (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    request_key varchar(200) NOT NULL,
    request_body text NOT NULL,
    snapshot jsonb NOT NULL,
    revision bigint NOT NULL,
    status text NOT NULL CHECK (status IN ('ACCEPTED','QUEUED','PROCESSING','READY','FAILED','CANCELLED')),
    progress integer NOT NULL DEFAULT 0 CHECK (progress BETWEEN 0 AND 100),
    result_id uuid REFERENCES media_assets,
    decision text CHECK (decision IN ('APPROVED','RETURNED')),
    note varchar(2000),
    decided_at timestamptz,
    decided_by varchar(255),
    error text,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (project_id, request_key)
);
CREATE TABLE media_outbox (
    id uuid PRIMARY KEY,
    build_id uuid NOT NULL REFERENCES builds ON DELETE CASCADE,
    payload text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE media_inbox (id uuid PRIMARY KEY, processed_at timestamptz NOT NULL DEFAULT now());

CREATE TABLE releases (
    id uuid PRIMARY KEY,
    build_id uuid NOT NULL REFERENCES builds,
    project_id uuid NOT NULL REFERENCES projects,
    source_id uuid NOT NULL REFERENCES media_assets,
    asset_id uuid NOT NULL REFERENCES media_assets,
    title varchar(200) NOT NULL,
    description text NOT NULL,
    credits jsonb NOT NULL,
    visible boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE release_comments (
    id uuid PRIMARY KEY,
    release_id uuid NOT NULL REFERENCES releases ON DELETE CASCADE,
    subject varchar(255) NOT NULL,
    body varchar(2000) NOT NULL,
    time_ms bigint,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE contest_entries (
    id uuid PRIMARY KEY,
    contest_id uuid NOT NULL REFERENCES contests,
    project_id uuid NOT NULL REFERENCES projects,
    current_version integer NOT NULL,
    withdrawn boolean NOT NULL DEFAULT false,
    UNIQUE (contest_id, project_id)
);
CREATE TABLE entry_versions (
    id uuid PRIMARY KEY,
    entry_id uuid NOT NULL REFERENCES contest_entries,
    version integer NOT NULL,
    build_id uuid NOT NULL REFERENCES builds,
    asset_id uuid NOT NULL REFERENCES media_assets,
    title varchar(200) NOT NULL,
    credits jsonb NOT NULL,
    status text NOT NULL CHECK (status IN ('SUBMITTED','ADMITTED','REJECTED')),
    note varchar(2000),
    decided_by varchar(255),
    decided_at timestamptz,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (entry_id, version)
);
CREATE TABLE contest_program (
    contest_id uuid NOT NULL REFERENCES contests,
    sequence_no integer NOT NULL CHECK (sequence_no > 0),
    entry_version_id uuid NOT NULL REFERENCES entry_versions,
    intro_seconds integer NOT NULL,
    buffer_seconds integer NOT NULL,
    rating_seconds integer NOT NULL,
    PRIMARY KEY (contest_id, sequence_no),
    UNIQUE (contest_id, entry_version_id)
);
