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

/**
 * Lists repositories and tags for browsing. Each list is read with one query, categories and aliases included, so a
 * page does not load the metadata of every entry on its own.
 * <p>
 * Searches, suggestions and the featured lists only contain public repositories and their tags. The tags of one
 * repository are listed for any repository, because a repository opened directly shows its page whether it is public
 * or not; whether the caller may see a private one is decided by the routes before they ask.
 */
public class BrowseData {
    /**
     * The most entries one page holds.
     */
    public static final int MAX_PAGE_SIZE = 50;

    @Language("postgresql")
    private static final String REPOSITORY_COLUMNS = """
            r.id,
            r.identifier,
            rm.name,
            rm.description,
            rm.language,
            coalesce((SELECT array_agg(c.category ORDER BY c.category)
                      FROM repository_category rc
                               JOIN category c ON rc.category_id = c.id
                      WHERE rc.repository_id = r.id), '{}') AS categories,
            coalesce(s.tags, 0) AS tags,
            coalesce(s.views, 0) AS views,
            extract(EPOCH FROM d.updated)::BIGINT AS updated_epoch""";

    @Language("postgresql")
    private static final String REPOSITORY_SOURCE = """
            repository r
                     JOIN repository_meta rm ON r.id = rm.repository_id
                     LEFT JOIN repo_stats s ON r.id = s.id
                     LEFT JOIN repository_data d ON r.id = d.repository_id""";

    @Language("postgresql")
    private static final String TAG_COLUMNS = """
            t.id,
            t.tag_id,
            t.tag,
            r.id AS repository_id,
            r.identifier,
            rm.name AS repository_name,
            coalesce((SELECT array_agg(a.alias ORDER BY a.alias) FROM tag_alias a WHERE a.tag_id = t.id), '{}')
                AS aliases,
            coalesce((SELECT array_agg(c.category ORDER BY c.category)
                      FROM tag_category tc
                               JOIN category c ON tc.category_id = c.id
                      WHERE tc.tag_id = t.id), '{}') AS categories,
            coalesce((SELECT sum(st.views) FROM tag_stat st WHERE st.tag_id = t.id), 0) AS views""";

    @Language("postgresql")
    private static final String TAG_SOURCE = """
            tag t
                     JOIN repository r ON t.repository_id = r.id
                     LEFT JOIN repository_meta rm ON r.id = rm.repository_id""";

    /**
     * Searches public repositories, the most viewed first.
     *
     * @param search the filters
     * @param page   the page, counted from 0
     * @param size   the entries per page, at most {@link #MAX_PAGE_SIZE}
     * @return the page
     */
    public Page<RepositorySummary> repositories(RepositorySearch search, int page, int size) {
        int limit = Math.clamp(size, 1, MAX_PAGE_SIZE);
        @Language("postgresql")
        var select = """
                SELECT %s, count(*) OVER () AS total
                FROM %s
                WHERE rm.public
                  AND (?::INTEGER IS NULL OR EXISTS (SELECT 1
                                                     FROM repository_category rc
                                                     WHERE rc.repository_id = r.id AND rc.category_id = ?))
                  AND (?::TEXT IS NULL OR rm.name ILIKE ? OR r.repo ILIKE ? OR r.identifier ILIKE ?)
                  AND (?::TEXT IS NULL OR rm.language ILIKE ?)
                  AND (?::TEXT IS NULL OR r.platform ILIKE ?)
                  AND (?::TEXT IS NULL OR r.name ILIKE ?)
                ORDER BY views DESC, r.id
                LIMIT ? OFFSET ?""".formatted(REPOSITORY_COLUMNS, REPOSITORY_SOURCE);
        String name = contains(search.name());
        String language = exact(search.language());
        String platform = exact(search.platform());
        String user = exact(search.user());
        List<Counted<RepositorySummary>> rows = query(select)
                .single(call().bind(search.category())
                        .bind(search.category())
                        .bind(name)
                        .bind(name)
                        .bind(name)
                        .bind(name)
                        .bind(language)
                        .bind(language)
                        .bind(platform)
                        .bind(platform)
                        .bind(user)
                        .bind(user)
                        .bind(limit)
                        .bind(offset(page, limit)))
                .map(row -> new Counted<>(repository(row), row.getInt("total")))
                .all();
        return Page.of(rows, page, limit);
    }

