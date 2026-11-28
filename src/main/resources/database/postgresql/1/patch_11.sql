UPDATE krile.tag_meta tm
SET file_name = trim(BOTH '/' FROM r.directory) || '/' || tm.file_name
FROM krile.tag t
         JOIN krile.repository r ON r.id = t.repository_id
WHERE tm.tag_id = t.id
  AND trim(BOTH '/' FROM coalesce(r.directory, '')) NOT IN ('', '.');
