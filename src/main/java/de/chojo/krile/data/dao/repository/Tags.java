/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.data.access.AuthorData;
import de.chojo.krile.data.access.CategoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.tags.RelatedResolution;
import de.chojo.krile.data.dao.repository.tags.RelatedTagWarning;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.sadu.mapper.wrapper.Row;
import de.chojo.sadu.postgresql.types.PostgreSqlTypes;
import org.intellij.lang.annotations.Language;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

public class Tags {
    private final Repository repository;
    private final CategoryData categories;
    private final AuthorData authors;

    public Tags(Repository repository, CategoryData categories, AuthorData authors) {
        this.repository = repository;
        this.categories = categories;
        this.authors = authors;
    }

    /**
     * Retrieves all tags from the repository.
     *
     * @return A list of {@link Tag} objects representing the tags retrieved.
     */
    public List<Tag> all() {
        @Language("postgresql")
        var select = """
                SELECT repository_id, id, tag_id, tag, content FROM tag WHERE repository_id = ?""";
        return query(select)
                .single(call().bind(repository.id()))
                .map(this::buildTag)
                .all();
    }

    /**
     * The database ids of the tags of the repository, by their tag id, without loading the tags themselves.
     *
     * @return the ids
     */
    public Map<String, Integer> ids() {
        Map<String, Integer> ids = new HashMap<>();
        query("SELECT id, tag_id FROM tag WHERE repository_id = ?")
                .single(call().bind(repository.id()))
                .map(row -> Map.entry(row.getString("tag_id"), row.getInt("id")))
                .all()
                .forEach(entry -> ids.put(entry.getKey(), entry.getValue()));
        return ids;
    }

    /**
     * Updates the tags in the given repository.
     *
     * <p>
     * Related tags are written in a second pass, once every tag of the repository exists.
     *
     * @param repository the repository containing the tags to be updated
     * @return related tags that were left out because they do not resolve
     * @throws ImportException  if there is an error importing the tags
     * @throws ParsingException if there is an error parsing the tags
     */
    public List<RelatedTagWarning> update(RawRepository repository) throws ImportException, ParsingException {
        List<RawTag> tags = repository.tags();
        List<Tag> vanished = all();
        Map<RawTag, Tag> updated = new LinkedHashMap<>();

        for (RawTag raw : tags) {
            Optional<Tag> optTag = byRawTag(raw).or(() -> create(raw));
            if (optTag.isEmpty()) continue;
            Tag tag = optTag.get();
            tag.update(raw);
            updated.put(raw, tag);
            vanished.removeIf(t -> t.id() == tag.id());
        }

        vanished.forEach(Tag::delete);
        return updateRelated(updated);
    }

    private static List<RelatedTagWarning> updateRelated(Map<RawTag, Tag> tags) {
        Map<String, Integer> ids = new HashMap<>();
        tags.values().forEach(tag -> ids.put(tag.tagId(), tag.id()));
        List<RelatedTagWarning> warnings = new ArrayList<>();
        for (Map.Entry<RawTag, Tag> entry : tags.entrySet()) {
            RelatedResolution resolution = RelatedResolution.resolve(
                    entry.getValue().tagId(), entry.getKey().meta().related(), ids);
            entry.getValue().meta().related().replace(resolution.ids());
            warnings.addAll(resolution.warnings());
        }
        return warnings;
    }

    /**
     * Creates a new tag in the repository.
     *
     * @param tag the raw tag information
     * @return an Optional containing the created Tag entity, or empty if the creation was unsuccessful
     */
    public Optional<Tag> create(RawTag tag) {
        @Language("postgresql")
        var insert = """
                INSERT
                INTO
                    tag(repository_id, tag_id, tag, content)
                VALUES
                    (?, ?, ?, ?)
                ON CONFLICT(repository_id, tag_id)
                    DO UPDATE
                    SET
                        tag     = excluded.tag,
                        content = excluded.content
                RETURNING id,
                    tag_id,
                    tag,
                    content""";
        return query(insert)
                .single(call().bind(repository.id())
                        .bind(tag.meta().id())
                        .bind(tag.meta().tag())
                        .bind(tag.splitText(), PostgreSqlTypes.TEXT))
                .map(this::buildTag)
                .first();
    }

    /**
     * Retrieves a Tag object based on the given RawTag.
     *
     * @param tag The RawTag to search for.
     * @return An Optional containing the Tag object if found, otherwise an empty Optional.
     */
    public Optional<Tag> byRawTag(RawTag tag) {
        return byTagId(tag.meta().id());
    }

    /**
     * Retrieves a tag with the given tag id.
     *
     * @param tagId The tag id to search for.
     * @return Optional containing the tag with the given tag id if found, otherwise empty.
     */
    public Optional<Tag> byTagId(String tagId) {
        @Language("postgresql")
        var select = """
                SELECT repository_id, id, tag_id, tag, content
                FROM tag
                WHERE tag_id = ?
                  AND repository_id = ?""";
        return query(select)
                .single(call().bind(tagId).bind(repository.id()))
                .map(this::buildTag)
                .first();
    }

    /**
     * Counts the number of records in the 'tag' table with a specific repository ID.
     *
     * @return The count of records in the table, or 0 if no records are found.
     */
    public int count() {
        return query("SELECT count(1) FROM tag WHERE repository_id = ?")
                .single(call().bind(repository.id()))
                .map(row -> row.getInt("count"))
                .first()
                .orElse(0);
    }

    private Tag buildTag(Row row) throws SQLException {
        return Tag.build(row, repository, categories, authors);
    }
}
