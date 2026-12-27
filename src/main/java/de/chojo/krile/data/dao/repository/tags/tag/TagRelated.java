/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag;

import de.chojo.sadu.postgresql.types.PostgreSqlTypes;
import org.intellij.lang.annotations.Language;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * The tags listed as related to a tag, in the order of its meta.
 */
public class TagRelated {
    private final Meta meta;

    public TagRelated(Meta meta) {
        this.meta = meta;
    }

    /**
     * Replaces the related tags.
     *
     * @param ids database ids of the related tags, in order
     */
    public void replace(List<Integer> ids) {
        query("DELETE FROM tag_related WHERE tag_id = ?")
                .single(call().bind(meta.tag().id()))
                .delete();
        if (ids.isEmpty()) return;
        @Language("postgresql")
        var insert = """
                INSERT INTO tag_related(tag_id, related_id, position)
                SELECT ?, related.id, related.position
                FROM unnest(?::INTEGER[]) WITH ORDINALITY AS related(id, position)""";
        query(insert)
                .single(call().bind(meta.tag().id()).bind(ids, PostgreSqlTypes.INTEGER))
                .insert();
    }

    /**
     * The related tags.
     *
     * @return ids and name of each related tag, in order
     */
    public List<RelatedTag> all() {
        @Language("postgresql")
        var select = """
                SELECT t.id, t.tag_id, t.tag
                FROM tag_related r
                         JOIN tag t ON t.id = r.related_id
                WHERE r.tag_id = ?
                ORDER BY r.position""";
        return query(select)
                .single(call().bind(meta.tag().id()))
                .map(row -> new RelatedTag(row.getInt("id"), row.getString("tag_id"), row.getString("tag")))
                .all();
    }

    /**
     * A related tag.
     *
     * @param id    database id of the tag
     * @param tagId id of the tag within its repository
     * @param tag   name of the tag
     */
    public record RelatedTag(int id, String tagId, String tag) {}
}
