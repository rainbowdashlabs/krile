/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.admin;

import de.chojo.krile.api.ApiService;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.GuildAccess;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Ownership;
import de.chojo.krile.service.RepositoryService;
import de.chojo.krile.service.TagCommandService;
import io.javalin.Javalin;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.use;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminRoutesTest extends DatabaseTest {
    private static final long BOT_OWNER = 42L;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();
    private Javalin server;
    private RepositoryService repositories;
    private TagCommandService tagCommands;
    private Configuration configuration;

    @BeforeEach
    void setUp() {
        WebSession session = mock(WebSession.class);
        when(session.userId()).thenReturn(BOT_OWNER);
        Sessions sessions = mock(Sessions.class);
        when(sessions.current(any())).thenReturn(Optional.of(session));
        configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().baseSettings().isOwner(BOT_OWNER)).thenReturn(true);
        repositories = mock(RepositoryService.class);
        tagCommands = mock(TagCommandService.class);
        OwnerService owners = new OwnerService(
                data().repositories(), new Ownership(configuration), configuration, data().guilds(), tagCommands);
        ShardManager shardManager = mock(ShardManager.class, RETURNS_DEEP_STUBS);
        when(shardManager.getGuildCache().size()).thenReturn(3L);
        AdminRoutes routes = new AdminRoutes(
                data().admin(), data().sessions(), data().repositories(), repositories, owners, () -> shardManager);
        AccessCheck check = new AccessCheck(sessions, mock(GuildAccess.class), owners, configuration);
        server = ApiService.create(Set.of(routes), check::check).start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> send(String method, String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .header(AccessCheck.CLIENT_HEADER, "web")
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = send("GET", path);
        assertEquals(200, response.statusCode(), response.body());
        return JSON.readTree(response.body());
    }

    private static String path(String route, Object repositoryId) {
        return route.replace("{" + AccessCheck.REPOSITORY_PARAM + "}", String.valueOf(repositoryId));
    }

    @Test
    void showsTheTotalsAndEveryRepository() throws Exception {
        listed("docs", "Docs", "English");
        listed("faq", "FAQ", "English");

        JsonNode overview = get(AdminRoutes.OVERVIEW);
        assertEquals(2, overview.get("repositories").asInt());
        assertEquals(0, overview.get("failing").asInt());
        assertEquals(3, overview.get("guilds").asInt());
        assertEquals(0, overview.get("sessions").asInt());

        JsonNode page = get(AdminRoutes.REPOSITORIES + "?search=faq");
        assertEquals(1, page.get("total").asInt());
        assertEquals("github:krile/faq", page.at("/entries/0/identifier").asString());
        assertEquals(AdminRoutes.PAGE_SIZE, page.get("size").asInt());
    }

    @Test
    void forcesAnUpdateAndDeletesAnyRepository() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        use(docs, 10L);

        assertEquals(202, send("POST", path(AdminRoutes.UPDATE, docs.id())).statusCode());
        verify(repositories).forceUpdate(argThat(repository -> repository.id() == docs.id()));

        assertEquals(
                204, send("DELETE", path(AdminRoutes.REPOSITORY, docs.id())).statusCode());
        assertTrue(data().repositories().byId(docs.id()).isEmpty());
        verify(tagCommands).repositoryDeleted(List.of(10L));
    }

    @Test
    void refusesAPageOutsideTheRange() throws Exception {
        assertEquals(400, send("GET", AdminRoutes.REPOSITORIES + "?page=-1").statusCode());
        assertEquals(
                400,
                send("GET", AdminRoutes.REPOSITORIES + "?page=" + Integer.MAX_VALUE)
                        .statusCode());
    }

    @Test
    void refusesAnUnknownRepository() throws Exception {
        assertEquals(404, send("POST", path(AdminRoutes.UPDATE, 999_999)).statusCode());
        assertEquals(404, send("DELETE", path(AdminRoutes.REPOSITORY, 999_999)).statusCode());
        verify(repositories, never()).forceUpdate(any());
        verify(tagCommands, never()).repositoryDeleted(any());
    }

    @Test
    void everyRouteIsHiddenFromUsersWhoDoNotOwnTheBot() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        when(configuration.main().baseSettings().isOwner(BOT_OWNER)).thenReturn(false);

        assertEquals(404, send("GET", AdminRoutes.OVERVIEW).statusCode());
        assertEquals(404, send("GET", AdminRoutes.REPOSITORIES).statusCode());
        assertEquals(404, send("POST", path(AdminRoutes.UPDATE, docs.id())).statusCode());
        assertEquals(
                404, send("DELETE", path(AdminRoutes.REPOSITORY, docs.id())).statusCode());
        assertTrue(data().repositories().byId(docs.id()).isPresent());
        verify(repositories, never()).forceUpdate(any());
    }
}