    /**
     * One repository as it appears in a list, public or not.
     *
     * @param repositoryId id of the repository
     * @return the repository, or empty if it does not exist
     */
    public Optional<RepositorySummary> repository(int repositoryId) {
        @Language("postgresql")
        var select = """
                SELECT %s
                FROM %s
                WHERE r.id = ?""".formatted(REPOSITORY_COLUMNS, REPOSITORY_SOURCE);
        return query(select)
                .single(call().bind(repositoryId))
                .map(BrowseData::repository)
                .first();
    }

    /**
     * The public repositories with the most views.
     *
     * @param limit the most repositories returned
     * @return the repositories, the most viewed first
     */
    public List<RepositorySummary> popular(int limit) {
        @Language("postgresql")
        var select = """
                SELECT %s
                FROM %s
                WHERE rm.public
                ORDER BY views DESC, r.id
                LIMIT ?""".formatted(REPOSITORY_COLUMNS, REPOSITORY_SOURCE);
        return query(select)
                .single(call().bind(Math.clamp(limit, 1, MAX_PAGE_SIZE)))
                .map(BrowseData::repository)
                .all();
    }

    /**
     * Public repositories picked at random.
     *
     * @param limit the most repositories returned
     * @return the repositories
     */
    public List<RepositorySummary> random(int limit) {
        @Language("postgresql")
        var select = """
                SELECT %s
                FROM %s
                WHERE rm.public
                ORDER BY random()
                LIMIT ?""".formatted(REPOSITORY_COLUMNS, REPOSITORY_SOURCE);
        return query(select)
                .single(call().bind(Math.clamp(limit, 1, MAX_PAGE_SIZE)))
                .map(BrowseData::repository)
                .all();
    }

    /**
     * Searches the tags of public repositories, the most viewed first.
     *
     * @param search the filters
     * @param page   the page, counted from 0
     * @param size   the entries per page, at most {@link #MAX_PAGE_SIZE}
     * @return the page
     */
    public Page<TagSummary> tags(TagSearch search, int page, int size) {
        int limit = Math.clamp(size, 1, MAX_PAGE_SIZE);
        @Language("postgresql")
        var select = """
                SELECT %s, count(*) OVER () AS total
                FROM %s
                WHERE rm.public
                  AND (?::INTEGER IS NULL OR EXISTS (SELECT 1
                                                     FROM tag_category tc
                                                     WHERE tc.tag_id = t.id AND tc.category_id = ?))
                  AND (?::TEXT IS NULL OR t.tag ILIKE ? OR t.tag_id ILIKE ?
                      OR EXISTS (SELECT 1 FROM tag_alias a WHERE a.tag_id = t.id AND a.alias ILIKE ?))
                  AND (?::TEXT IS NULL OR rm.language ILIKE ?)
                ORDER BY views DESC, t.id
                LIMIT ? OFFSET ?""".formatted(TAG_COLUMNS, TAG_SOURCE);
        String name = contains(search.name());
        String language = exact(search.language());
        List<Counted<TagSummary>> rows = query(select)
                .single(call().bind(search.category())
                        .bind(search.category())
                        .bind(name)
                        .bind(name)
                        .bind(name)
                        .bind(name)
                        .bind(language)
                        .bind(language)
                        .bind(limit)
                        .bind(offset(page, limit)))
                .map(row -> new Counted<>(tag(row), row.getInt("total")))
                .all();
        return Page.of(rows, page, limit);
    }

