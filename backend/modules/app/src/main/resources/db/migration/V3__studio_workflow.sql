CREATE TABLE profiles (
    subject varchar(255) PRIMARY KEY,
    username varchar(255) NOT NULL UNIQUE,
    name varchar(120) NOT NULL,
    bio varchar(2000) NOT NULL DEFAULT ''
);

CREATE TABLE notices (
    id uuid PRIMARY KEY,
    subject varchar(255) NOT NULL,
    message varchar(500) NOT NULL,
    target varchar(500) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    read_at timestamptz
);
CREATE INDEX notices_subject_idx ON notices(subject, created_at DESC);

CREATE TABLE media_assets (
    id uuid PRIMARY KEY,
    object_key text NOT NULL UNIQUE,
    content_type text NOT NULL,
    size_bytes bigint NOT NULL CHECK (size_bytes > 0),
    duration_ms bigint NOT NULL CHECK (duration_ms > 0),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE contests (
    id uuid PRIMARY KEY,
    organizer varchar(255) NOT NULL,
    title varchar(200) NOT NULL,
    rules text NOT NULL,
    source_id uuid NOT NULL REFERENCES media_assets,
    deadline timestamptz NOT NULL,
    premiere_at timestamptz NOT NULL,
    status text NOT NULL CHECK (status IN ('DRAFT', 'OPEN', 'PROGRAM')),
    CHECK (premiere_at > deadline)
);

ALTER TABLE projects
    ADD COLUMN revision bigint NOT NULL DEFAULT 0,
    ADD COLUMN source_id uuid REFERENCES media_assets,
    ADD COLUMN contest_id uuid REFERENCES contests,
    ADD COLUMN excluded_subject varchar(255);
CREATE INDEX projects_contest_idx ON projects(contest_id);

CREATE TABLE project_sources (
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    version integer NOT NULL,
    asset_id uuid NOT NULL REFERENCES media_assets,
    PRIMARY KEY (project_id, version),
    UNIQUE (project_id, asset_id)
);
CREATE TABLE scenes (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    name varchar(160) NOT NULL,
    start_ms bigint NOT NULL CHECK (start_ms >= 0),
    end_ms bigint NOT NULL CHECK (end_ms > start_ms)
);
CREATE TABLE characters (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    name varchar(100) NOT NULL,
    description varchar(2000) NOT NULL,
    UNIQUE (project_id, name)
);
CREATE TABLE auditions (
    id uuid PRIMARY KEY,
    character_id uuid NOT NULL REFERENCES characters ON DELETE CASCADE,
    brief varchar(2000) NOT NULL,
    sample varchar(2000) NOT NULL,
    open boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX auditions_open_idx ON auditions(character_id) WHERE open;
CREATE TABLE audition_takes (
    id uuid PRIMARY KEY,
    audition_id uuid NOT NULL REFERENCES auditions ON DELETE CASCADE,
    subject varchar(255) NOT NULL,
    asset_id uuid NOT NULL REFERENCES media_assets,
    message varchar(1000) NOT NULL,
    UNIQUE (audition_id, subject)
);
CREATE TABLE invitations (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    character_id uuid REFERENCES characters ON DELETE CASCADE,
    subject varchar(255) NOT NULL,
    audition_take_id uuid REFERENCES audition_takes,
    expires_at timestamptz NOT NULL,
    status text NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX invitations_subject_idx ON invitations(subject, created_at DESC);
CREATE TABLE assignments (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    character_id uuid REFERENCES characters ON DELETE CASCADE,
    subject varchar(255) NOT NULL,
    began_at timestamptz NOT NULL DEFAULT now(),
    ended_at timestamptz
);
CREATE UNIQUE INDEX assignments_character_idx ON assignments(character_id)
    WHERE character_id IS NOT NULL AND ended_at IS NULL;
CREATE UNIQUE INDEX assignments_engineer_idx ON assignments(project_id, subject)
    WHERE character_id IS NULL AND ended_at IS NULL;
CREATE INDEX assignments_subject_idx ON assignments(subject, project_id) WHERE ended_at IS NULL;

CREATE TABLE script_lines (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects ON DELETE CASCADE,
    current_version integer NOT NULL
);
CREATE TABLE line_versions (
    line_id uuid NOT NULL REFERENCES script_lines ON DELETE CASCADE,
    version integer NOT NULL,
    scene_id uuid NOT NULL REFERENCES scenes ON DELETE CASCADE,
    character_id uuid NOT NULL REFERENCES characters ON DELETE CASCADE,
    text varchar(4000) NOT NULL,
    start_ms bigint NOT NULL CHECK (start_ms >= 0),
    end_ms bigint NOT NULL CHECK (end_ms > start_ms),
    required boolean NOT NULL,
    due_at timestamptz,
    selected_take_id uuid,
    PRIMARY KEY (line_id, version)
);
CREATE TABLE voice_takes (
    id uuid PRIMARY KEY,
    line_id uuid NOT NULL,
    version integer NOT NULL,
    asset_id uuid NOT NULL REFERENCES media_assets,
    subject varchar(255) NOT NULL,
    status text NOT NULL CHECK (status IN ('DRAFT', 'SUBMITTED', 'ACCEPTED', 'RETURNED')),
    supersedes uuid REFERENCES voice_takes ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (line_id, version) REFERENCES line_versions ON DELETE CASCADE
);
ALTER TABLE line_versions ADD FOREIGN KEY (selected_take_id) REFERENCES voice_takes DEFERRABLE INITIALLY DEFERRED;
CREATE INDEX voice_takes_line_idx ON voice_takes(line_id, version);
CREATE TABLE take_reviews (
    id uuid PRIMARY KEY,
    take_id uuid NOT NULL REFERENCES voice_takes ON DELETE CASCADE,
    reviewer varchar(255) NOT NULL,
    status text NOT NULL,
    note varchar(2000) NOT NULL,
    time_ms bigint,
    created_at timestamptz NOT NULL DEFAULT now()
);
