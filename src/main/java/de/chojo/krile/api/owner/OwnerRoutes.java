/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.owner;

import com.google.inject.Inject;
import com.google.inject.Provider;
import de.chojo.krile.api.ApiError;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.data.access.OwnerData;
import de.chojo.krile.data.access.OwnerData.OwnedRepositoryEntry;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.RepositoryService;
import de.chojo.krile.service.report.ReportService;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiResponse;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * The repositories a user owns: their state, an update on request, the token for update requests and deleting them.
 *
 * <p>The list is for every logged-in user and holds only their own repositories. Every route on one repository is for
 * its owners ({@link Role#REPO_OWNER}); bot owners pass that check for every repository, so each route returns 404
 * itself for a repository that does not exist.
 */
public class OwnerRoutes implements ApiRoutes {
    /**
     * The repositories of the user.
     */
    public static final String OWNED = "/api/v1/owned/repositories";

    /**
     * One repository of the user.
     */
    public static final String REPOSITORY = OWNED + "/{" + AccessCheck.REPOSITORY_PARAM + "}";

    /**
     * An update of one repository of the user.
     */
    public static final String UPDATE = REPOSITORY + "/update";

    /**
     * The token that requests updates of one repository of the user.
     */
    public static final String TOKEN = REPOSITORY + "/token";

    private final Sessions sessions;
    private final OwnerData owned;
    private final OwnerService owners;
    private final RepositoryService repositories;
    private final Provider<ShardManager> shardManager;

    @Inject
    public OwnerRoutes(
            Sessions sessions,
            OwnerData owned,
            OwnerService owners,
            RepositoryService repositories,
            Provider<ShardManager> shardManager) {
        this.sessions = sessions;
        this.owned = owned;
        this.owners = owners;
        this.repositories = repositories;
        this.shardManager = shardManager;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.get(OWNED, this::list, Role.USER);
        routes.delete(REPOSITORY, this::delete, Role.REPO_OWNER);
        routes.post(UPDATE, this::update, Role.REPO_OWNER);
        routes.post(TOKEN, this::createToken, Role.REPO_OWNER);
        routes.delete(TOKEN, this::revokeToken, Role.REPO_OWNER);
    }

    @OpenApi(
            summary = "The repositories the user owns, failing ones first",
            operationId = "ownedRepositories",
            path = OWNED,
            methods = HttpMethod.GET,
            tags = {"Owner"},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = OwnedRepository[].class))})
    private void list(Context ctx) {
        WebSession session = sessions.current(ctx).orElseThrow(() -> new Refusal(RefusalCode.UNAUTHORIZED));
        ctx.json(owned.owned(session.userId()).stream()
                .map(entry -> OwnedRepository.of(entry, repositories.nextUpdate(entry.checked()), reportGuild(entry)))
                .toList());
    }

    @OpenApi(
            summary = "Delete a repository with its tags from Krile and from every guild using it",
            operationId = "deleteOwnedRepository",
            path = REPOSITORY,
            methods = HttpMethod.DELETE,
            tags = {"Owner"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {@OpenApiResponse(status = "204"), @OpenApiResponse(status = "404")})
    private void delete(Context ctx) {
        owners.delete(managed(ctx));
        ctx.status(HttpStatus.NO_CONTENT);
    }

    @OpenApi(
            summary = "Schedule an update of a repository",
            operationId = "updateOwnedRepository",
            path = UPDATE,
            methods = HttpMethod.POST,
            tags = {"Owner"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {
                @OpenApiResponse(status = "202"),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "429", content = @OpenApiContent(from = ApiError.class))
            })
    private void update(Context ctx) {
        repositories.requestUpdate(managed(ctx));
        ctx.status(HttpStatus.ACCEPTED);
    }

    @OpenApi(
            summary = "Create a token that requests updates of a repository, replacing the old one",
            operationId = "createRepositoryToken",
            description = "The token is only part of this response; Krile keeps a hash of it.",
            path = TOKEN,
            methods = HttpMethod.POST,
            tags = {"Owner"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {
                @OpenApiResponse(status = "201", content = @OpenApiContent(from = CreatedToken.class)),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class))
            })
    private void createToken(Context ctx) {
        OwnerService.CreatedToken token = owners.createToken(managed(ctx));
        ctx.status(HttpStatus.CREATED).json(new CreatedToken(token.token(), token.url()));
    }

    @OpenApi(
            summary = "Delete the token of a repository",
            operationId = "revokeRepositoryToken",
            path = TOKEN,
            methods = HttpMethod.DELETE,
            tags = {"Owner"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {
                @OpenApiResponse(status = "204"),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class))
            })
    private void revokeToken(Context ctx) {
        owners.revokeToken(managed(ctx));
        ctx.status(HttpStatus.NO_CONTENT);
    }

    private Repository managed(Context ctx) {
        WebSession session = sessions.current(ctx).orElseThrow(() -> new Refusal(RefusalCode.UNAUTHORIZED));
        int id = ctx.pathParamAsClass(AccessCheck.REPOSITORY_PARAM, Integer.class)
                .get();
        return owners.managed(session.userId(), id).orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
    }

    private @Nullable ReportGuild reportGuild(OwnedRepositoryEntry entry) {
        Long guildId = entry.guildId();
        if (guildId == null) return null;
        Guild guild = shardManager.get().getGuildById(guildId);
        if (guild == null) return new ReportGuild(String.valueOf(guildId), null, null, false);
        Long channelId = entry.reportChannel();
        GuildMessageChannel channel =
                channelId == null ? null : guild.getChannelById(GuildMessageChannel.class, channelId);
        if (channel == null) return new ReportGuild(String.valueOf(guildId), guild.getName(), null, false);
        return new ReportGuild(
                String.valueOf(guildId), guild.getName(), channel.getName(), ReportService.canPost(channel));
    }

    /**
     * A repository as its owner sees it.
     *
     * @param id         id of the repository
     * @param identifier identifier of the repository
     * @param name       display name, if it has one
     * @param checked    when Krile last checked it for changes
     * @param updated    when Krile last took over a change
     * @param nextUpdate when an update may be requested again, while the cooldown runs
     * @param commit     the commit Krile serves
     * @param branch     the branch Krile follows
     * @param status     why the last update failed, null when it worked
     * @param guild      the guild the repository reports to, if its {@code krile.yml} sets one
     * @param guilds     how many guilds use the repository
     * @param token      whether a token for update requests exists
     */
    public record OwnedRepository(
            int id,
            String identifier,
            @Nullable String name,
            @Nullable Instant checked,
            @Nullable Instant updated,
            @Nullable Instant nextUpdate,
            @Nullable String commit,
            @Nullable String branch,
            @Nullable String status,
            @Nullable ReportGuild guild,
            int guilds,
            boolean token) {
        static OwnedRepository of(
                OwnedRepositoryEntry entry, @Nullable Instant nextUpdate, @Nullable ReportGuild guild) {
            return new OwnedRepository(
                    entry.id(),
                    entry.identifier(),
                    entry.name(),
                    entry.checked(),
                    entry.updated(),
                    nextUpdate,
                    entry.commit(),
                    entry.branch(),
                    entry.status(),
                    guild,
                    entry.guilds(),
                    entry.token());
        }
    }

    /**
     * The guild a repository reports update problems to.
     *
     * @param id            id of the guild
     * @param name          name of the guild, null when Krile is not in it
     * @param reportChannel name of the channel the guild set for reports, null when it set none or Krile cannot see it
     * @param canPost       whether Krile may post reports there: send messages and embed links
     */
    public record ReportGuild(
            String id, @Nullable String name, @Nullable String reportChannel, boolean canPost) {}

    /**
     * A token that was just created.
     *
     * @param token the token, shown only now
     * @param url   the URL that accepts it
     */
    public record CreatedToken(String token, String url) {}
}
