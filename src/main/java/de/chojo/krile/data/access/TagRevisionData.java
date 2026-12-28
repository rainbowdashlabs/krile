/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.sadu.mapper.wrapper.Row;
import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static de.chojo.sadu.queries.converter.StandardValueConverter.INSTANT_TIMESTAMP;

/**
 * The revisions of tags on Krile. A tag is addressed by its repository and its id ({@code tag_key}), so its revisions
 * outlive the tag and a deleted tag can be restored.
 */
public class TagRevisionData {
    @Language("postgresql")
    private static final String ENTRY = """
            SELECT r.revision, r.author_id, a.name AS author_name, r.created, r.deleted
            FROM tag_revision r
                LEFT JOIN author a ON a.user_id = r.author_id
            WHERE r.repository_id = ? AND r.tag_key = ?""";

    /**
     * Holds the revisions of a tag for the rest of the transaction, so concurrent saves of it take turns.
     *
     * @param repositoryId the repository
     * @param tagKey       the id of the tag
     */
    public void lock(int repositoryId, String tagKey) {
        query("SELECT 1 FROM pg_advisory_xact_lock(?, hashtext(?))")
                .single(call().bind(repositoryId).bind(tagKey))
                .map(row -> row.getInt(1))
                .first();
    }

    /**
     * The latest revision of a tag.
     *
     * @param repositoryId the repository
     * @param tagKey       the id of the tag
     * @return the revision, or empty if the tag never had one
     */
    public Optional<Revision> latest(int repositoryId, String tagKey) {
        return query(ENTRY + " ORDER BY r.revision DESC LIMIT 1")
                .single(call().bind(repositoryId).bind(tagKey))
                .map(TagRevisionData::revision)
                .first();
    }

    /**
     * Every revision of a tag, the latest first.
     *
     * @param repositoryId the repository
     * @param tagKey       the id of the tag
     * @return the revisions
     */
    public List<Revision> all(int repositoryId, String tagKey) {
        return query(ENTRY + " ORDER BY r.revision DESC")
                .single(call().bind(repositoryId).bind(tagKey))
                .map(TagRevisionData::revision)
                .all();
    }

    /**
     * The latest revision of every tag a repository ever had, deleted ones included, by the id of the tag.
     *
     * @param repositoryId the repository
     * @return the latest revisions
     */
    public List<Head> heads(int repositoryId) {
        @Language("postgresql")
        var select = """
                SELECT DISTINCT ON (tag_key)
                    tag_key, revision, created, deleted, snapshot ->> 'name' AS name, snapshot ->> 'type' AS type
                FROM tag_revision
                WHERE repository_id = ?
                ORDER BY tag_key, revision DESC""";
        return query(select)
                .single(call().bind(repositoryId))
                .map(row -> new Head(
                        row.getString("tag_key"),
                        row.getString("name"),
                        row.getString("type"),
                        row.getInt("revision"),
                        row.get("created", INSTANT_TIMESTAMP),
                        row.getBoolean("deleted")))
                .all();
    }

    /**
     * The snapshot of one revision.
     *
     * @param repositoryId the repository
     * @param tagKey       the id of the tag
     * @param revision     the number of the revision
     * @return the JSON of the snapshot, or empty if the tag has no such revision
     */
    public Optional<String> snapshot(int repositoryId, String tagKey, int revision) {
        @Language("postgresql")
        var select = """
                SELECT snapshot::TEXT AS snapshot FROM tag_revision
                WHERE repository_id = ? AND tag_key = ? AND revision = ?""";
        return query(select)
                .single(call().bind(repositoryId).bind(tagKey).bind(revision))
                .map(row -> row.getString("snapshot"))
                .first();
    }

    /**
     * Stores a revision.
     *
     * @param repositoryId the repository
     * @param tagId        the stored tag, or null if the revision deletes it
     * @param tagKey       the id of the tag
     * @param revision     the number of the revision
     * @param snapshot     the JSON of the tag at this revision
     * @param authorId     the id of the user who saved it
     * @param deleted      whether the revision deletes the tag
     */
    public void add(
            int repositoryId,
            @Nullable Integer tagId,
            String tagKey,
            int revision,
            String snapshot,
            long authorId,
            boolean deleted) {
        @Language("postgresql")
        var insert = """
                INSERT INTO tag_revision(tag_id, repository_id, tag_key, revision, snapshot, author_id, deleted)
                VALUES (?, ?, ?, ?, ?::JSONB, ?, ?)""";
        query(insert)
                .single(call().bind(tagId)
                        .bind(repositoryId)
                        .bind(tagKey)
                        .bind(revision)
                        .bind(snapshot)
                        .bind(authorId)
                        .bind(deleted))
                .insert();
    }

    private static Revision revision(Row row) throws SQLException {
        return new Revision(
                row.getInt("revision"),
                row.getLong("author_id"),
                row.getString("author_name"),
                row.get("created", INSTANT_TIMESTAMP),
                row.getBoolean("deleted"));
    }

    /**
     * A revision of a tag.
     *
     * @param revision   the number, counting from 1 per tag
     * @param authorId   the id of the user who saved it
     * @param authorName the name of that user at their last save, or null if unknown
     * @param created    when it was saved
     * @param deleted    whether it deletes the tag
     */
    public record Revision(
            int revision, long authorId, @Nullable String authorName, Instant created, boolean deleted) {}

    /**
     * The latest revision of a tag, with the name and type of its snapshot.
     *
     * @param tagKey   the id of the tag
     * @param name     the name of the tag
     * @param type     the type of the tag
     * @param revision the number of the revision
     * @param created  when it was saved
     * @param deleted  whether it deletes the tag
     */
    public record Head(String tagKey, String name, String type, int revision, Instant created, boolean deleted) {}
}
