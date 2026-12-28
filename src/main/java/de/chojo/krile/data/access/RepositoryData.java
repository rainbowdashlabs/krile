/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.repository.tags.RelatedTagWarning;
import de.chojo.krile.data.util.CompletedCategory;
import de.chojo.krile.data.util.CompletedRepository;
import de.chojo.krile.data.util.RepositoryFilter;
import de.chojo.krile.tagimport.ImportStep;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.repo.RemoteRepository;
import de.chojo.krile.tagimport.repo.RepoConfig;
import de.chojo.krile.util.Tokens;
import de.chojo.logutil.marker.LogNotify;
import de.chojo.sadu.mapper.wrapper.Row;
import org.intellij.lang.annotations.Language;
import org.slf4j.Logger;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.slf4j.LoggerFactory.getLogger;

public class RepositoryData {
    private static final Logger log = getLogger(RepositoryData.class);
    private final Configuration configuration;
    private final CategoryData categories;
    private final AuthorData authors;

    public RepositoryData(Configuration configuration, CategoryData categories, AuthorData authors) {
        this.configuration = configuration;
        this.categories = categories;
        this.authors = authors;
    }

    /**
     * Retrieves a repository by its identifier.
     *
     * @param identifier The identifier of the repository.
     * @return Optional containing a repository if found, or an empty Optional if not found.
     */
    public Optional<Repository> byIdentifier(String identifier) {
        @Language("postgresql")
        var query = """
                SELECT id, url, identifier, directory, source FROM repository WHERE identifier = ?""";
        return query(query)
                .single(call().bind(identifier))
                .map(this::buildRepository)
                .first();
    }

    /**
     * Retrieves a repository by its ID.
     *
     * @param id The ID of the repository to retrieve.
     * @return An Optional containing the repository if found, or an empty Optional if not found.
     */
    public Optional<Repository> byId(int id) {
        @Language("postgresql")
        var query = """
                SELECT id, url, identifier, directory, source FROM repository WHERE id = ?""";
        return query(query).single(call().bind(id)).map(this::buildRepository).first();
    }

    /**
     * Checks the API token of a repository without loading the repository.
     *
     * @param id    id of the repository
     * @param token the presented token
     * @return true when the repository has a token and it is this one
     */
    public boolean tokenMatches(int id, String token) {
        return query("SELECT token_hash FROM repository_token WHERE repository_id = ?")
                .single(call().bind(id))
                .map(row -> row.getBytes("token_hash"))
                .first()
                .map(hash -> Tokens.matches(token, hash))
                .orElse(false);
    }

    /**
     * Completes the repositories a user may manage, by identifier.
     *
     * @param userId id of the user
     * @param all    whether the user may manage every repository, as bot owners do
     * @param value  part of the identifier
     * @return at most 25 matching repositories
     */
    public List<CompletedRepository> completeManaged(long userId, boolean all, String value) {
        @Language("postgresql")
        var select = """
                SELECT id, identifier
                FROM repository r
                WHERE (? OR EXISTS(SELECT 1 FROM repository_owner o WHERE o.repository_id = r.id AND o.user_id = ?))
                  AND identifier ILIKE '%%' || ? || '%%'
                ORDER BY identifier
                LIMIT 25""";
        return query(select)
                .single(call().bind(all).bind(userId).bind(value))
                .map(row -> new CompletedRepository(row.getInt("id"), row.getString("identifier")))
                .all();
    }

    /**
     * Retrieves a repository by its URL.
     *
     * @param url The URL of the repository.
     * @return An {@link Optional} containing the repository matching the specified URL,
     * or an empty {@link Optional} if no match was found.
     */
    public List<Repository> byUrl(String url) {
        @Language("postgresql")
        var query = """
                SELECT id, url, identifier, directory, source FROM repository WHERE url = ?""";
        return query(query).single(call().bind(url)).map(this::buildRepository).all();
    }

