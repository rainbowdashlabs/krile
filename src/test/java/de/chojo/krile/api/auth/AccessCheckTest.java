/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.ApiService;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.service.OwnerService;
import dev.chojo.aether.discordoauth.access.OAuthScope;
import dev.chojo.aether.discordoauth.pojo.TokenResponse;
import io.javalin.Javalin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccessCheckTest extends DatabaseTest {
    private static final long USER = 42;
    private static final long BOT_OWNER = 7;
    private static final String USER_TOKEN = "user-session";
    private static final String OWNER_TOKEN = "owner-session";

    private static final ApiRoutes ROUTES = routes -> {
        routes.get("/api/v1/test/anyone", ctx -> ctx.result("ok"), Role.ANYONE);
        routes.post("/api/v1/test/anyone", ctx -> ctx.result("ok"), Role.ANYONE);
        routes.get("/api/v1/test/user", ctx -> ctx.result("ok"), Role.USER);
        routes.post("/api/v1/test/user", ctx -> ctx.result("ok"), Role.USER);
        routes.get("/api/v1/test/guilds/{guildId}", ctx -> ctx.result("ok"), Role.GUILD_ADMIN);
        routes.post("/api/v1/test/guilds/{guildId}", ctx -> ctx.result("ok"), Role.GUILD_ADMIN);
        routes.get("/api/v1/test/repositories/{repositoryId}", ctx -> ctx.result("ok"), Role.REPO_OWNER);
        routes.get("/api/v1/test/admin", ctx -> ctx.result("ok"), Role.BOT_OWNER);
        routes.get("/api/v1/test/forgotten", ctx -> ctx.result("ok"));
    };

    private final HttpClient client = HttpClient.newHttpClient();
    private Javalin server;
    private GuildAccess guilds;
    private OwnerService owners;

    @BeforeEach
    void setUp() {
        query("DELETE FROM web_session").single().delete();
        Sessions sessions = new Sessions(data().sessions());
        TokenResponse tokens = new TokenResponse(
                "access", "refresh", Instant.now().plusSeconds(3600), Set.of(OAuthScope.IDENTIFY, OAuthScope.GUILDS));
        data().sessions().create(USER_TOKEN, USER, tokens);
        data().sessions().create(OWNER_TOKEN, BOT_OWNER, tokens);

        guilds = mock(GuildAccess.class);
        owners = mock(OwnerService.class);
        when(owners.managed(anyLong(), any(Integer.class))).thenReturn(Optional.empty());
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().baseSettings().isOwner(anyLong())).thenReturn(false);
        when(configuration.main().baseSettings().isOwner(BOT_OWNER)).thenReturn(true);

        AccessCheck check = new AccessCheck(sessions, guilds, owners, configuration);
        server = ApiService.create(Set.of(ROUTES), check::check).start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private int status(String method, String path, String session, boolean clientHeader)
            throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (session != null) request.header("Cookie", Sessions.COOKIE + "=" + session);
        if (clientHeader) request.header(AccessCheck.CLIENT_HEADER, "web");
        return client.send(request.build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }

    private int get(String path, String session) throws IOException, InterruptedException {
        return status("GET", path, session, false);
    }

    @Test
    void anyoneMayCallAnOpenRoute() throws IOException, InterruptedException {
        assertEquals(200, get("/api/v1/test/anyone", null));
        assertEquals(200, status("POST", "/api/v1/test/anyone", null, false));
        assertEquals(200, get("/api/v1/openapi.json", null));
    }

    @Test
    void aRouteWithoutARoleIsRefused() throws IOException, InterruptedException {
        assertEquals(500, get("/api/v1/test/forgotten", USER_TOKEN));
    }

    @Test
    void aUserRouteNeedsASession() throws IOException, InterruptedException {
        assertEquals(401, get("/api/v1/test/user", null));
        assertEquals(401, get("/api/v1/test/user", "unknown"));
        assertEquals(200, get("/api/v1/test/user", USER_TOKEN));
    }

    @Test
    void writingWithASessionNeedsTheClientHeader() throws IOException, InterruptedException {
        assertEquals(403, status("POST", "/api/v1/test/user", USER_TOKEN, false));
        assertEquals(403, status("POST", "/api/v1/test/anyone", USER_TOKEN, false));
        assertEquals(200, status("POST", "/api/v1/test/user", USER_TOKEN, true));
    }

    @Test
    void writingWithoutASessionNeedsNoHeaderButALogin() throws IOException, InterruptedException {
        assertEquals(401, status("POST", "/api/v1/test/user", null, false));
        assertEquals(401, status("POST", "/api/v1/test/user", "unknown", false));
    }

    @Test
    void guildAdminsReachTheirGuildsOnly() throws IOException, InterruptedException {
        when(guilds.mayManage(any(), eq(5L), eq(false))).thenReturn(true);

        assertEquals(200, get("/api/v1/test/guilds/5", USER_TOKEN));
        assertEquals(404, get("/api/v1/test/guilds/6", USER_TOKEN));
        assertEquals(404, get("/api/v1/test/guilds/nonsense", USER_TOKEN));
        assertEquals(401, get("/api/v1/test/guilds/5", null));
    }

    @Test
    void writingToAGuildChecksTheMemberAgain() throws IOException, InterruptedException {
        when(guilds.mayManage(any(), eq(5L), eq(false))).thenReturn(true);
        when(guilds.mayManage(any(), eq(5L), eq(true))).thenReturn(false);

        assertEquals(404, status("POST", "/api/v1/test/guilds/5", USER_TOKEN, true));
        verify(guilds).mayManage(any(), eq(5L), eq(true));
    }

    @Test
    void repositoryOwnersReachTheirRepositoriesOnly() throws IOException, InterruptedException {
        when(owners.managed(USER, 3)).thenReturn(Optional.of(mock(Repository.class)));

        assertEquals(200, get("/api/v1/test/repositories/3", USER_TOKEN));
        assertEquals(404, get("/api/v1/test/repositories/4", USER_TOKEN));
        assertEquals(404, get("/api/v1/test/repositories/99999999999", USER_TOKEN));
    }

    @Test
    void botOwnersPassEveryCheck() throws IOException, InterruptedException {
        assertEquals(404, get("/api/v1/test/admin", USER_TOKEN));
        assertEquals(200, get("/api/v1/test/admin", OWNER_TOKEN));
        assertEquals(200, get("/api/v1/test/guilds/6", OWNER_TOKEN));
        assertEquals(200, get("/api/v1/test/repositories/4", OWNER_TOKEN));
        verify(guilds, never()).mayManage(any(), anyLong(), anyBoolean());
    }
}
