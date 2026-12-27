CREATE TABLE krile.web_session (
    token_hash    BYTEA     NOT NULL
        CONSTRAINT web_session_pk
            PRIMARY KEY,
    user_id       BIGINT    NOT NULL,
    access_token  TEXT      NOT NULL,
    refresh_token TEXT      NOT NULL,
    scopes        TEXT      NOT NULL,
    expires       TIMESTAMP NOT NULL,
    created       TIMESTAMP NOT NULL DEFAULT (now() AT TIME ZONE 'UTC'),
    last_seen     TIMESTAMP NOT NULL DEFAULT (now() AT TIME ZONE 'UTC')
);

CREATE INDEX web_session_user_id_index
    ON krile.web_session (user_id);

CREATE INDEX web_session_last_seen_index
    ON krile.web_session (last_seen);