    /**
     * Finds a repository by its identifier.
     *
     * @param identifier The identifier of the repository.
     * @return An Optional containing the matching Repository, or an empty Optional if no repository is found.
     */
    public Optional<Repository> byIdentifier(Identifier identifier) {
        @Language("postgresql")
        var query = """
                SELECT id, url, identifier, directory, source FROM repository WHERE identifier = ?""";
        return query(query)
                .single(call().bind(identifier.toString()))
                .map(this::buildRepository)
                .first();
    }

    /**
     * Retrieves an existing repository by its identifier or creates a new one if it doesn't exist.
     *
     * @param identifier The identifier of the repository.
     * @param progress   receives each step the import reaches
     * @return An Optional containing the retrieved or created repository. When another import created it meanwhile,
     *     that repository is updated and returned.
     * @throws ImportException  If an error occurs during the import process.
     * @throws ParsingException If an error occurs during the parsing process.
     */
    public Optional<Repository> getOrCreateByIdentifier(Identifier identifier, Consumer<ImportStep> progress)
            throws ImportException, ParsingException {
        Optional<Repository> repository = byIdentifier(identifier);
        if (repository.isPresent()) return repository;
        log.info("Starting integration process for {}", identifier);
        progress.accept(ImportStep.CLONING);
        RemoteRepository rawRepository = RawRepository.remote(configuration, identifier);
        try {
            log.info("Cloned repository");
            progress.accept(ImportStep.PARSING);
            log.info("Creating database entry");
            Optional<Repository> repo = create(rawRepository).or(() -> byIdentifier(identifier));
            if (repo.isEmpty()) return repo;
            log.info("Inserting data");
            List<RelatedTagWarning> warnings = repo.get().update(rawRepository);
            if (!warnings.isEmpty()) log.info("Left out related tags of {}: {}", identifier, warnings);
            log.info("Integration done.");
            return repo;
        } finally {
            try {
                rawRepository.close();
            } catch (IOException e) {
                log.error(LogNotify.NOTIFY_ADMIN, "Could not remove the clone of {}", identifier, e);
            }
        }
    }

    /**
     * Create a new {@link Repository} with the given {@link RawRepository}.
     *
     * @param repository the {@link RawRepository} object to create the repository from
     * @return an {@link Optional} containing the created {@link Repository} if successful, empty otherwise
     * @throws ParsingException if there is an error parsing the repository data
     */
    public Optional<Repository> create(RawRepository repository) throws ParsingException {
        Identifier id = repository.identifier();
        RepoConfig conf = repository.configuration();
        @Language("postgresql")
        var query = """
                INSERT INTO repository(url, platform, name, repo, path, directory) VALUES(?, ?, ?, ?, ?, ?)
                    ON CONFLICT(platform, name, repo, coalesce(path, ''))
                    DO NOTHING
                RETURNING id, url, identifier, directory, source;
                """;
        return query(query)
                .single(call().bind(repository.url())
                        .bind(id.platform())
                        .bind(id.user())
                        .bind(id.repo())
                        .bind(id.path())
                        .bind(conf.directory()))
                .map(this::buildRepository)
                .first();
    }

    /**
     * Holds the namespace for the rest of the transaction, so the namespace is checked and claimed by one creation at
     * a time.
     *
     * @param namespace the namespace
     * @param userId    the user who wants to create a repository in it
     * @return whether the user may create a repository in the namespace
     */
    public boolean claimNamespace(String namespace, long userId) {
        query("SELECT 1 FROM pg_advisory_xact_lock(hashtext('krile-namespace:' || ?))")
                .single(call().bind(namespace))
                .map(row -> row.getInt(1))
                .first();
        @Language("postgresql")
        var select = """
                SELECT
                    NOT exists(SELECT 1 FROM repository WHERE source = 'KRILE' AND name = ?)
                        OR exists(SELECT 1
                                  FROM repository r
                                      JOIN repository_owner o ON o.repository_id = r.id
                                  WHERE r.source = 'KRILE' AND r.name = ? AND o.user_id = ?) AS allowed""";
        return query(select)
                .single(call().bind(namespace).bind(namespace).bind(userId))
                .map(row -> row.getBoolean("allowed"))
                .first()
                .orElse(false);
    }

