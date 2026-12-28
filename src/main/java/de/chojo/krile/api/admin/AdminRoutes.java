/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.admin;

import com.google.inject.Inject;
import com.google.inject.Provider;
import de.chojo.krile.api.ApiError;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.data.access.AdminData;
import de.chojo.krile.data.access.AdminData.AdminRepositoryEntry;
import de.chojo.krile.data.access.AdminData.RepositoryTotals;
import de.chojo.krile.data.access.BrowseData;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.access.SessionData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.RepositoryService;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiResponse;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

/**
 * The administration of the instance for the bot owners ({@link Role#BOT_OWNER}): its totals, every repository with
 * its state and use, a forced update and deleting any repository.
 */
public class AdminRoutes implements ApiRoutes {
    /**
     * The totals of the instance.
     */
    public static final String OVERVIEW = "/api/v1/admin/overview";

    /**
     * Every repository of the instance.
     */
    public static final String REPOSITORIES = "/api/v1/admin/repositories";

    /**
     * One repository of the instance.
     */
    public static final String REPOSITORY = REPOSITORIES + "/{" + AccessCheck.REPOSITORY_PARAM + "}";

    /**
     * A forced update of one repository.
     */
    public static final String UPDATE = REPOSITORY + "/update";

    /**
     * The entries of one page of the repository list.
     */
    public static final int PAGE_SIZE = 25;

    /**
     * The last page that may be asked for, far beyond any instance, so the offset cannot overflow.
     */
    public static final int MAX_PAGE = 100_000;

    private final AdminData admin;
    private final SessionData sessions;
    private final RepositoryData repositoryData;
    private final RepositoryService repositories;
    private final OwnerService owners;
    private final Provider<ShardManager> shardManager;

    @Inject
    public AdminRoutes(
            AdminData admin,
            SessionData sessions,
            RepositoryData repositoryData,
            RepositoryService repositories,
            OwnerService owners,
            Provider<ShardManager> shardManager) {
        this.admin = admin;
        this.sessions = sessions;
        this.repositoryData = repositoryData;
        this.repositories = repositories;
        this.owners = owners;
        this.shardManager = shardManager;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.get(OVERVIEW, this::overview, Role.BOT_OWNER);
        routes.get(REPOSITORIES, this::list, Role.BOT_OWNER);
        routes.post(UPDATE, this::update, Role.BOT_OWNER);
        routes.delete(REPOSITORY, this::delete, Role.BOT_OWNER);
    }

    @OpenApi(
            summary = "The totals of the instance",
            operationId = "adminOverview",
            path = OVERVIEW,
            methods = HttpMethod.GET,
            tags = {"Admin"},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = Overview.class))})
    private void overview(Context ctx) {
        RepositoryTotals totals = admin.totals();
        ctx.json(new Overview(
                totals.repositories(),
                totals.failing(),
                (int) shardManager.get().getGuildCache().size(),
                sessions.countActive(Sessions.IDLE)));
    }

    @OpenApi(
            summary = "Every repository, failing ones first, then the most used",
            operationId = "adminRepositories",
            path = REPOSITORIES,
            methods = HttpMethod.GET,
            tags = {"Admin"},
            queryParams = {
                @OpenApiParam(name = "search", description = "Part of the identifier or name"),
                @OpenApiParam(name = "page", type = Integer.class, description = "The page, counted from 0")
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = AdminRepositoryPage.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class))
            })
    private void list(Context ctx) {
        int page = ctx.queryParamAsClass("page", Integer.class)
                .check(value -> value >= 0 && value <= MAX_PAGE, "page")
                .getOrDefault(0);
        BrowseData.Page<AdminRepositoryEntry> found = admin.repositories(ctx.queryParam("search"), page, PAGE_SIZE);
        ctx.json(new AdminRepositoryPage(
                found.entries().stream()
                        .map(entry -> AdminRepository.of(entry, repositories.nextUpdate(entry.checked())))
                        .toList(),
                found.page(),
                found.size(),
                found.total()));
    }

    @OpenApi(
            summary = "Schedule an update of a repository without the cooldown",
            operationId = "adminUpdateRepository",
            path = UPDATE,
            methods = HttpMethod.POST,
            tags = {"Admin"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {
                @OpenApiResponse(status = "202"),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class))
            })
    private void update(Context ctx) {
        repositories.forceUpdate(repository(ctx));
        ctx.status(HttpStatus.ACCEPTED);
    }

    @OpenApi(
            summary = "Delete a repository with its tags from Krile and from every guild using it",
            operationId = "adminDeleteRepository",
            path = REPOSITORY,
            methods = HttpMethod.DELETE,
            tags = {"Admin"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {@OpenApiResponse(status = "204"), @OpenApiResponse(status = "404")})
    private void delete(Context ctx) {
        owners.delete(repository(ctx));
        ctx.status(HttpStatus.NO_CONTENT);
    }

    private Repository repository(Context ctx) {
        int id = ctx.pathParamAsClass(AccessCheck.REPOSITORY_PARAM, Integer.class)
                .get();
        return repositoryData.byId(id).orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
    }

    /**
     * The totals of the instance.
     *
     * @param repositories all repositories
     * @param failing      repositories whose last update failed
     * @param guilds       guilds Krile is in
     * @param sessions     web sessions used within the time a session lasts unused
     */
    public record Overview(int repositories, int failing, int guilds, int sessions) {}

    /**
     * One page of the repository list.
     *
     * @param entries the repositories of the page
     * @param page    the page, counted from 0
     * @param size    the entries per page
     * @param total   the repositories on all pages
     */
    public record AdminRepositoryPage(List<AdminRepository> entries, int page, int size, int total) {}

    /**
     * A repository as the bot owners see it.
     *
     * @param id         id of the repository
     * @param identifier identifier of the repository
     * @param name       display name, if it has one
     * @param listed     whether public searches list it
     * @param checked    when Krile last checked it for changes
     * @param updated    when Krile last took over a change
     * @param nextUpdate when the cooldown for update requests ends, while it runs; a forced update ignores it
     * @param status     why the last update failed, null when it worked
     * @param guilds     how many guilds use it
     * @param tags       how many tags it holds
     * @param views      views of its tags on all guilds
     */
    public record AdminRepository(
            int id,
            String identifier,
            @Nullable String name,
            boolean listed,
            @Nullable Instant checked,
            @Nullable Instant updated,
            @Nullable Instant nextUpdate,
            @Nullable String status,
            int guilds,
            int tags,
            long views) {
        static AdminRepository of(AdminRepositoryEntry entry, @Nullable Instant nextUpdate) {
            return new AdminRepository(
                    entry.id(),
                    entry.identifier(),
                    entry.name(),
                    entry.listed(),
                    entry.checked(),
                    entry.updated(),
                    nextUpdate,
                    entry.status(),
                    entry.guilds(),
                    entry.tags(),
                    entry.views());
        }
    }
}
