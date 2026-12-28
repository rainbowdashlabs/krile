/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.Repositories;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.data.dao.tagguild.GuildRepository;
import de.chojo.krile.tagimport.ImportStep;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.logutil.marker.LogNotify;
import net.dv8tion.jda.api.entities.Guild;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.function.Consumer;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * Adds, removes and updates the repositories of a guild, for the {@code /repository} command and the web interface
 * alike. Every refusal is a {@link Refusal}.
 */
@Singleton
public class RepositoryService {
    private static final Logger log = getLogger(RepositoryService.class);
    private final RepositoryData repositories;
    private final Configuration configuration;
    private final RepoUpdateService updates;
    private final TagCommandService tagCommands;

    @Inject
    public RepositoryService(
            RepositoryData repositories,
            Configuration configuration,
            RepoUpdateService updates,
            TagCommandService tagCommands) {
        this.repositories = repositories;
        this.configuration = configuration;
        this.updates = updates;
        this.tagCommands = tagCommands;
    }

    /**
     * Resolves the URL of a repository on a configured platform, or the web address of a repository on Krile.
     *
     * @param url URL of the repository
     * @return the identifier of the repository
     * @throws Refusal {@link RefusalCode#NOT_FOUND} for an address of the web interface that no repository on Krile
     *                 has, {@link RefusalCode#SOURCE_URL_INVALID} when no configured platform serves the URL
     */
    public Identifier identifierOfUrl(String url) {
        Optional<Identifier> onPlatform = sources().find(url).map(location -> location.extractIdentifier(url));
        if (onPlatform.isPresent()) return onPlatform.get();
        String web = stripTrailingSlash(configuration.main().api().url());
        if (web.isBlank() || !url.startsWith(web + "/")) throw new Refusal(RefusalCode.SOURCE_URL_INVALID);
        return repositories.byUrl(stripTrailingSlash(url)).stream()
                .filter(repository -> repository.source() == Source.KRILE)
                .map(Repository::identifier)
                .findFirst()
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
    }

    private static String stripTrailingSlash(String value) {
        String stripped = value.strip();
        while (stripped.endsWith("/")) stripped = stripped.substring(0, stripped.length() - 1);
        return stripped;
    }

    /**
     * Parses an identifier such as {@code github:user/repo}.
     *
     * @param identifier the identifier
     * @return the parsed identifier
     * @throws Refusal {@link RefusalCode#IDENTIFIER_INVALID} when it is malformed, {@link RefusalCode#SOURCE_UNKNOWN}
     *                 when its platform is not configured
     */
    public Identifier identifier(String identifier) {
        return known(Identifier.parse(identifier).orElseThrow(() -> new Refusal(RefusalCode.IDENTIFIER_INVALID)));
    }

    /**
     * Checks that the platform of an identifier is configured or is Krile itself.
     *
     * @param identifier the identifier
     * @return the same identifier
     * @throws Refusal {@link RefusalCode#SOURCE_UNKNOWN} when its platform is not configured
     */
    public Identifier known(Identifier identifier) {
        if (isKrile(identifier)) return identifier;
        if (sources().find(identifier).isEmpty()) throw new Refusal(RefusalCode.SOURCE_UNKNOWN);
        return identifier;
    }

    private static boolean isKrile(Identifier identifier) {
        return Source.KRILE_PLATFORM.equals(identifier.platform());
    }

    /**
     * Adds a repository to a guild, importing it first when Krile does not know it yet.
     *
     * @param guild      the guild
     * @param identifier the repository
     * @param progress   receives each step the adding reaches
     * @return the added repository
     * @throws Refusal {@link RefusalCode#REPOSITORY_PARSING} with the parser error,
     *                 {@link RefusalCode#REPOSITORY_IMPORT} when the import fails otherwise, or
     *                 {@link RefusalCode#NOT_FOUND} for a repository on Krile that does not exist and for a private
     *                 repository none of whose owners administrates the guild, so that one looks like it does not exist
     */
    public Repository add(TagGuild guild, Identifier identifier, Consumer<ImportStep> progress) {
        progress.accept(ImportStep.RESOLVING);
        Repository repository;
        if (isKrile(identifier)) {
            return link(
                    guild,
                    repositories.byIdentifier(identifier).orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND)),
                    progress);
        }
        try {
            repository = repositories
                    .getOrCreateByIdentifier(identifier, progress)
                    .orElseThrow(() -> new Refusal(RefusalCode.REPOSITORY_IMPORT));
        } catch (ParsingException e) {
            log.error("Error while parsing", e);
            throw new Refusal(RefusalCode.REPOSITORY_PARSING, e.getMessage(), e);
        } catch (ImportException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Could not import repository", e);
            throw new Refusal(RefusalCode.REPOSITORY_IMPORT, null, e);
        }
        return link(guild, repository, progress);
    }

    private static Repository link(TagGuild guild, Repository repository, Consumer<ImportStep> progress) {
        requireImportable(guild, repository);
        guild.repositories().add(repository);
        progress.accept(ImportStep.ADDED);
        return repository;
    }

    private static void requireImportable(TagGuild guild, Repository repository) {
        if (repository.meta().visibility() != Visibility.PRIVATE) return;
        boolean administrated = repository.meta().owners().all().stream()
                .anyMatch(owner -> Administrators.isAdministrator(guild.guild(), owner));
        if (!administrated) throw new Refusal(RefusalCode.NOT_FOUND);
    }

    /**
     * Removes a repository from its guild and updates the commands of the guild, whose tag commands of the repository
     * are gone with it. This waits for Discord, so an interaction defers its reply first.
     *
     * @param guild      the guild
     * @param repository the repository of the guild
     * @throws Refusal {@link RefusalCode#REPOSITORY_NOT_ADDED} when the guild no longer has it
     */
    public void remove(Guild guild, GuildRepository repository) {
        if (!repository.unsubscribe()) throw new Refusal(RefusalCode.REPOSITORY_NOT_ADDED);
        tagCommands.sync(guild);
    }

    /**
     * Schedules an update of a repository unless it was checked within the configured minimum interval.
     *
     * @param repository the repository
     * @throws UpdateCooldown when it was checked too recently
     * @throws Refusal       {@link RefusalCode#REPOSITORY_CURRENT} for a repository on Krile, which is always current
     */
    public void requestUpdate(Repository repository) {
        requireGit(repository);
        Instant checked = repository.data().get().checked();
        if (nextUpdate(checked) != null)
            throw new UpdateCooldown(checked, sources().minCheck());
        forceUpdate(repository);
    }

    /**
     * Schedules an update of a repository without the cooldown, for the bot owners.
     *
     * @param repository the repository
     * @throws Refusal {@link RefusalCode#REPOSITORY_CURRENT} for a repository on Krile, which is always current
     */
    public void forceUpdate(Repository repository) {
        requireGit(repository);
        updates.schedule(repository);
    }

    private static void requireGit(Repository repository) {
        if (repository.source() == Source.KRILE) throw new Refusal(RefusalCode.REPOSITORY_CURRENT);
    }

    /**
     * When an update of a repository may be requested again.
     *
     * @param checked when the repository was last checked, null when it never was
     * @return the end of the cooldown, or null when an update may be requested now
     */
    public @Nullable Instant nextUpdate(@Nullable Instant checked) {
        if (checked == null) return null;
        Instant next = checked.plus(sources().minCheck(), ChronoUnit.MINUTES);
        return next.isAfter(Instant.now()) ? next : null;
    }

    private Repositories sources() {
        return configuration.main().repositories();
    }
}
