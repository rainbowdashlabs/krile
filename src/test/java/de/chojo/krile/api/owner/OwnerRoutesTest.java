/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.owner;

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
import de.chojo.krile.service.UpdateCooldown;
import io.javalin.Javalin;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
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
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.own;
import static de.chojo.krile.data.BrowseFixtures.use;
import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OwnerRoutesTest extends DatabaseTest {
    private static final long OWNER = 42L;
    private static final long GUILD = 10L;
    private static final long CHANNEL = 1234567890123456789L;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();
    private Javalin server;
    private RepositoryService repositories;
    private TagCommandService tagCommands;
    private Configuration configuration;
    private TextChannel channel;

    @BeforeEach
    void setUp() {
        WebSession session = mock(WebSession.class);
        when(session.userId()).thenReturn(OWNER);
        Sessions sessions = mock(Sessions.class);
        when(sessions.current(any())).thenReturn(Optional.of(session));
        configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().repositories().minCheck()).thenReturn(30);
        when(configuration.main().api().enabled()).thenReturn(true);
        when(configuration.main().api().url()).thenReturn("https://krile.example");
        repositories = mock(RepositoryService.class);
        tagCommands = mock(TagCommandService.class);
        OwnerService owners = new OwnerService(
                data().repositories(), new Ownership(configuration), configuration, data().guilds(), tagCommands);
        ShardManager shardManager = mock(ShardManager.class);
        when(shardManager.getGuildById(anyLong())).thenReturn(null);
        Guild guild = mock(Guild.class);
        when(guild.getName()).thenReturn("Krile Lounge");
        channel = mock(TextChannel.class, RETURNS_DEEP_STUBS);
        when(channel.getName()).thenReturn("updates");
        when(channel.canTalk()).thenReturn(true);
        when(channel.getGuild().getSelfMember().hasPermission(channel, Permission.MESSAGE_EMBED_LINKS))
                .thenReturn(true);
        doReturn(null)
                .when(guild)
                .getChannelById(org.mockito.ArgumentMatchers.eq(GuildMessageChannel.class), anyLong());
        doReturn(channel).when(guild).getChannelById(GuildMessageChannel.class, CHANNEL);
        when(shardManager.getGuildById(GUILD)).thenReturn(guild);
        OwnerRoutes routes = new OwnerRoutes(sessions, data().owners(), owners, repositories, () -> shardManager);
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

    private JsonNode list() throws IOException, InterruptedException {
        HttpResponse<String> response = send("GET", OwnerRoutes.OWNED);
        assertEquals(200, response.statusCode(), response.body());
        return JSON.readTree(response.body());
    }

    private static String path(String route, @Nullable Object repositoryId) {
        return route.replace("{repositoryId}", String.valueOf(repositoryId));
    }

    @Test
    void listsTheOwnRepositoriesWithTheGuildTheyReportTo() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        own(docs, OWNER);
        own(listed("foreign", "Foreign", "English"), 7L);
        query("UPDATE repository_meta SET guild_id = ? WHERE repository_id = ?")
                .single(call().bind(GUILD).bind(docs.id()))
                .update();
        query("INSERT INTO guild_settings(guild_id, report_channel) VALUES (?, ?)")
                .single(call().bind(GUILD).bind(CHANNEL))
                .insert();

        JsonNode owned = list();

        assertEquals(1, owned.size());
        JsonNode entry = owned.get(0);
        assertEquals("github:krile/docs", entry.get("identifier").asString());
        assertEquals(String.valueOf(GUILD), entry.at("/guild/id").asString());
        assertEquals("Krile Lounge", entry.at("/guild/name").asString());
        assertEquals("updates", entry.at("/guild/reportChannel").asString());
        assertTrue(entry.at("/guild/canPost").asBoolean());
        assertFalse(entry.get("token").asBoolean());
    }

    @Test
    void createsShowsAndRevokesAToken() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        own(docs, OWNER);

        HttpResponse<String> created = send("POST", path(OwnerRoutes.TOKEN, docs.id()));
        assertEquals(201, created.statusCode(), created.body());
        JsonNode token = JSON.readTree(created.body());
        assertFalse(token.get("token").asString().isBlank());
        assertEquals(
                "https://krile.example/api/v1/repositories/" + docs.id() + "/refresh",
                token.get("url").asString());
        assertTrue(list().get(0).get("token").asBoolean());

        assertEquals(204, send("DELETE", path(OwnerRoutes.TOKEN, docs.id())).statusCode());
        assertEquals(409, send("DELETE", path(OwnerRoutes.TOKEN, docs.id())).statusCode());
    }

    @Test
    void schedulesAnUpdateAndShowsTheCooldown() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        own(docs, OWNER);

        assertEquals(202, send("POST", path(OwnerRoutes.UPDATE, docs.id())).statusCode());
        verify(repositories).requestUpdate(any());

        doThrow(new UpdateCooldown(Instant.now(), 30)).when(repositories).requestUpdate(any());
        HttpResponse<String> refused = send("POST", path(OwnerRoutes.UPDATE, docs.id()));
        assertEquals(429, refused.statusCode());
        assertEquals(
                "update-cooldown", JSON.readTree(refused.body()).get("code").asString());
    }

    @Test
    void deletesTheRepositoryAndUpdatesTheGuildsUsingIt() throws Exception {
        Repository docs = listed("docs", "Docs", "English");
        own(docs, OWNER);
        use(docs, GUILD);

        assertEquals(
                204, send("DELETE", path(OwnerRoutes.REPOSITORY, docs.id())).statusCode());

        assertTrue(data().repositories().byId(docs.id()).isEmpty());
        verify(tagCommands).repositoryDeleted(List.of(GUILD));
    }

    @Test
    void refusesEveryRepositoryRouteForAForeignOrUnknownRepository() throws Exception {
        Repository foreign = listed("foreign", "Foreign", "English");
        own(foreign, 7L);

        for (Object id : List.of(foreign.id(), 999_999, "x")) {
            assertEquals(404, send("POST", path(OwnerRoutes.UPDATE, id)).statusCode());
            assertEquals(404, send("POST", path(OwnerRoutes.TOKEN, id)).statusCode());
            assertEquals(404, send("DELETE", path(OwnerRoutes.TOKEN, id)).statusCode());
            assertEquals(404, send("DELETE", path(OwnerRoutes.REPOSITORY, id)).statusCode());
        }
        assertTrue(data().repositories().byId(foreign.id()).isPresent());
        verify(repositories, never()).requestUpdate(any());
    }

    private void reportTo(Repository repository, long guildId) {
        query("UPDATE repository_meta SET guild_id = ? WHERE repository_id = ?")
                .single(call().bind(guildId).bind(repository.id()))
                .update();
    }

    @Test
    void showsWhyReportsOfARepositoryDoNotArrive() throws Exception {
        Repository unset = listed("unset", "Unset", "English");
        Repository missing = listed("missing", "Missing", "English");
        Repository noChannel = listed("nochannel", "No channel", "English");
        own(unset, OWNER);
        own(missing, OWNER);
        own(noChannel, OWNER);
        reportTo(missing, 20L);
        reportTo(noChannel, GUILD);

        JsonNode owned = list();

        assertTrue(entry(owned, "github:krile/unset").get("guild").isNull());
        JsonNode krileMissing = entry(owned, "github:krile/missing").get("guild");
        assertEquals("20", krileMissing.get("id").asString());
        assertTrue(krileMissing.get("name").isNull());
        JsonNode channelMissing = entry(owned, "github:krile/nochannel").get("guild");
        assertEquals("Krile Lounge", channelMissing.get("name").asString());
        assertTrue(channelMissing.get("reportChannel").isNull());
        assertFalse(channelMissing.get("canPost").asBoolean());

        data().guilds().reportChannel(GUILD, CHANNEL);
        when(channel.canTalk()).thenReturn(false);
        JsonNode muted = entry(list(), "github:krile/nochannel").get("guild");
        assertEquals("updates", muted.get("reportChannel").asString());
        assertFalse(muted.get("canPost").asBoolean());
    }

    private static JsonNode entry(JsonNode owned, String identifier) {
        for (JsonNode entry : owned) {
            if (entry.get("identifier").asString().equals(identifier)) return entry;
        }
        throw new AssertionError("No entry for " + identifier);
    }

    @Test
    void aBotOwnerGetsNotFoundForAnUnknownRepository() throws Exception {
        when(configuration.main().baseSettings().isOwner(OWNER)).thenReturn(true);

        assertEquals(404, send("POST", path(OwnerRoutes.UPDATE, 999_999)).statusCode());
        assertEquals(404, send("POST", path(OwnerRoutes.TOKEN, 999_999)).statusCode());
        assertEquals(404, send("DELETE", path(OwnerRoutes.TOKEN, 999_999)).statusCode());
        assertEquals(404, send("DELETE", path(OwnerRoutes.REPOSITORY, 999_999)).statusCode());
        verify(repositories, never()).requestUpdate(any());
        verify(tagCommands, never()).repositoryDeleted(any());
    }
}
