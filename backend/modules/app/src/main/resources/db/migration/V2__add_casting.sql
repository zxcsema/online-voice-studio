CREATE TABLE castings (
    project_id uuid PRIMARY KEY REFERENCES projects (id) ON DELETE CASCADE,
    role varchar(100) NOT NULL,
    brief varchar(1000) NOT NULL,
    open boolean NOT NULL
);

CREATE TABLE casting_applications (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES castings (project_id) ON DELETE CASCADE,
    candidate_subject varchar(255) NOT NULL,
    candidate_name varchar(255) NOT NULL,
    message varchar(1000) NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('SUBMITTED', 'ACCEPTED', 'REJECTED')),
    UNIQUE (project_id, candidate_subject)
);

CREATE INDEX casting_applications_candidate_idx ON casting_applications (candidate_subject);
CREATE UNIQUE INDEX casting_applications_accepted_idx
    ON casting_applications (project_id) WHERE status = 'ACCEPTED';
