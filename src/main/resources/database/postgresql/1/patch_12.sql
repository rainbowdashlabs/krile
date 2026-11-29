CREATE TABLE krile.guild_tag_command (
    guild_id BIGINT  NOT NULL,
    tag_id   INTEGER NOT NULL
        CONSTRAINT guild_tag_command_tag_id_fk
            REFERENCES krile.tag (id)
            ON DELETE CASCADE,
    name     TEXT    NOT NULL
);

CREATE UNIQUE INDEX guild_tag_command_guild_id_name_uindex
    ON krile.guild_tag_command (guild_id, name);
