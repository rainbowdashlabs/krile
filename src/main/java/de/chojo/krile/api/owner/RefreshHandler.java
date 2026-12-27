/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.owner;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.service.RepoUpdateService;
import de.chojo.krile.util.Numbers;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Schedules an update of a repository on request of the API, authorised by the token of the repository.
 * <p>
 * An unknown repository and a wrong token get the same response, so the API does not reveal which ids exist. A request
 * without a well-formed token is refused before the database is asked, so anonymous requests cost no queries.
 */
@Singleton
public class RefreshHandler {
    private static final String BEARER = "Bearer ";
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private final RepositoryData repositories;
    private final RepoUpdateService updates;

    @Inject
    public RefreshHandler(RepositoryData repositories, RepoUpdateService updates) {
        this.repositories = repositories;
        this.updates = updates;
    }

    /**
     * Handles a refresh request.
     *
     * @param id            repository id from the path
     * @param authorization value of the {@code Authorization} header, may be null
     * @return the response to send
     */
    public Answer refresh(String id, @Nullable String authorization) {
        Optional<String> token = token(authorization);
        Optional<Integer> repositoryId = Numbers.parseInt(id);
        if (token.isEmpty() || repositoryId.isEmpty()) return Answer.UNAUTHORIZED;
        if (!repositories.tokenMatches(repositoryId.get(), token.get())) return Answer.UNAUTHORIZED;
        Optional<Repository> repository = repositories.byId(repositoryId.get());
        if (repository.isEmpty()) return Answer.UNAUTHORIZED;
        updates.schedule(repository.get());
        return Answer.SCHEDULED;
    }

    private static Optional<String> token(@Nullable String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            return Optional.empty();
        }
        String token = authorization.substring(BEARER.length()).trim();
        return TOKEN.matcher(token).matches() ? Optional.of(token) : Optional.empty();
    }

    /**
     * The response to a refresh request.
     *
     * @param status HTTP status code
     * @param body   short machine-readable state for the JSON body
     */
    public record Answer(int status, String body) {
        public static final Answer SCHEDULED = new Answer(202, "scheduled");
        public static final Answer UNAUTHORIZED = new Answer(401, "unauthorized");
    }
}
