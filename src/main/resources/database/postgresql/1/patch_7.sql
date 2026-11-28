CREATE TABLE krile.repository_owner (
    repository_id INTEGER NOT NULL
        CONSTRAINT repository_owner_repository_id_fk
            REFERENCES krile.repository
            ON DELETE CASCADE,
    user_id       BIGINT  NOT NULL
);

CREATE UNIQUE INDEX repository_owner_repository_id_user_id_uindex
    ON krile.repository_owner (repository_id, user_id);

CREATE INDEX repository_owner_user_id_index
    ON krile.repository_owner (user_id);

ALTER TABLE krile.repository_meta
    ADD guild_id BIGINT;

ALTER TABLE krile.repository_meta
    ADD invite TEXT;