    /**
     * The tags of one repository, in the order of their names.
     *
     * @param repositoryId id of the repository
     * @param search       part of a name, id or alias, or null for every tag
     * @return the tags
     */
    public List<TagSummary> repositoryTags(int repositoryId, @Nullable String search) {
        @Language("postgresql")
        var select = """
                SELECT %s
                FROM %s
                WHERE r.id = ?
                  AND (?::TEXT IS NULL OR t.tag ILIKE ? OR t.tag_id ILIKE ?
                      OR EXISTS (SELECT 1 FROM tag_alias a WHERE a.tag_id = t.id AND a.alias ILIKE ?))
                ORDER BY lower(t.tag), t.id""".formatted(TAG_COLUMNS, TAG_SOURCE);
        String name = contains(search);
        return query(select)
                .single(call().bind(repositoryId)
                        .bind(name)
                        .bind(name)
                        .bind(name)
                        .bind(name))
                .map(BrowseData::tag)
                .all();
    }

    /**
     * Suggests values for a filter of the search, from public repositories only.
     *
     * @param kind  the filter
     * @param value part of the value, empty for any
     * @return up to 25 values, in alphabetical order
     */
    public List<String> suggestions(Suggestion kind, String value) {
        @Language("postgresql")
        var select = switch (kind) {
            case REPOSITORY_CATEGORY -> """
                    SELECT DISTINCT c.category AS value
                    FROM repository_category rc
                             JOIN category c ON rc.category_id = c.id
                             JOIN repository_meta rm ON rc.repository_id = rm.repository_id
                    WHERE rm.public AND c.category ILIKE ?
                    ORDER BY value
                    LIMIT 25""";
            case TAG_CATEGORY -> """
                    SELECT DISTINCT c.category AS value
                    FROM tag_category tc
                             JOIN category c ON tc.category_id = c.id
                             JOIN tag t ON tc.tag_id = t.id
                             JOIN repository_meta rm ON t.repository_id = rm.repository_id
                    WHERE rm.public AND c.category ILIKE ?
                    ORDER BY value
                    LIMIT 25""";
            case LANGUAGE -> """
                    SELECT DISTINCT rm.language AS value
                    FROM repository_meta rm
                    WHERE rm.public AND rm.language ILIKE ?
                    ORDER BY value
                    LIMIT 25""";
            case PLATFORM -> """
                    SELECT DISTINCT r.platform AS value
                    FROM repository r
                             JOIN repository_meta rm ON r.id = rm.repository_id
                    WHERE rm.public AND r.platform ILIKE ?
                    ORDER BY value
                    LIMIT 25""";
            case USER -> """
                    SELECT DISTINCT r.name AS value
                    FROM repository r
                             JOIN repository_meta rm ON r.id = rm.repository_id
                    WHERE rm.public AND r.name ILIKE ?
                    ORDER BY value
                    LIMIT 25""";
        };
        String pattern = value.isBlank() ? "%" : contains(value);
        return query(select)
                .single(call().bind(pattern))
                .map(row -> row.getString("value"))
                .all();
    }

    /**
     * The views of a tag across all guilds.
     *
     * @param tagId id of the tag
     * @return the views
     */
    public long tagViews(int tagId) {
        return query("SELECT coalesce(sum(views), 0) AS views FROM tag_stat WHERE tag_id = ?")
                .single(call().bind(tagId))
                .map(row -> row.getLong("views"))
                .first()
                .orElse(0L);
    }

    /**
     * The views of the tags of a repository across all guilds.
     *
     * @param repositoryId id of the repository
     * @return the views
     */
    public long repositoryViews(int repositoryId) {
        return query("SELECT views FROM repo_stats WHERE id = ?")
                .single(call().bind(repositoryId))
                .map(row -> row.getLong("views"))
                .first()
                .orElse(0L);
    }

    private static RepositorySummary repository(Row row) throws SQLException {
        return new RepositorySummary(
                row.getInt("id"),
                row.getString("identifier"),
                row.getString("name"),
                row.getString("description"),
                row.getString("language"),
                row.getList("categories"),
                row.getInt("tags"),
                row.getLong("views"),
                updated(row));
    }

