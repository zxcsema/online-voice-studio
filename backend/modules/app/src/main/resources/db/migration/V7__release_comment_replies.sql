ALTER TABLE release_comments
    ADD COLUMN parent_id uuid,
    ADD CONSTRAINT release_comments_release_id_id_key UNIQUE (release_id, id),
    ADD CONSTRAINT release_comments_parent_not_self CHECK (parent_id <> id),
    ADD CONSTRAINT release_comments_parent_fkey
        FOREIGN KEY (release_id, parent_id) REFERENCES release_comments (release_id, id);
