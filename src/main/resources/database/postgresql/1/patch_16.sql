ALTER TABLE krile.tag_meta
    ADD layout TEXT DEFAULT 'PLAIN' NOT NULL
        CONSTRAINT tag_meta_layout_check
            CHECK (layout IN ('PLAIN', 'CARD')),
    ADD accent INTEGER
        CONSTRAINT tag_meta_accent_check
            CHECK (accent BETWEEN 0 AND 16777215);
