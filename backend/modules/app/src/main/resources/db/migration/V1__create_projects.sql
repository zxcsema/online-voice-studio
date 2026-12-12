CREATE TABLE projects (
    id uuid PRIMARY KEY,
    title varchar(200) NOT NULL,
    description text NOT NULL,
    owner_subject varchar(255) NOT NULL
);

CREATE INDEX projects_owner_subject_idx ON projects (owner_subject);
