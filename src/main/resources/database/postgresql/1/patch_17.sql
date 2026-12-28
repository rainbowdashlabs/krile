ALTER TABLE krile.tag_meta
    ADD images JSONB
        CONSTRAINT tag_meta_images_check
            CHECK (jsonb_typeof(images) = 'array'),
    ADD thumbnail TEXT;
