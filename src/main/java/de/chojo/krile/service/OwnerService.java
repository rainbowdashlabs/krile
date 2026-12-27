/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.Api;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Source;

import java.util.List;
import java.util.Optional;

/**
 * What the owners of a repository may do with it, for the {@code /repo-owner} command and the web interface alike.
 */
@Singleton
public class OwnerService {
    /**
     * Path of the endpoint a token requests updates at, with the repository id as {@code {id}}.
     */
    public static final String REFRESH_PATH = "/api/v1/repositories/{id}/refresh";

    private final RepositoryData repositories;
    private final Ownership ownership;
    private final Configuration configuration;
    private final GuildData guilds;
    private final TagCommandService tagCommands;

    @Inject
    public OwnerService(
            RepositoryData repositories,
            Ownership ownership,
            Configuration configuration,
            GuildData guilds,
            TagCommandService tagCommands) {
        this.repositories = repositories;
        this.ownership = ownership;
        this.configuration = configuration;
        this.guilds = guilds;
        this.tagCommands = tagCommands;
    }

    /**
     * A repository the user may manage, as an owner of it or of the bot.
     *
     * @param userId       id of the user
     * @param repositoryId id of the repository
     * @return the repository, or empty when it does not exist or the user may not manage it
     */
    public Optional<Repository> managed(long userId, int repositoryId) {
        return repositories.byId(repositoryId).filter(repository -> ownership.mayManage(repository, userId));
    }

    /**
     * Creates a new token for the repository, replacing the old one.
     *
     * @param repository the repository
     * @return the token, shown once, and the URL it requests updates at
     * @throws Refusal {@link RefusalCode#API_DISABLED} when the API does not run, so no token could be used, or
     *                 {@link RefusalCode#REPOSITORY_CURRENT} for a repository on Krile, which never needs one
     */
    public CreatedToken createToken(Repository repository) {
        if (repository.source() == Source.KRILE) throw new Refusal(RefusalCode.REPOSITORY_CURRENT);
        Api api = configuration.main().api();
        if (!api.enabled()) throw new Refusal(RefusalCode.API_DISABLED);
        String path = REFRESH_PATH.replace("{id}", String.valueOf(repository.id()));
        return new CreatedToken(repository.token().create(), api.url() + path);
    }

    /**
     * Deletes the token of the repository.
     *
     * @param repository the repository
     * @throws Refusal {@link RefusalCode#TOKEN_NONE} with the identifier when it has no token
     */
    public void revokeToken(Repository repository) {
        if (!repository.token().revoke()) {
            throw new Refusal(RefusalCode.TOKEN_NONE, repository.identifier().toString(), null);
        }
    }

    /**
     * Deletes the repository with its tags from Krile and from every guild using it, and updates the commands of
     * those guilds, whose tag commands of the repository are gone with it. This waits for Discord, so an interaction
     * defers its reply first.
     *
     * @param repository the repository
     */
    public void delete(Repository repository) {
        List<Long> users = guilds.guildsUsing(repository.id());
        repository.delete();
        tagCommands.repositoryDeleted(users);
    }

    /**
     * A token that was just created.
     *
     * @param token the token, only ever shown now
     * @param url   the URL that accepts it
     */
    public record CreatedToken(String token, String url) {}
}