    /**
     * Creates a repository that lives on Krile, without its settings.
     *
     * @param namespace the namespace
     * @param name      the name within the namespace
     * @param url       the address of its page in the web interface
     * @return the repository, or empty if the namespace already holds one with this name
     */
    public Optional<Repository> createKrile(String namespace, String name, String url) {
        @Language("postgresql")
        var query = """
                INSERT INTO repository(url, platform, name, repo, source) VALUES(?, ?, ?, ?, 'KRILE')
                    ON CONFLICT(platform, name, repo, coalesce(path, ''))
                    DO NOTHING
                RETURNING id, url, identifier, directory, source;
                """;
        return query(query)
                .single(call().bind(url)
                        .bind(Source.KRILE_PLATFORM)
                        .bind(namespace)
                        .bind(name))
                .map(this::buildRepository)
                .first();
    }

    /**
     * Completes the name based on the given value.
     *
     * @param value the value to be completed
     * @return a list of strings containing the completed names
     */
    public List<String> completeUser(String value) {
        return completeBase("name", value);
    }

    /**
     * Completes the repository based on the given value.
     *
     * @param value the value to complete the repository with
     * @return a list of strings representing completed repositories
     */
    public List<String> completeRepository(String value) {
        return completeBase("repo", value);
    }

    /**
     * Completes the given path based on the provided value.
     *
     * @param value the value to be used for completion
     * @return a list of completed paths
     */
    public List<String> completePath(String value) {
        return completeBase("path", value);
    }

    /**
     * Completes the given identifier based on the provided value.
     *
     * @param value the value to be used for completion
     * @return a list of completed identifiers
     */
    public List<String> completeIdentifier(String value) {
        return completeBase("identifier", value);
    }

    /**
     * Completes the given value by searching for language values in the repository meta.
     *
     * @param value The value to complete.
     * @return A list of completed language values.
     */
    public List<String> completeLanguage(String value) {
        return completeMeta("language", value);
    }

    /**
     * Retrieves a list of least recently updated repositories.
     *
     * @param check The number of minutes to check against the "checked" timestamp. Only repositories that have not been
     *              updated in the last "check" number of minutes will be included in the result.
     * @param limit The maximum number of repositories to be returned.
     * @param withTokens Whether URLs with an API token are included. They are left out while the API runs, because
     *                   their owners request updates through it.
     * @return A list of Repository objects representing the least recently updated repositories.
     */
    public List<String> leastUpdated(int check, int limit, boolean withTokens) {
        @Language("postgresql")
        var select = """
                SELECT url
                FROM repository_updates r
                WHERE checked < now() AT TIME ZONE 'UTC' - (?::TEXT || ' MINUTES')::INTERVAL
                  AND (NOT tokened OR ?)
                ORDER BY checked
                LIMIT ?""";
        return query(select)
                .single(call().bind(check).bind(withTokens).bind(limit))
                .map(r -> r.getString("url"))
                .all();
    }

    /**
     * Returns a random repository among those listed in discovery.
     *
     * @return the repository, empty when no repository is listed
     */
    public Optional<Repository> random() {
        @Language("postgresql")
        var select = """
                SELECT r.id, r.url, r.identifier, r.directory, r.source
                FROM repository r
                         JOIN repository_meta rm ON rm.repository_id = r.id
                WHERE rm.public
                ORDER BY random()
                LIMIT 1""";

        return query(select).single().map(this::buildRepository).first();
    }

