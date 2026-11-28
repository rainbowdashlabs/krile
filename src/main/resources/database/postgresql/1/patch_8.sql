CREATE TABLE krile.guild_settings (
    guild_id       BIGINT NOT NULL
        CONSTRAINT guild_settings_pk
            PRIMARY KEY,
    report_channel BIGINT
);
