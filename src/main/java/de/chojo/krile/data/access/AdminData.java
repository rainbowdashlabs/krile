/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.access.BrowseData.Counted;
import de.chojo.krile.data.access.BrowseData.Page;
import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

import static de.chojo.krile.data.access.BrowseData.MAX_PAGE_SIZE;
import static de.chojo.krile.data.access.BrowseData.contains;
import static de.chojo.krile.data.access.BrowseData.offset;
import static de.chojo.krile.data.access.ManageData.instant;
import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * Every repository of the instance and its totals, for the bot owners.
 */
public class AdminData {
    /**
     * Every repository, listed or not, failing ones first, then the most used.
     *
     * @param search part of the identifier or name, or null for all
     * @param page   the page, counted from 0
     * @param size   the entries per page, at most {@link BrowseData#MAX_PAGE_SIZE}
     * @return the page
     */
    public Page<AdminRepositoryEntry> repositories(@Nullable String search, int page, int size) {
        int limit = Math.clamp(size, 1, MAX_PAGE_SIZE);
        @Language("postgresql")
        var select = """
                WITH entries AS (SELECT r.id,
                                        r.identifier,
                                        rm.name,
                                        coalesce(rm.public, FALSE)                                           AS listed,
                                        extract(EPOCH FROM d.checked)::BIGINT                                AS checked_epoch,
                                        extract(EPOCH FROM d.updated)::BIGINT                                AS updated_epoch,
                                        d.status,
                                        (SELECT count(*) FROM guild_repository gr WHERE gr.repository_id = r.id)::INTEGER AS guilds,
                                        coalesce(s.tags, 0)::INTEGER AS tags,
                                        coalesce(s.views, 0)::BIGINT AS views
                                 FROM repository r
                                          LEFT JOIN repository_meta rm ON rm.repository_id = r.id
                                          LEFT JOIN repository_data d ON d.repository_id = r.id
                                          LEFT JOIN repo_stats s ON s.id = r.id
                                 WHERE ?::TEXT IS NULL OR r.identifier ILIKE ? OR rm.name ILIKE ?)
                SELECT *, count(*) OVER () AS total
                FROM entries
                ORDER BY status IS NULL, guilds DESC, views DESC, lower(identifier), id
                LIMIT ? OFFSET ?""";
        String name = contains(search);
        List<Counted<AdminRepositoryEntry>> rows = query(select)
                .single(call().bind(name).bind(name).bind(name).bind(limit).bind(offset(page, limit)))
                .map(row -> new Counted<>(
                        new AdminRepositoryEntry(
                                row.getInt("id"),
                                row.getString("identifier"),
                                row.getString("name"),
                                row.getBoolean("listed"),
                                instant(row, "checked_epoch"),
                                instant(row, "updated_epoch"),
                                row.getString("status"),
                                row.getInt("guilds"),
                                row.getInt("tags"),
                                row.getLong("views")),
                        row.getInt("total")))
                .all();
        return Page.of(rows, page, limit);
    }

    /**
     * The totals of the instance.
     *
     * @return how many repositories there are and how many of them fail to update
     */
    public RepositoryTotals totals() {
        @Language("postgresql")
        var select = """
                SELECT count(*)::INTEGER                                 AS repositories,
                       count(*) FILTER (WHERE d.status IS NOT NULL)::INTEGER AS failing
                FROM repository r
                         LEFT JOIN repository_data d ON d.repository_id = r.id""";
        return query(select)
                .single()
                .map(row -> new RepositoryTotals(row.getInt("repositories"), row.getInt("failing")))
                .first()
                .orElse(new RepositoryTotals(0, 0));
    }

    /**
     * A repository as the bot owners see it.
     *
     * @param id         id of the repository
     * @param identifier identifier of the repository
     * @param name       display name from its meta, if it has one
     * @param listed     whether public searches list it
     * @param checked    when Krile last checked it for changes
     * @param updated    when Krile last took over a change
     * @param status     why the last update failed, null when it worked
     * @param guilds     how many guilds use it
     * @param tags       how many tags it holds
     * @param views      views of its tags on all guilds
     */
    public record AdminRepositoryEntry(
            int id,
            String identifier,
            @Nullable String name,
            boolean listed,
            @Nullable Instant checked,
            @Nullable Instant updated,
            @Nullable String status,
            int guilds,
            int tags,
            long views) {}

    /**
     * How many repositories the instance holds.
     *
     * @param repositories all repositories
     * @param failing      those whose last update failed
     */
    public record RepositoryTotals(int repositories, int failing) {}
}
