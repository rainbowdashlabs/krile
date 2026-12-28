CREATE TABLE krile.tag_variant (
    tag_id   INTEGER NOT NULL
        CONSTRAINT tag_variant_tag_id_fk
            REFERENCES krile.tag (id)
            ON DELETE CASCADE,
    position INTEGER NOT NULL,
    name     TEXT    NOT NULL,
    content  TEXT    NOT NULL,
    CONSTRAINT tag_variant_pk
        PRIMARY KEY (tag_id, position)
);

ALTER TABLE krile.tag_meta
    ADD default_variant TEXT;
