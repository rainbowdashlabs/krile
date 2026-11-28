CREATE TABLE krile.repository_token (
    repository_id INTEGER   NOT NULL
        CONSTRAINT repository_token_pk
            PRIMARY KEY
        CONSTRAINT repository_token_repository_id_fk
            REFERENCES krile.repository
            ON DELETE CASCADE,
    token_hash    BYTEA     NOT NULL,
    created       TIMESTAMP NOT NULL DEFAULT (now() AT TIME ZONE 'UTC')
);

CREATE OR REPLACE VIEW krile.repository_updates AS
with repository_ids
         AS (SELECT id, url, num
             FROM (SELECT id,
                          url,
                          row_number() over (PARTITION BY url ORDER BY path NULLS FIRST ) as num
                   FROM krile.repository) a
             where num = 1),
     last_updated as (SELECT url, min(checked) as checked
                      FROM krile.repository_data m
                               LEFT JOIN krile.repository r on r.id = m.repository_id
                      GROUP BY url)
SELECT r.url,
       checked,
       EXISTS(SELECT 1
              FROM krile.repository_token t
                       JOIN krile.repository tr ON tr.id = t.repository_id
              WHERE tr.url = m.url) AS tokened
FROM last_updated m
         LEFT JOIN repository_ids r on r.url = m.url;
