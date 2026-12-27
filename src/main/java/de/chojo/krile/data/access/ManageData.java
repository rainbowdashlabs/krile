/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.sadu.mapper.wrapper.Row;
import de.chojo.sadu.postgresql.types.PostgreSqlTypes;
import org.intellij.lang.annotations.Language;
import org.jetbrains.annotations.Nullable;

import java.sql.SQLException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * Reads and changes what the web interface manages for one guild: the order of its repositories, the tags it uses most
 * and a search over its tags.
 *
 * <p>Where a tag name exists in several repositories of a guild, {@code /tag} serves the one of the repository with the
 * highest priority. A higher {@code guild_repository.priority} wins, so the repository at the top of the web list gets
 * the highest number.
 */
public class ManageData {
    /**
     * The most entries a tag search or the usage list returns.
     */
    public static final int MAX_ENTRIES = 50;

    /**
     * The repositories of a guild, the one with the highest priority first.
     *
     * @param guildId id of the guild
     * @return the repositories
     */
    public List<GuildRepositoryEntry> repositories(long guildId) {
        @Language("postgresql")
        var select = """
                SELECT r.id,
                       r.identifier,
                       rm.name,
                       gr.priority,
                       (SELECT count(*) FROM tag t WHERE t.repository_id = r.id)::INTEGER AS tags,
                       extract(EPOCH FROM d.checked)::BIGINT                              AS checked_epoch,
                       extract(EPOCH FROM d.updated)::BIGINT                              AS updated_epoch,
                       d.status
                FROM guild_repository gr
                         JOIN repository r ON r.id = gr.repository_id
                         LEFT JOIN repository_meta rm ON rm.repository_id = r.id
                         LEFT JOIN repository_data d ON d.repository_id = r.id
                WHERE gr.guild_id = ?
                ORDER BY gr.priority DESC, gr.repository_id""";
        return query(select)
                .single(call().bind(guildId))
                .map(row -> new GuildRepositoryEntry(
                        row.getInt("id"),
                        row.getString("identifier"),
                        row.getString("name"),
                        row.getInt("priority"),
                        row.getInt("tags"),
                        instant(row, "checked_epoch"),
                        instant(row, "updated_epoch"),
                        row.getString("status")))
                .all();
    }

    /**
     * Puts the repositories of a guild into an order. The list must hold every repository of the guild exactly once.
     *
     * @param guildId       id of the guild
     * @param repositoryIds ids of the repositories, the one with the highest priority first
     * @return false when the list does not match the repositories of the guild, which leaves the order as it was
     */
    public boolean order(long guildId, List<Integer> repositoryIds) {
        List<Integer> current =
                repositories(guildId).stream().map(GuildRepositoryEntry::id).toList();
        if (current.size() != repositoryIds.size() || !new HashSet<>(current).equals(new HashSet<>(repositoryIds))) {
            return false;
        }
        @Language("postgresql")
        var update = """
                UPDATE guild_repository gr
                SET priority = ordered.priority
                FROM (SELECT id, (? - position + 1)::INTEGER AS priority
                      FROM unnest(?::INTEGER[]) WITH ORDINALITY AS ordered(id, position)) ordered
                WHERE gr.guild_id = ?
                  AND gr.repository_id = ordered.id""";
        query(update)
                .single(call().bind(repositoryIds.size())
                        .bind(repositoryIds, PostgreSqlTypes.INTEGER)
                        .bind(guildId))
                .update();
        return true;
    }

    /**
     * The tags a guild uses most.
     *
     * @param guildId id of the guild
     * @param limit   the most tags to return, at most {@link #MAX_ENTRIES}
     * @return the tags with their views on the guild, the most viewed first
     */
    public List<UsedTag> usage(long guildId, int limit) {
        @Language("postgresql")
        var select = """
                SELECT r.identifier, t.tag_id, t.tag, s.views
                FROM tag_stat s
                         JOIN tag t ON t.id = s.tag_id
                         JOIN guild_repository gr ON gr.guild_id = s.guild_id AND gr.repository_id = t.repository_id
                         JOIN repository r ON r.id = t.repository_id
                WHERE s.guild_id = ?
                ORDER BY s.views DESC, lower(t.tag)
                LIMIT ?""";
        return query(select)
                .single(call().bind(guildId).bind(Math.min(limit, MAX_ENTRIES)))
                .map(row -> new UsedTag(
                        row.getString("identifier"),
                        row.getString("tag_id"),
                        row.getString("tag"),
                        row.getLong("views")))
                .all();
    }

