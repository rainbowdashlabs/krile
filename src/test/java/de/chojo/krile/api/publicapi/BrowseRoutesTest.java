/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.publicapi;

import de.chojo.krile.api.ApiService;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.service.Ownership;
import io.javalin.Javalin;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.restaction.CacheRestAction;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.StreamSupport;

import static de.chojo.krile.data.BrowseFixtures.TagFixture;
import static de.chojo.krile.data.BrowseFixtures.hidden;
import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.own;
import static de.chojo.krile.data.BrowseFixtures.tags;
import static de.chojo.krile.data.BrowseFixtures.unlisted;
import static de.chojo.krile.data.BrowseFixtures.views;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BrowseRoutesTest extends DatabaseTest {
    private static final long OWNER = 42L;
    private static final long GONE = 43L;
    private static final long BOT_OWNER = 45L;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();
    private final WebSession session = mock(WebSession.class);
    private final Sessions sessions = mock(Sessions.class);
    private Javalin server;
    private ShardManager shardManager;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ShardManager shardManager = mock(ShardManager.class, RETURNS_DEEP_STUBS);
        User owner = mock(User.class);
        when(owner.getId()).thenReturn(String.valueOf(OWNER));
        when(owner.getEffectiveName()).thenReturn("Nora");
        when(owner.getEffectiveAvatarUrl()).thenReturn("https://cdn.example.com/avatar.png");
        when(shardManager.getUserById(anyLong())).thenReturn(null);
        when(shardManager.retrieveUserById(OWNER).complete()).thenReturn(owner);
        CacheRestAction<User> gone = mock(CacheRestAction.class);
        ErrorResponseException unknown = mock(ErrorResponseException.class);
        when(gone.complete()).thenThrow(unknown);
        when(shardManager.retrieveUserById(GONE)).thenReturn(gone);
        this.shardManager = shardManager;
        when(sessions.current(any())).thenReturn(Optional.empty());
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().baseSettings().isOwner(BOT_OWNER)).thenReturn(true);
        BrowseRoutes routes = new BrowseRoutes(
                data().browse(),
                data().repositories(),
                data().categories(),
                new OwnerDirectory(() -> shardManager),
                sessions,
                new Ownership(configuration),
                language -> (key, entries) -> key);
        server = ApiService.create(Set.of(routes), ctx -> {}).start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> send(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = send(path);
        assertEquals(200, response.statusCode(), response.body());
        return JSON.readTree(response.body());
    }

    private static List<String> texts(JsonNode array, String field) {
        return StreamSupport.stream(array.spliterator(), false)
                .map(node -> node.get(field).asString())
                .toList();
    }

    private static String repository(Repository repository) {
        return BrowseRoutes.REPOSITORY + "?identifier="
                + encoded(repository.identifier().toString());
    }

    private static String encoded(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @Test
    void searchesRepositoriesByTheirFilters() throws IOException, InterruptedException {
        listed("docs", "Docs", "English", "Minecraft");
        listed("other", "Other", "German", "Discord");
        unlisted("secret");

        JsonNode page = get(BrowseRoutes.REPOSITORIES + "?category=minecraft&language=english");

        assertEquals(List.of("github:krile/docs"), texts(page.get("entries"), "identifier"));
        assertEquals(1, page.get("total").asInt());
        assertEquals(0, page.get("page").asInt());
        assertEquals(20, page.get("size").asInt());
        assertEquals(2, get(BrowseRoutes.REPOSITORIES).get("total").asInt());
    }

    @Test
    void anUnknownCategoryMatchesNothing() throws IOException, InterruptedException {
        listed("docs", "Docs", "English", "Minecraft");

        assertEquals(
                0,
                get(BrowseRoutes.REPOSITORIES + "?category=unknown")
                        .get("total")
                        .asInt());
        assertEquals(
                0, get(BrowseRoutes.TAGS + "?category=unknown").get("total").asInt());
    }

    @Test
    void invalidPagesAreBadRequests() throws IOException, InterruptedException {
        assertEquals(400, send(BrowseRoutes.REPOSITORIES + "?page=-1").statusCode());
        assertEquals(400, send(BrowseRoutes.REPOSITORIES + "?size=51").statusCode());
        assertEquals(400, send(BrowseRoutes.TAGS + "?page=first").statusCode());
    }

    @Test
    void featuredRepositoriesArePublic() throws IOException, InterruptedException {
        listed("docs", "Docs", "English");
        unlisted("secret");

        JsonNode featured = get(BrowseRoutes.FEATURED);

        assertEquals(List.of("github:krile/docs"), texts(featured.get("popular"), "identifier"));
        assertEquals(List.of("github:krile/docs"), texts(featured.get("random"), "identifier"));
    }

    @Test
    void anUnlistedRepositoryShowsItsPage() throws IOException, InterruptedException {
        Repository secret = unlisted("secret");
        secret.meta().owners().replace(List.of(OWNER, GONE));
        tags(secret, TagFixture.of("install", "Install"));

        JsonNode detail = get(repository(secret));

        assertEquals(
                "github:krile/secret",
                detail.get("repository").get("identifier").asString());
        assertEquals(1, detail.get("repository").get("tags").asInt());
        assertEquals(
                "2026-12-01T10:00:00Z", detail.get("repository").get("updated").asString());
        assertEquals("github", detail.get("platform").asString());
        assertTrue(detail.get("link").asString().startsWith("https://github.com/krile/secret"));
        assertFalse(detail.get("listed").asBoolean());
        assertEquals(List.of("Nora"), texts(detail.get("owners"), "name"));
        assertTrue(detail.get("invite").isNull());
    }

    private void loggedInAs(long userId) {
        when(session.userId()).thenReturn(userId);
        when(sessions.current(any())).thenReturn(Optional.of(session));
    }

    @Test
    void aPrivateRepositoryIsNotFoundForOthers() throws IOException, InterruptedException {
        Repository secret = hidden("secret");
        own(secret, OWNER);
        tags(secret, TagFixture.of("install", "Install"));
        String tag = repository(secret).replace(BrowseRoutes.REPOSITORY, BrowseRoutes.TAG) + "&tag=install";
        String tags = repository(secret).replace(BrowseRoutes.REPOSITORY, BrowseRoutes.REPOSITORY_TAGS);

        assertEquals(404, send(repository(secret)).statusCode());
        assertEquals(404, send(tag).statusCode());
        assertEquals(404, send(tags).statusCode());
        loggedInAs(GONE);
        assertEquals(404, send(repository(secret)).statusCode());
    }

    @Test
    void aPrivateRepositoryShowsToItsOwnersAndBotOwners() throws IOException, InterruptedException {
        Repository secret = hidden("secret");
        own(secret, OWNER);
        tags(secret, TagFixture.of("install", "Install"));
        String tag = repository(secret).replace(BrowseRoutes.REPOSITORY, BrowseRoutes.TAG) + "&tag=install";

        loggedInAs(OWNER);
        assertEquals(
                "github:krile/secret",
                get(repository(secret)).get("repository").get("identifier").asString());
        assertEquals("install", get(tag).get("tagId").asString());
        loggedInAs(BOT_OWNER);
        assertEquals(200, send(repository(secret)).statusCode());
    }

    @Test
    void searchesLeaveOutPrivateRepositories() throws IOException, InterruptedException {
        hidden("secret");
        listed("docs", "Docs", "English");

        JsonNode found = get(BrowseRoutes.REPOSITORIES);

        assertEquals(List.of("github:krile/docs"), texts(found.get("entries"), "identifier"));
    }

    @Test
    void ownersAreLookedUpOnceAndFailuresAreSkipped() throws IOException, InterruptedException {
        Repository docs = listed("docs", "Docs", "English");
        docs.meta().owners().replace(List.of(OWNER, 44L));
        when(shardManager.retrieveUserById(44L)).thenThrow(new IllegalStateException("rate limited"));

        get(repository(docs));
        JsonNode detail = get(repository(docs));

        assertEquals(List.of("Nora"), texts(detail.get("owners"), "name"));
        verify(shardManager.retrieveUserById(OWNER), times(1)).complete();
    }

    @Test
    void anUnlistedRepositoryMarksItsTags() throws IOException, InterruptedException {
        Repository secret = unlisted("secret");
        tags(secret, TagFixture.of("install", "Install"));

        JsonNode tag = get(repository(secret).replace(BrowseRoutes.REPOSITORY, BrowseRoutes.TAG) + "&tag=install");

        assertFalse(tag.get("listed").asBoolean());
    }

    @Test
    void missingRepositoriesAndTagsAreNotFound() throws IOException, InterruptedException {
        Repository docs = listed("docs", "Docs", "English");
        String unknown = encoded("github:krile/unknown");

        assertEquals(
                404, send(BrowseRoutes.REPOSITORY + "?identifier=" + unknown).statusCode());
        assertEquals(404, send(BrowseRoutes.REPOSITORY + "?identifier=nonsense").statusCode());
        assertEquals(404, send(BrowseRoutes.REPOSITORY).statusCode());
        assertEquals(
                404,
                send(BrowseRoutes.REPOSITORY_TAGS + "?identifier=" + unknown).statusCode());
        assertEquals(
                404,
                send(BrowseRoutes.TAG + "?identifier=" + unknown + "&tag=install")
                        .statusCode());
        assertEquals(
                404,
                send(repository(docs).replace(BrowseRoutes.REPOSITORY, BrowseRoutes.TAG) + "&tag=missing")
                        .statusCode());
        assertEquals(404, send("/api/v1/suggestions/colour").statusCode());
    }

    @Test
    void listsTheTagsOfARepository() throws IOException, InterruptedException {
        Repository docs = listed("docs", "Docs", "English");
        tags(docs, TagFixture.of("setup", "Setup"), TagFixture.of("install", "Install"));

        String path = repository(docs).replace(BrowseRoutes.REPOSITORY, BrowseRoutes.REPOSITORY_TAGS);

        assertEquals(List.of("Install", "Setup"), texts(get(path), "tag"));
        assertEquals(List.of("Setup"), texts(get(path + "&search=set"), "tag"));
    }

    @Test
    void searchesTagsAndShowsOne() throws IOException, InterruptedException {
        Repository docs = listed("docs", "Docs", "English");
        tags(docs, new TagFixture("install", "Install", "How to install", List.of("setup"), List.of("Guide")));
        int id = docs.tags().byTagId("install").orElseThrow().id();
        views(id, 1L, 4);

        JsonNode found = get(BrowseRoutes.TAGS + "?name=" + encoded("setup") + "&category=guide");
        assertEquals(List.of("Install"), texts(found.get("entries"), "tag"));

        JsonNode tag = get(repository(docs).replace(BrowseRoutes.REPOSITORY, BrowseRoutes.TAG) + "&tag=install");
        assertEquals("install", tag.get("tagId").asString());
        assertEquals("TEXT", tag.get("type").asString());
        assertEquals(List.of("How to install"), texts(tag.get("pages")));
        assertEquals(List.of("setup"), texts(tag.get("aliases")));
        assertEquals(List.of("guide"), texts(tag.get("categories")));
        assertEquals(List.of("Krile"), texts(tag.get("authors")));
        assertEquals(4, tag.get("views").asLong());
        assertEquals("github:krile/docs", tag.get("identifier").asString());
        assertTrue(tag.get("listed").asBoolean());
        assertTrue(tag.get("link").asString().endsWith("install.md"));
    }

    @Test
    void aCardShowsItsGalleryAndThumbnail() throws IOException, InterruptedException {
        Repository docs = listed("docs", "Docs", "English");
        CardMeta look = new CardMeta(
                TagLayout.CARD,
                null,
                List.of(new GalleryImage("https://example.com/one.png", "One")),
                "https://example.com/logo.png");
        tags(docs, look, TagFixture.of("install", "Install"));

        JsonNode tag = get(repository(docs).replace(BrowseRoutes.REPOSITORY, BrowseRoutes.TAG) + "&tag=install");
        assertTrue(tag.get("image").isNull());
        assertEquals(
                "https://example.com/one.png",
                tag.get("images").get(0).get("url").asString());
        assertEquals("One", tag.get("images").get(0).get("description").asString());
        assertEquals("https://example.com/logo.png", tag.get("thumbnail").asString());
        assertEquals("CARD", tag.get("layout").asString());
        assertEquals(1, tag.get("cards").get("cards").size());
    }

    @Test
    void suggestsFilterValues() throws IOException, InterruptedException {
        listed("docs", "Docs", "English", "Minecraft");

        assertEquals(List.of("minecraft"), texts(get("/api/v1/suggestions/repository-category?value=mine")));
        assertEquals(List.of("English"), texts(get("/api/v1/suggestions/language")));
    }

    private static List<String> texts(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false)
                .map(JsonNode::asString)
                .toList();
    }
}