    /**
     * Search for repositories based on the provided filter.
     *
     * @param filter the filter used to search for repositories
     *               - category: the category ID to filter by (can be null)
     *               - platform: the platform name to filter by (can be null)
     *               - user: the username to filter by (can be null)
     *               - repo: the repository name to filter by (can be null)
     *               - name: the repository name to filter by (can be null)
     *               - language: the language to filter by (can be null)
     *               - tags: the minimum number of tags required (can be null)
     * @return a list of repositories that match the provided filter
     */
    // TODO: match like BrowseData, which escapes % and _ in the filters; this search takes them as wildcards
    public List<Repository> search(RepositoryFilter filter) {
        @Language("postgresql")
        var select = """
                WITH categories
                         AS (SELECT DISTINCT repository_id
                             FROM repository_category
                             WHERE category_id = ?
                                OR ? IS NULL)
                SELECT r.id, url, identifier, directory, source
                FROM categories c
                         LEFT JOIN repository r ON c.repository_id = r.id
                         LEFT JOIN repository_meta rm ON r.id = rm.repository_id
                         LEFT JOIN repo_stats s ON r.id = s.id
                WHERE (platform ILIKE ? OR ? IS NULL)
                  AND (r.name ILIKE ? OR ? IS NULL) -- username
                  AND (repo ILIKE ? OR ? IS NULL)
                  AND (rm.name ILIKE ? OR ? IS NULL) -- repository name
                  AND (rm.language ILIKE ? OR ? IS NULL)
                  AND (tags >= ? OR ? IS NULL)
                  AND rm.public
                LIMIT 50""";
        return query(select)
                .single(call().bind(filter.category())
                        .bind(filter.category())
                        .bind(filter.platform())
                        .bind(filter.platform())
                        .bind(filter.user())
                        .bind(filter.user())
                        .bind(filter.repo())
                        .bind(filter.repo())
                        .bind(filter.name())
                        .bind(filter.name())
                        .bind(filter.language())
                        .bind(filter.language())
                        .bind(filter.tags())
                        .bind(filter.tags()))
                .map(this::buildRepository)
                .all();
    }

    /**
     * Completes categories based on the given value.
     *
     * @param value the value to be used for completion
     * @return a list of completed categories
     */
    public List<CompletedCategory> completeCategories(String value) {
        @Language("postgresql")
        var select = """
                SELECT DISTINCT id, category
                FROM repository_category rc
                         LEFT JOIN category c ON rc.category_id = c.id
                         LEFT JOIN repository_meta rm ON rc.repository_id = rm.repository_id
                WHERE rm.public AND category ILIKE ('%%' || ? || '%%')
                LIMIT 25""";

        return query(select)
                .single(call().bind(value))
                .map(row -> new CompletedCategory(row.getInt("id"), row.getString("category")))
                .all();
    }

    private Repository buildRepository(Row row) throws SQLException {
        return Repository.build(row, configuration, categories, authors);
    }

    private List<String> completeBase(String column, String value) {
        @Language("postgresql")
        var select = """
                SELECT r.%s
                FROM repository r
                         LEFT JOIN repository_meta rm ON r.id = rm.repository_id
                WHERE r.%s ILIKE '%%' || ? || '%%'
                  AND rm.public
                LIMIT 24
                """;
        return complete(select, column, value);
    }

    private List<String> completeMeta(String column, String value) {
        @Language("postgresql")
        var select = """
                SELECT DISTINCT rm.%s
                FROM repository r
                         LEFT JOIN repository_meta rm ON r.id = rm.repository_id
                WHERE rm.%s ILIKE '%%' || ? || '%%'
                  AND rm.public
                LIMIT 24
                """;
        return complete(select, column, value);
    }

    private List<String> complete(String query, String column, String value) {
        List<String> result = new ArrayList<>();
        if (!value.isBlank()) result.add(value);
        List<String> name = query(query, column, column)
                .single(call().bind(value))
                .map(row -> row.getString(column))
                .all();
        result.addAll(name);
        return result;
    }
}
