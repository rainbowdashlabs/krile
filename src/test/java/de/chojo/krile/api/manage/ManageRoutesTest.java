/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.manage;

import de.chojo.krile.api.ApiService;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.GuildAccess;
import de.chojo.krile.api.auth.GuildAccess.AdministratedGuild;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.GuildSettingsService;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.RepositoryService;
import de.chojo.krile.service.UpdateCooldown;
import de.chojo.krile.tagimport.ImportStep;
import io.javalin.Javalin;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.jspecify.annotations.Nullable;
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
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static de.chojo.krile.data.BrowseFixtures.TagFixture;
import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.tags;
import static de.chojo.krile.data.BrowseFixtures.views;
import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ManageRoutesTest extends DatabaseTest {
    private static final long GUILD = 10L;
    private static final long CHANNEL = 1234567890123456789L;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();
    private Javalin server;
    private RepositoryService repositories;
    private GuildAccess access;
    private Guild guild;
    private ManageRoutes routes;
    private Configuration configuration;
    private Sessions sessions;

    @BeforeEach
    void setUp() {
        sessions = mock(Sessions.class);
        when(sessions.current(any())).thenReturn(Optional.of(mock(WebSession.class)));
        access = mock(GuildAccess.class);
        repositories = mock(RepositoryService.class);
        configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().repositories().minCheck()).thenReturn(30);
        when(configuration.main().links().invite()).thenReturn("https://discord.com/oauth2/authorize?client_id=1");
        guild = guild();
        ShardManager shardManager = mock(ShardManager.class);
        when(shardManager.getGuildById(anyLong())).thenReturn(null);
        when(shardManager.getGuildById(GUILD)).thenReturn(guild);
        routes = new ManageRoutes(
                sessions,
                access,
                data().manage(),
                data().guilds(),
                repositories,
                new GuildSettingsService(data().guilds()),
                configuration,
                () -> shardManager);
        server = ApiService.create(Set.of(routes), ctx -> {}).start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private static Guild guild() {
        Guild guild = mock(Guild.class, RETURNS_DEEP_STUBS);
        when(guild.getIdLong()).thenReturn(GUILD);
        when(guild.getId()).thenReturn(String.valueOf(GUILD));
        when(guild.getName()).thenReturn("Krile Lounge");
        when(guild.getIconUrl()).thenReturn(null);
        Category category = mock(Category.class);
        when(category.getId()).thenReturn("5");
        when(category.getName()).thenReturn("Info");
        TextChannel text = mock(TextChannel.class, RETURNS_DEEP_STUBS);
        when(text.getId()).thenReturn(String.valueOf(CHANNEL));
        when(text.getIdLong()).thenReturn(CHANNEL);
        when(text.getName()).thenReturn("updates");
        when(text.getParentCategoryId()).thenReturn("5");
        when(text.getGuild()).thenReturn(guild);
        when(text.canTalk()).thenReturn(true);
        when(guild.getSelfMember().hasPermission(text, Permission.MESSAGE_EMBED_LINKS))
                .thenReturn(true);
        when(guild.getCategories()).thenReturn(List.of(category));
        when(guild.getTextChannels()).thenReturn(List.of(text));
        when(guild.getNewsChannels()).thenReturn(List.of());
        doReturn(null).when(guild).getChannelById(eq(GuildMessageChannel.class), anyLong());
        doReturn(text).when(guild).getChannelById(GuildMessageChannel.class, CHANNEL);
        return guild;
    }

    private static void link(Repository repository, int priority) {
        query("INSERT INTO guild_repository(guild_id, repository_id, priority) VALUES (?, ?, ?)")
                .single(call().bind(GUILD).bind(repository.id()).bind(priority))
                .insert();
    }

    private HttpResponse<String> send(String method, String path, @Nullable String body)
            throws IOException, InterruptedException {
        HttpRequest.BodyPublisher publisher =
                body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, publisher)
                .header("Content-Type", "application/json")
                .header(AccessCheck.CLIENT_HEADER, "web")
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = send("GET", path, null);
        assertEquals(200, response.statusCode(), response.body());
        return JSON.readTree(response.body());
    }

    private static String path(String route) {
        return route.replace("{guildId}", String.valueOf(GUILD));
    }

    private static String repositoryPath(String route, int repositoryId) {
        return path(route).replace("{repositoryId}", String.valueOf(repositoryId));
    }

    @Test
    void listsTheAdministratedGuildsWithAnInviteWhereKrileIsMissing() throws Exception {
        when(access.administrated(any()))
                .thenReturn(List.of(
                        new AdministratedGuild("10", "Krile Lounge", "abc", true),
                        new AdministratedGuild("20", "Elsewhere", null, false)));

        JsonNode guilds = get(ManageRoutes.GUILDS);

        assertEquals(2, guilds.size());
        assertEquals(
                "https://cdn.discordapp.com/icons/10/abc.png",
                guilds.get(0).get("iconUrl").asString());
        assertTrue(guilds.get(0).get("invite").isNull());
        assertTrue(guilds.get(1).get("iconUrl").isNull());
        assertEquals(
                "https://discord.com/oauth2/authorize?client_id=1&guild_id=20&disable_guild_select=true",
                guilds.get(1).get("invite").asString());
    }

    @Test
    void showsTheGuildWithItsChannelsAndRefusesAnUnknownOne() throws Exception {
        JsonNode detail = get(path(ManageRoutes.GUILD));

        assertEquals("Krile Lounge", detail.get("name").asString());
        assertTrue(detail.get("reportChannel").isNull());
        assertEquals("CATEGORY", detail.get("channels").get(0).get("kind").asString());
        assertEquals(
                String.valueOf(CHANNEL), detail.get("channels").get(1).get("id").asString());
        assertEquals("5", detail.get("channels").get(1).get("parent").asString());
        assertEquals(
                404,
                send("GET", ManageRoutes.GUILD.replace("{guildId}", "99"), null).statusCode());
    }

    @Test
    void setsAndDisablesTheReportChannel() throws Exception {
        String body = "{\"channelId\": \"" + CHANNEL + "\"}";
        assertEquals(204, send("PUT", path(ManageRoutes.REPORT_CHANNEL), body).statusCode());
        assertEquals(
                String.valueOf(CHANNEL),
                get(path(ManageRoutes.GUILD)).get("reportChannel").asString());

        assertEquals(
                204, send("DELETE", path(ManageRoutes.REPORT_CHANNEL), null).statusCode());
        assertTrue(get(path(ManageRoutes.GUILD)).get("reportChannel").isNull());

        assertEquals(
                404,
                send("PUT", path(ManageRoutes.REPORT_CHANNEL), "{\"channelId\": \"77\"}")
                        .statusCode());
        assertEquals(
                400,
                send("PUT", path(ManageRoutes.REPORT_CHANNEL), "{\"channelId\": \"x\"}")
                        .statusCode());
        assertEquals(400, send("PUT", path(ManageRoutes.REPORT_CHANNEL), "null").statusCode());
    }

    @Test
    void streamsTheStepsOfAnAddAndEndsWithTheRepository() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        Identifier identifier = Identifier.parse("github:krile/docs").orElseThrow();
        when(repositories.identifier("github:krile/docs")).thenReturn(identifier);
        when(repositories.add(any(), eq(identifier), any())).thenAnswer(invocation -> {
            Consumer<ImportStep> progress = invocation.getArgument(2);
            progress.accept(ImportStep.RESOLVING);
            progress.accept(ImportStep.CLONING);
            link(docs, 1);
            return docs;
        });

        HttpResponse<String> response =
                send("POST", path(ManageRoutes.REPOSITORIES), "{\"source\": \" github:krile/docs \"}");

        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/x-ndjson"));
        List<JsonNode> lines =
                Arrays.stream(response.body().split("\n")).map(JSON::readTree).toList();
        assertEquals(3, lines.size());
        assertEquals("RESOLVING", lines.get(0).get("step").asString());
        assertEquals("CLONING", lines.get(1).get("step").asString());
        assertEquals(
                "github:krile/docs", lines.get(2).at("/repository/identifier").asString());
    }

    @Test
    void endsAFailedAddWithItsErrorAndRefusesAnEmptySourceBeforeStreaming() throws Exception {
        Identifier identifier = Identifier.parse("github:krile/docs").orElseThrow();
        when(repositories.identifierOfUrl("https://github.com/krile/docs")).thenReturn(identifier);
        when(repositories.add(any(), eq(identifier), any())).thenThrow(new Refusal(RefusalCode.REPOSITORY_IMPORT));

        HttpResponse<String> failed =
                send("POST", path(ManageRoutes.REPOSITORIES), "{\"source\": \"https://github.com/krile/docs\"}");
        assertEquals(200, failed.statusCode());
        assertEquals(
                "repository-import",
                JSON.readTree(failed.body().strip()).at("/error/code").asString());

        HttpResponse<String> empty = send("POST", path(ManageRoutes.REPOSITORIES), "{\"source\": \" \"}");
        assertEquals(400, empty.statusCode());
        verify(repositories, never()).identifier(any());
    }

    @Test
    void ordersTheRepositoriesAndRefusesAnotherSet() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        Repository faq = listed("faq", "FAQ", "English");
        link(docs, 2);
        link(faq, 1);

        String order = "{\"repositories\": [" + faq.id() + ", " + docs.id() + "]}";
        assertEquals(204, send("PUT", path(ManageRoutes.ORDER), order).statusCode());
        JsonNode ordered = get(path(ManageRoutes.REPOSITORIES));
        assertEquals("github:krile/faq", ordered.get(0).get("identifier").asString());
        assertEquals(2, ordered.get(0).get("priority").asInt());

        String partial = "{\"repositories\": [" + docs.id() + "]}";
        assertEquals(400, send("PUT", path(ManageRoutes.ORDER), partial).statusCode());
        assertEquals(400, send("PUT", path(ManageRoutes.ORDER), "{}").statusCode());
        assertEquals(400, send("PUT", path(ManageRoutes.ORDER), "null").statusCode());
    }

    @Test
    void removesAndUpdatesOnlyALinkedRepository() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        Repository foreign = listed("foreign", "Foreign", "English");
        link(docs, 1);

        assertEquals(
                404,
                send("DELETE", repositoryPath(ManageRoutes.REPOSITORY, foreign.id()), null)
                        .statusCode());
        assertEquals(
                204,
                send("DELETE", repositoryPath(ManageRoutes.REPOSITORY, docs.id()), null)
                        .statusCode());
        verify(repositories).remove(eq(guild), any());

        assertEquals(
                202,
                send("POST", repositoryPath(ManageRoutes.UPDATE, docs.id()), null)
                        .statusCode());
        doThrow(new UpdateCooldown(Instant.now(), 30)).when(repositories).requestUpdate(any());
        assertEquals(
                429,
                send("POST", repositoryPath(ManageRoutes.UPDATE, docs.id()), null)
                        .statusCode());
        assertEquals(
                404,
                send("POST", repositoryPath(ManageRoutes.UPDATE, foreign.id()), null)
                        .statusCode());
    }

    @Test
    void reportsUsageAndSearchesTags() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        tags(docs, TagFixture.of("install", "install"), TagFixture.of("update", "update"));
        link(docs, 1);
        views(docs.tags().byTagId("update").orElseThrow().id(), GUILD, 4);

        JsonNode usage = get(path(ManageRoutes.USAGE));
        assertEquals(1, usage.size());
        assertEquals("update", usage.get(0).get("tag").asString());
        assertEquals(4, usage.get(0).get("views").asLong());

        JsonNode found = get(path(ManageRoutes.TAGS) + "?search=inst");
        assertEquals(1, found.size());
        assertTrue(found.get(0).get("served").asBoolean());
        assertEquals(2, get(path(ManageRoutes.TAGS)).size());
        assertEquals(0, get(path(ManageRoutes.TAGS) + "?search=zzz").size());
    }

    private static final List<String[]> GUILD_ROUTES = List.of(
            new String[] {"GET", ManageRoutes.GUILD},
            new String[] {"GET", ManageRoutes.REPOSITORIES},
            new String[] {"POST", ManageRoutes.REPOSITORIES},
            new String[] {"PUT", ManageRoutes.ORDER},
            new String[] {"DELETE", ManageRoutes.REPOSITORY},
            new String[] {"POST", ManageRoutes.UPDATE},
            new String[] {"PUT", ManageRoutes.REPORT_CHANNEL},
            new String[] {"DELETE", ManageRoutes.REPORT_CHANNEL},
            new String[] {"GET", ManageRoutes.USAGE},
            new String[] {"GET", ManageRoutes.TAGS});

    private static String bodyFor(String method, String route) {
        if (route.equals(ManageRoutes.ORDER)) return "{\"repositories\": []}";
        if (route.equals(ManageRoutes.REPOSITORIES) && method.equals("POST")) return "{\"source\": \"github:a/b\"}";
        if (route.equals(ManageRoutes.REPORT_CHANNEL) && method.equals("PUT"))
            return "{\"channelId\": \"" + CHANNEL + "\"}";
        return null;
    }

    @Test
    void everyGuildRouteRefusesAGuildKrileIsNotIn() throws Exception {
        for (String[] route : GUILD_ROUTES) {
            String target = route[1].replace("{guildId}", "99").replace("{repositoryId}", "1");
            HttpResponse<String> response = send(route[0], target, bodyFor(route[0], route[1]));
            assertEquals(404, response.statusCode(), route[0] + " " + route[1]);
        }
    }

    @Test
    void everyGuildRouteRefusesAUserWhoMayNotManageTheGuild() throws Exception {
        server.stop();
        when(access.mayManage(any(), anyLong(), anyBoolean())).thenReturn(false);
        when(access.administrated(any())).thenReturn(List.of());
        AccessCheck check = new AccessCheck(sessions, access, mock(OwnerService.class), configuration);
        server = ApiService.create(Set.of(routes), check::check).start("127.0.0.1", 0);

        for (String[] route : GUILD_ROUTES) {
            String target = repositoryPath(route[1], 1);
            HttpResponse<String> response = send(route[0], target, bodyFor(route[0], route[1]));
            assertEquals(404, response.statusCode(), route[0] + " " + route[1]);
        }
        assertEquals(200, send("GET", ManageRoutes.GUILDS, null).statusCode());
        verify(repositories, never()).add(any(), any(), any());
    }

    @Test
    void endsAnAddThatFailsAfterItsFirstStepWithAnInternalError() throws Exception {
        Identifier identifier = Identifier.parse("github:krile/docs").orElseThrow();
        when(repositories.identifier("github:krile/docs")).thenReturn(identifier);
        when(repositories.add(any(), eq(identifier), any())).thenAnswer(invocation -> {
            Consumer<ImportStep> progress = invocation.getArgument(2);
            progress.accept(ImportStep.RESOLVING);
            throw new IllegalStateException("database gone");
        });

        HttpResponse<String> response =
                send("POST", path(ManageRoutes.REPOSITORIES), "{\"source\": \"github:krile/docs\"}");

        List<JsonNode> lines =
                Arrays.stream(response.body().split("\n")).map(JSON::readTree).toList();
        assertEquals(2, lines.size());
        assertEquals("RESOLVING", lines.get(0).get("step").asString());
        assertEquals("internal", lines.get(1).at("/error/code").asString());
    }
}
