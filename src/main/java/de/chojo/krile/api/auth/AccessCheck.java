/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import com.google.inject.Inject;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import io.javalin.http.Context;
import io.javalin.http.HandlerType;
import io.javalin.security.RouteRole;
import org.slf4j.Logger;

import java.util.Optional;
import java.util.Set;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * Checks every matched request against the {@link Role} of its route, before the route runs.
 * <ul>
 *   <li>A route without a role is refused with {@link RefusalCode#INTERNAL}, so a forgotten role never opens a
 *   route.</li>
 *   <li>A request that changes something and carries a session needs the header {@value #CLIENT_HEADER}{@code : web},
 *   which a page on another site cannot set.</li>
 *   <li>A caller without a session gets {@link RefusalCode#UNAUTHORIZED}; a logged-in caller who may not use the route
 *   gets {@link RefusalCode#NOT_FOUND}, so the response never reveals what exists.</li>
 * </ul>
 */
public class AccessCheck {
    /**
     * Path parameter holding the guild id of a {@link Role#GUILD_ADMIN} route.
     */
    public static final String GUILD_PARAM = "guildId";

    /**
     * Path parameter holding the repository id of a {@link Role#REPO_OWNER} route.
     */
    public static final String REPOSITORY_PARAM = "repositoryId";

    /**
     * Header the web interface sends with every request that changes something.
     */
    public static final String CLIENT_HEADER = "X-Krile-Client";

    private static final Logger log = getLogger(AccessCheck.class);
    private static final Set<HandlerType> READING = Set.of(HandlerType.GET, HandlerType.HEAD, HandlerType.OPTIONS);

    private final Sessions sessions;
    private final GuildAccess guilds;
    private final OwnerService owners;
    private final Configuration configuration;

    @Inject
    public AccessCheck(Sessions sessions, GuildAccess guilds, OwnerService owners, Configuration configuration) {
        this.sessions = sessions;
        this.guilds = guilds;
        this.owners = owners;
        this.configuration = configuration;
    }

    /**
     * Checks a matched request.
     *
     * @param ctx the request
     * @throws Refusal when the caller may not use the route
     */
    public void check(Context ctx) {
        Set<RouteRole> roles = ctx.routeRoles();
        if (roles.isEmpty()) {
            log.error("Route {} {} has no role", ctx.method(), ctx.endpoint().path);
            throw new Refusal(RefusalCode.INTERNAL);
        }
        Optional<WebSession> session = sessions.current(ctx);
        boolean writing = !READING.contains(ctx.method());
        if (session.isPresent() && writing && !"web".equals(ctx.header(CLIENT_HEADER))) {
            throw new Refusal(RefusalCode.FORBIDDEN);
        }
        if (roles.contains(Role.ANYONE)) return;
        if (session.isEmpty()) throw new Refusal(RefusalCode.UNAUTHORIZED);
        WebSession user = session.get();
        if (configuration.main().baseSettings().isOwner(user.userId())) return;
        for (RouteRole role : roles) {
            if (allows(role, ctx, user, writing)) return;
        }
        throw new Refusal(RefusalCode.NOT_FOUND);
    }

    private boolean allows(RouteRole role, Context ctx, WebSession session, boolean writing) {
        if (!(role instanceof Role known)) return false;
        return switch (known) {
            case ANYONE, USER -> true;
            case GUILD_ADMIN ->
                pathId(ctx, GUILD_PARAM)
                        .filter(guild -> guilds.mayManage(session, guild, writing))
                        .isPresent();
            case REPO_OWNER ->
                pathId(ctx, REPOSITORY_PARAM)
                        .filter(repository -> repository <= Integer.MAX_VALUE)
                        .flatMap(repository -> owners.managed(session.userId(), repository.intValue()))
                        .isPresent();
            case BOT_OWNER -> false;
        };
    }

    private static Optional<Long> pathId(Context ctx, String name) {
        if (!ctx.pathParamMap().containsKey(name)) return Optional.empty();
        try {
            long id = Long.parseLong(ctx.pathParam(name));
            return id > 0 ? Optional.of(id) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