    private static @Nullable Instant updated(Row row) throws SQLException {
        Long epoch = row.getObject("updated_epoch", Long.class);
        return epoch == null ? null : Instant.ofEpochSecond(epoch);
    }

    private static TagSummary tag(Row row) throws SQLException {
        return new TagSummary(
                row.getInt("id"),
                row.getString("tag_id"),
                row.getString("tag"),
                row.getInt("repository_id"),
                row.getString("identifier"),
                row.getString("repository_name"),
                row.getList("aliases"),
                row.getList("categories"),
                row.getLong("views"));
    }

    static @Nullable String contains(@Nullable String value) {
        if (value == null || value.isBlank()) return null;
        return "%" + escape(value.strip()) + "%";
    }

    private static @Nullable String exact(@Nullable String value) {
        if (value == null || value.isBlank()) return null;
        return escape(value.strip());
    }

    /**
     * Escapes the wildcards of {@code LIKE}, so a value matches literally.
     *
     * @param value the value
     * @return the value with {@code \}, {@code %} and {@code _} escaped
     */
    static String escape(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    static int offset(int page, int size) {
        return Math.max(page, 0) * size;
    }

    /**
     * The filters of a repository search; a null or blank filter matches every repository.
     *
     * @param category id of a category
     * @param name     part of the name, repository name or identifier
     * @param language the language
     * @param platform the platform
     * @param user     the user or organisation owning the repository on its platform
     */
    public record RepositorySearch(
            @Nullable Integer category,
            @Nullable String name,
            @Nullable String language,
            @Nullable String platform,
            @Nullable String user) {}

    /**
     * The filters of a tag search; a null or blank filter matches every tag.
     *
     * @param category id of a category
     * @param name     part of the name, id or an alias
     * @param language the language of the repository
     */
    public record TagSearch(
            @Nullable Integer category,
            @Nullable String name,
            @Nullable String language) {}

    /**
     * A filter of the search that values can be suggested for.
     */
    public enum Suggestion {
        REPOSITORY_CATEGORY,
        TAG_CATEGORY,
        LANGUAGE,
        PLATFORM,
        USER
    }

    /**
     * A repository in a list.
     *
     * @param id          id of the repository
     * @param identifier  identifier of the repository
     * @param name        display name, null if the repository sets none
     * @param description description, null if the repository sets none
     * @param language    language, null if the repository sets none
     * @param categories  names of the categories
     * @param tags        number of tags
     * @param views       views of its tags across all guilds
     * @param updated     when its tags last changed, null before the first import finished
     */
    public record RepositorySummary(
            int id,
            String identifier,
            @Nullable String name,
            @Nullable String description,
            @Nullable String language,
            List<String> categories,
            int tags,
            long views,
            @Nullable Instant updated) {}

    /**
     * A tag in a list.
     *
     * @param id             id of the tag
     * @param tagId          id of the tag within its repository
     * @param tag            name of the tag
     * @param repositoryId   id of its repository
     * @param identifier     identifier of its repository
     * @param repositoryName display name of its repository, null if the repository sets none
     * @param aliases        aliases of the tag
     * @param categories     names of the categories
     * @param views          views across all guilds
     */
    public record TagSummary(
            int id,
            String tagId,
            String tag,
            int repositoryId,
            String identifier,
            @Nullable String repositoryName,
            List<String> aliases,
            List<String> categories,
            long views) {}

    /**
     * One page of a list.
     *
     * @param entries the entries of the page
     * @param page    the page, counted from 0
     * @param size    the entries per page
     * @param total   the entries of all pages; 0 for a page past the last one
     * @param <T>     the type of the entries
     */
    public record Page<T>(List<T> entries, int page, int size, int total) {
        static <T> Page<T> of(List<Counted<T>> rows, int page, int size) {
            int total = rows.isEmpty() ? 0 : rows.getFirst().total();
            return new Page<>(rows.stream().map(Counted::value).toList(), Math.max(page, 0), size, total);
        }
    }

    record Counted<T>(T value, int total) {}
}
