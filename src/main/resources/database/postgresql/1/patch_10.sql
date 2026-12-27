CREATE TABLE krile.tag_related (
    tag_id     INTEGER NOT NULL
        CONSTRAINT tag_related_tag_id_fk
            REFERENCES krile.tag (id)
            ON DELETE CASCADE,
    related_id INTEGER NOT NULL
        CONSTRAINT tag_related_related_id_fk
            REFERENCES krile.tag (id)
            ON DELETE CASCADE,
    position   INTEGER NOT NULL
);

CREATE UNIQUE INDEX tag_related_tag_id_related_id_uindex
    ON krile.tag_related (tag_id, related_id);

CREATE INDEX tag_related_related_id_index
    ON krile.tag_related (related_id);