    /**
     * Searches the tag names and aliases of a guild with the same rules as {@code /tag}: where a
     * name exists in several repositories, the one of the highest priority is served and the others are shadowed.
     *
     * @param guildId id of the guild
     * @param search  part of the name, matched literally
     * @param limit   the most names to return, at most {@link #MAX_ENTRIES}
     * @return the names, those served first, then by views on the guild
     */
    public List<GuildTag> tags(long guildId, String search, int limit) {
        @Language("postgresql")
        var select = """
                WITH names AS (SELECT rt.tag                                                                AS name,
                                      t.tag_id,
                                      t.tag,
                                      r.identifier,
                                      coalesce(s.views, 0)                                                  AS views,
                                      row_number() OVER (PARTITION BY rt.tag ORDER BY gr.priority DESC, gr.repository_id) = 1 AS served
                               FROM guild_repository gr
                                        JOIN repo_tags rt ON rt.repository_id = gr.repository_id
                                        JOIN tag t ON t.id = rt.id
                                        JOIN repository r ON r.id = gr.repository_id
                                        LEFT JOIN tag_stat s ON s.guild_id = gr.guild_id AND s.tag_id = t.id
                               WHERE gr.guild_id = ?
                                 AND rt.global_prio = 1)
                SELECT name, tag_id, tag, identifier, views, served
                FROM names
                WHERE name ILIKE ('%' || ? || '%')
                ORDER BY served DESC, views DESC, lower(name), identifier
                LIMIT ?""";
        return query(select)
                .single(call().bind(guildId)
                        .bind(BrowseData.escape(search.strip()))
                        .bind(Math.min(limit, MAX_ENTRIES)))
                .map(row -> new GuildTag(
                        row.getString("name"),
                        row.getString("identifier"),
                        row.getString("tag_id"),
                        row.getString("tag"),
                        row.getLong("views"),
                        row.getBoolean("served")))
                .all();
    }

    private static @Nullable Instant instant(Row row, String column) throws SQLException {
        Long epoch = row.getObject(column, Long.class);
        return epoch == null ? null : Instant.ofEpochSecond(epoch);
    }

    /**
     * A repository of a guild.
     *
     * @param id         id of the repository
     * @param identifier identifier of the repository
     * @param name       display name, null if the repository sets none
     * @param priority   priority on the guild; the highest serves a name first
     * @param tags       number of tags
     * @param checked    when Krile last looked for changes, null before the first import finished
     * @param updated    when its tags last changed, null before the first import finished
     * @param status     what went wrong at the last update, null when it went well
     */
    public record GuildRepositoryEntry(
            int id,
            String identifier,
            @Nullable String name,
            int priority,
            int tags,
            @Nullable Instant checked,
            @Nullable Instant updated,
            @Nullable String status) {}

    /**
     * A tag a guild used.
     *
     * @param identifier identifier of its repository
     * @param tagId      id of the tag within the repository
     * @param tag        name of the tag
     * @param views      views on the guild
     */
    public record UsedTag(String identifier, String tagId, String tag, long views) {}

    /**
     * A tag name or alias of a guild.
     *
     * @param name       the name, the tag's own or one of its aliases
     * @param identifier identifier of the repository of the tag
     * @param tagId      id of the tag within the repository
     * @param tag        name of the tag
     * @param views      views of the tag on the guild
     * @param served     whether {@code /tag} serves this tag for the name, false when a repository of higher priority
     *                   has the same name
     */
    public record GuildTag(String name, String identifier, String tagId, String tag, long views, boolean served) {}
}
