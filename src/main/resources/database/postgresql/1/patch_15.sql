CREATE TABLE krile.tag_proposal (
    id             SERIAL
        CONSTRAINT tag_proposal_pk
            PRIMARY KEY,
    repository_id  INTEGER   NOT NULL
        CONSTRAINT tag_proposal_repository_id_fk
            REFERENCES krile.repository
            ON DELETE CASCADE,
    tag_key        TEXT      NOT NULL,
    base_revision  INTEGER,
    kind           TEXT      NOT NULL
        CONSTRAINT tag_proposal_kind_check
            CHECK (kind IN ('CREATE', 'UPDATE', 'DELETE')),
    snapshot       JSONB,
    message        TEXT,
    author_id      BIGINT    NOT NULL,
    status         TEXT      NOT NULL DEFAULT 'OPEN'
        CONSTRAINT tag_proposal_status_check
            CHECK (status IN ('OPEN', 'ACCEPTED', 'REJECTED', 'WITHDRAWN')),
    reviewer_id    BIGINT,
    review_message TEXT,
    created        TIMESTAMP NOT NULL DEFAULT (now() AT TIME ZONE 'UTC'),
    closed         TIMESTAMP,
    CONSTRAINT tag_proposal_snapshot_check
        CHECK ((kind = 'DELETE') = (snapshot IS NULL)),
    CONSTRAINT tag_proposal_base_revision_check
        CHECK ((kind = 'CREATE') = (base_revision IS NULL)),
    CONSTRAINT tag_proposal_closed_check
        CHECK ((status = 'OPEN') = (closed IS NULL))
);

CREATE INDEX tag_proposal_repository_id_status_index
    ON krile.tag_proposal (repository_id, status);

CREATE INDEX tag_proposal_author_id_index
    ON krile.tag_proposal (author_id);
