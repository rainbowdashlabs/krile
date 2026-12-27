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
     * Resolves the URL of a repository on a configured platform.
     *
     * @param url URL of the repository
     * @return the identifier of the repository
     * @throws Refusal {@link RefusalCode#SOURCE_URL_INVALID} when no configured platform serves the URL
     */
    public Identifier identifierOfUrl(String url) {
        return sources()
                .find(url)
                .map(location -> location.extractIdentifier(url))
                .orElseThrow(() -> new Refusal(RefusalCode.SOURCE_URL_INVALID));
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
     * Checks that the platform of an identifier is configured.
     *
     * @param identifier the identifier
     * @return the same identifier
     * @throws Refusal {@link RefusalCode#SOURCE_UNKNOWN} when its platform is not configured
     */
    public Identifier known(Identifier identifier) {
        if (sources().find(identifier).isEmpty()) throw new Refusal(RefusalCode.SOURCE_UNKNOWN);
        return identifier;
    }

    /**
     * Adds a repository to a guild, importing it first when Krile does not know it yet.
     *
     * @param guild      the guild
     * @param identifier the repository
     * @param progress   receives each step the adding reaches
     * @return the added repository
     * @throws Refusal {@link RefusalCode#REPOSITORY_PARSING} with the parser error, or
     *                 {@link RefusalCode#REPOSITORY_IMPORT} when the import fails otherwise
     */
    public Repository add(TagGuild guild, Identifier identifier, Consumer<ImportStep> progress) {
        progress.accept(ImportStep.RESOLVING);
        Repository repository;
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
        guild.repositories().add(repository);
        progress.accept(ImportStep.ADDED);
        return repository;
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
     */
    public void requestUpdate(Repository repository) {
        Instant checked = repository.data().get().checked();
        if (nextUpdate(checked) != null)
            throw new UpdateCooldown(checked, sources().minCheck());
        forceUpdate(repository);
    }

    /**
     * Schedules an update of a repository without the cooldown, for the bot owners.
     *
     * @param repository the repository
     */
    public void forceUpdate(Repository repository) {
        updates.schedule(repository);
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
