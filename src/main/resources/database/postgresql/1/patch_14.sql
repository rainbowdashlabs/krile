ALTER TABLE krile.repository
    ADD source TEXT NOT NULL DEFAULT 'GIT'
        CONSTRAINT repository_source_check CHECK (source IN ('GIT', 'KRILE'));

ALTER TABLE krile.repository
    ADD CONSTRAINT repository_krile_platform_check CHECK ((source = 'KRILE') = (platform = 'krile'));

ALTER TABLE krile.repository
    ADD CONSTRAINT repository_krile_namespace_check CHECK (source <> 'KRILE' OR name ~ '^[a-z0-9-]{3,32}$');

ALTER TABLE krile.repository
    ADD CONSTRAINT repository_krile_location_check CHECK (source <> 'KRILE' OR (path IS NULL AND directory IS NULL));

ALTER TABLE krile.repository_meta
    ADD visibility TEXT NOT NULL DEFAULT 'UNLISTED'
        CONSTRAINT repository_meta_visibility_check CHECK (visibility IN ('PUBLIC', 'UNLISTED', 'PRIVATE'));

UPDATE krile.repository_meta
SET visibility = 'PUBLIC'
WHERE public_repo;

ALTER TABLE krile.repository_meta
    DROP COLUMN public;

ALTER TABLE krile.repository_meta
    DROP COLUMN public_repo;

ALTER TABLE krile.repository_meta
    ADD public BOOLEAN GENERATED ALWAYS AS ( visibility = 'PUBLIC' AND description != '' AND language != '' ) STORED;

ALTER TABLE krile.author
    ADD user_id BIGINT;

ALTER TABLE krile.author
    ALTER COLUMN mail DROP NOT NULL;

ALTER TABLE krile.author
    ADD CONSTRAINT author_mail_or_user_check CHECK (mail IS NOT NULL OR user_id IS NOT NULL);

CREATE UNIQUE INDEX author_user_id_uindex
    ON krile.author (user_id)
    WHERE user_id IS NOT NULL;

CREATE TABLE krile.tag_revision (
    id            SERIAL
        CONSTRAINT tag_revision_pk
            PRIMARY KEY,
    tag_id        INTEGER
        CONSTRAINT tag_revision_tag_id_fk
            REFERENCES krile.tag (id)
            ON DELETE SET NULL,
    repository_id INTEGER   NOT NULL
        CONSTRAINT tag_revision_repository_id_fk
            REFERENCES krile.repository
            ON DELETE CASCADE,
    tag_key       TEXT      NOT NULL,
    revision      INTEGER   NOT NULL,
    snapshot      JSONB     NOT NULL,
    author_id     BIGINT    NOT NULL,
    created       TIMESTAMP NOT NULL DEFAULT (now() AT TIME ZONE 'UTC'),
    deleted       BOOLEAN   NOT NULL DEFAULT FALSE
);

CREATE UNIQUE INDEX tag_revision_repository_id_tag_key_revision_uindex
    ON krile.tag_revision (repository_id, tag_key, revision);

CREATE INDEX tag_revision_tag_id_index
    ON krile.tag_revision (tag_id);

CREATE OR REPLACE VIEW krile.repository_updates AS
with repository_ids
         AS (SELECT id, url, num
             FROM (SELECT id,
                          url,
                          row_number() over (PARTITION BY url ORDER BY path NULLS FIRST ) as num
                   FROM krile.repository
                   WHERE source = 'GIT') a
             where num = 1),
     last_updated as (SELECT url, min(checked) as checked
                      FROM krile.repository_data m
                               JOIN krile.repository r on r.id = m.repository_id
                      WHERE r.source = 'GIT'
                      GROUP BY url)
SELECT r.url,
       checked,
       EXISTS(SELECT 1
              FROM krile.repository_token t
                       JOIN krile.repository tr ON tr.id = t.repository_id
              WHERE tr.url = m.url) AS tokened
FROM last_updated m
         JOIN repository_ids r on r.url = m.url;
