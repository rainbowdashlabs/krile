ALTER TABLE krile.tag_meta
    ADD layout TEXT DEFAULT 'PLAIN' NOT NULL
        CONSTRAINT tag_meta_layout_check
            CHECK (layout IN ('PLAIN', 'CARD')),
    ADD accent INTEGER
        CONSTRAINT tag_meta_accent_check
            CHECK (accent BETWEEN 0 AND 16777215),
    ADD images JSONB
        CONSTRAINT tag_meta_images_check
            CHECK (jsonb_typeof(images) = 'array'),
    ADD thumbnail TEXT,
    ADD steps BOOLEAN NOT NULL DEFAULT FALSE,
    ADD default_variant TEXT;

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
