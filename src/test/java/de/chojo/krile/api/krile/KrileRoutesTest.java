/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.krile;

import de.chojo.krile.api.ApiService;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.GuildAccess;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.api.publicapi.OwnerDirectory;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.TagRevisionData;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Ownership;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.krile.KrileExportService;
import de.chojo.krile.service.krile.KrileRepositoryService;
import de.chojo.krile.service.krile.KrileTagService;
import io.javalin.Javalin;
import net.dv8tion.jda.api.entities.User;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KrileRoutesTest extends DatabaseTest {
    private static final long OWNER = 111111111111111111L;
    private static final long STRANGER = 222222222222222222L;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String SETTINGS = """
            {"name": "Docs", "description": "Help", "visibility": "PUBLIC", "language": "English",
             "categories": ["help"], "owners": []}""";

    private final List<String> languages = new ArrayList<>();
    private final HttpClient client = HttpClient.newHttpClient();
    private final WebSession session = mock(WebSession.class);
    private final Sessions sessions = mock(Sessions.class);
    private final ShardManager shardManager = mock(ShardManager.class);
    private final User alice = mock(User.class);
    private Javalin server;

    @BeforeEach
    void setUp() {
        when(session.userId()).thenReturn(OWNER);
        when(sessions.current(any())).thenReturn(Optional.of(session));
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().api().url()).thenReturn("https://krile.example");
        TagCommandService tagCommands = mock(TagCommandService.class);
        OwnerService owners = new OwnerService(
                data().repositories(), new Ownership(configuration), configuration, data().guilds(), tagCommands);
        when(shardManager.retrieveUserById(anyLong())).thenReturn(null);
        when(alice.getId()).thenReturn(String.valueOf(STRANGER));
        when(alice.getEffectiveName()).thenReturn("Alice");
        when(alice.getEffectiveAvatarUrl()).thenReturn("https://cdn.example/alice.png");
        when(shardManager.getUserById(STRANGER)).thenReturn(alice);
        OwnerDirectory directory = new OwnerDirectory(() -> shardManager);
        KrileTagService tags = new KrileTagService(new TagRevisionData(), data().authors(), tagCommands);
        KrileRoutes routes = new KrileRoutes(
                sessions,
                owners,
                directory,
                new KrileRepositoryService(configuration, data().repositories()),
                tags,
                new Editors(directory, data().authors()),
                new LookupBudget(),
                new KrileExportService(tags),
                language -> {
                    languages.add(String.valueOf(language));
                    return (key, entries) -> key + ":" + language;
                });
        AccessCheck check = new AccessCheck(sessions, mock(GuildAccess.class), owners, configuration);
        server = ApiService.create(Set.of(routes), check::check).start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> send(String method, String path, String body)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.ofString(body))
                .header(AccessCheck.CLIENT_HEADER, "web")
                .header("Content-Type", "application/json")
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return send("GET", path, "");
    }

    private static String repository(String route, int id) {
        return route.replace("{" + AccessCheck.REPOSITORY_PARAM + "}", String.valueOf(id));
    }

    private static String tag(String route, int id, String tagId) {
        return repository(route, id).replace("{" + KrileRoutes.TAG_PARAM + "}", tagId);
    }

    private static String tagBody(String id, String content) {
        return """
                {"id": "%s", "name": "Name %s", "type": "TEXT", "enhanceMarkdown": true, "content": "%s"}""".formatted(id, id, content);
    }

    private int create(String namespace) throws IOException, InterruptedException {
        HttpResponse<String> created = send("POST", KrileRoutes.REPOSITORIES, """
                {"namespace": "%s", "name": "docs", "settings": %s}""".formatted(namespace, SETTINGS));
        assertEquals(201, created.statusCode(), created.body());
        return JSON.readTree(created.body()).get("id").asInt();
    }

    private static int count(String table) {
        return query("SELECT count(*) AS count FROM " + table)
                .single()
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
    }

    @Test
    void createsARepositoryTheCreatorOwns() throws Exception {
        int id = create("krile");

        JsonNode shown =
                JSON.readTree(get(repository(KrileRoutes.REPOSITORY, id)).body());

        assertEquals("krile:krile/docs", shown.get("identifier").asString());
        assertEquals(
                "https://krile.example/repositories/krile/krile/docs",
                shown.get("url").asString());
        assertEquals("Docs", shown.get("settings").get("name").asString());
        assertEquals(
                String.valueOf(OWNER),
                shown.get("settings").get("owners").get(0).asString());
    }

    @Test
    void aTakenNamespaceAnswersPerFieldAndLeavesNothingBehind() throws Exception {
        create("krile");
        int repositories = count("repository");
        when(session.userId()).thenReturn(STRANGER);

        HttpResponse<String> refused = send("POST", KrileRoutes.REPOSITORIES, """
                {"namespace": "krile", "name": "other", "settings": %s}""".formatted(SETTINGS));

        assertEquals(400, refused.statusCode(), refused.body());
        JsonNode error = JSON.readTree(refused.body());
        assertEquals("invalid-fields", error.get("code").asString());
        assertEquals("taken", error.get("fields").get("namespace").asString());
        assertEquals(repositories, count("repository"));
    }

    @Test
    void creatingARepositoryNeedsALogin() throws Exception {
        when(sessions.current(any())).thenReturn(Optional.empty());

        HttpResponse<String> refused = send("POST", KrileRoutes.REPOSITORIES, """
                {"namespace": "krile", "name": "docs", "settings": %s}""".formatted(SETTINGS));

        assertEquals(401, refused.statusCode(), refused.body());
        assertEquals(0, count("repository"));
    }

    @Test
    void aChangeWithoutItsBaseRevisionIsABadRequest() throws Exception {
        int id = create("krile");
        send("POST", repository(KrileRoutes.TAGS, id), tagBody("install", "First"));

        HttpResponse<String> refused =
                send("PUT", tag(KrileRoutes.TAG, id, "install"), """
                {"tag": %s}""".formatted(tagBody("install", "Second")));

        assertEquals(400, refused.statusCode(), refused.body());
        assertEquals("bad-request", JSON.readTree(refused.body()).get("code").asString());
    }

    @Test
    void anEmptyEntryInAListIsAFieldError() throws Exception {
        int id = create("krile");

        HttpResponse<String> refused = send("POST", repository(KrileRoutes.TAGS, id), """
                {"id": "install", "name": "Install", "aliases": [null], "type": "TEXT", "content": "Hi"}""");

        assertEquals(400, refused.statusCode(), refused.body());
        assertEquals(
                "required",
                JSON.readTree(refused.body()).get("fields").get("aliases.0").asString());
    }

    @Test
    void previewsThePagesOfATagWithoutSavingIt() throws Exception {
        int id = create("krile");

        HttpResponse<String> preview = send("POST", repository(KrileRoutes.PREVIEW, id), tagBody("install", "Hi"));

        assertEquals(200, preview.statusCode(), preview.body());
        assertEquals("Hi", JSON.readTree(preview.body()).get("pages").get(0).asString());
        assertEquals(0, count("tag_revision"));
        assertEquals(
                400,
                send("POST", repository(KrileRoutes.PREVIEW, id), tagBody("install", ""))
                        .statusCode());
    }

    @Test
    void aCardPreviewShowsItsStepsInTheLanguageAskedFor() throws Exception {
        int id = create("krile");
        String steps = """
                {"id": "steps", "name": "Steps", "type": "TEXT", "steps": true, "content": "One<new_page>Two"}""";

        HttpResponse<String> preview = send("POST", repository(KrileRoutes.PREVIEW, id) + "?language=de", steps);

        assertEquals(200, preview.statusCode(), preview.body());
        JsonNode cards = JSON.readTree(preview.body()).get("cards").get("cards");
        assertEquals(2, cards.size());
        assertTrue(cards.get(0).asString().contains("command-tag-step:de"));
        assertTrue(languages.contains("de"));
    }

    @Test
    void anEmbedPreviewHasNoPages() throws Exception {
        int id = create("krile");
        String embed = """
                {"id": "card", "name": "Card", "type": "EMBED", "content": "{\\"title\\": \\"Hi\\"}"}""";

        HttpResponse<String> preview = send("POST", repository(KrileRoutes.PREVIEW, id), embed);

        assertEquals(200, preview.statusCode(), preview.body());
        assertEquals(0, JSON.readTree(preview.body()).get("pages").size());
    }

    @Test
    void theLookupsOfAUserAreLimited() throws Exception {
        int id = create("krile");
        String user = repository(KrileRoutes.USER, id).replace("{" + KrileRoutes.USER_PARAM + "}", "") + STRANGER;

        for (int i = 0; i < LookupBudget.LOOKUPS; i++)
            assertEquals(200, get(user).statusCode());
        HttpResponse<String> refused = get(user);

        assertEquals(429, refused.statusCode());
        assertEquals("rate-limited", JSON.readTree(refused.body()).get("code").asString());
    }

    @Test
    void lookingUpAnExistingOwnerCostsNothing() throws Exception {
        int id = create("krile");
        String user = repository(KrileRoutes.USER, id).replace("{" + KrileRoutes.USER_PARAM + "}", "");
        when(shardManager.getUserById(OWNER)).thenReturn(alice);

        for (int i = 0; i <= LookupBudget.LOOKUPS; i++)
            assertEquals(200, get(user + OWNER).statusCode());

        assertEquals(200, get(user + STRANGER).statusCode());
    }

    @Test
    void looksUpAUserToAddAsOwner() throws Exception {
        int id = create("krile");
        String user = repository(KrileRoutes.USER, id).replace("{" + KrileRoutes.USER_PARAM + "}", "");

        HttpResponse<String> found = get(user + STRANGER);

        assertEquals(200, found.statusCode(), found.body());
        assertEquals("Alice", JSON.readTree(found.body()).get("name").asString());
        assertEquals(404, get(user + "1").statusCode());
        assertEquals(404, get(user + "not-a-number").statusCode());
        when(session.userId()).thenReturn(STRANGER);
        assertEquals(404, get(user + STRANGER).statusCode());
    }

    @Test
    void someoneElsesRepositoryIsNotFound() throws Exception {
        int id = create("krile");
        when(session.userId()).thenReturn(STRANGER);

        assertEquals(404, get(repository(KrileRoutes.REPOSITORY, id)).statusCode());
        assertEquals(
                404,
                send("POST", repository(KrileRoutes.TAGS, id), tagBody("install", "Hi"))
                        .statusCode());
        assertEquals(
                404,
                send("POST", repository(KrileRoutes.PREVIEW, id), tagBody("install", "Hi"))
                        .statusCode());
    }

    @Test
    void aGitRepositoryIsNotFound() throws Exception {
        int id = insertRepository("git");
        query("INSERT INTO repository_owner(repository_id, user_id) VALUES (?, ?)")
                .single(call().bind(id).bind(OWNER))
                .insert();

        assertEquals(404, get(repository(KrileRoutes.REPOSITORY, id)).statusCode());
        assertEquals(
                404,
                send("POST", repository(KrileRoutes.PREVIEW, id), tagBody("install", "Hi"))
                        .statusCode());
        String user = repository(KrileRoutes.USER, id).replace("{" + KrileRoutes.USER_PARAM + "}", "");
        assertEquals(404, get(user + STRANGER).statusCode());
    }

    @Test
    void updatesTheSettingsAndKeepsAnOwner() throws Exception {
        int id = create("krile");
        String guides = SETTINGS.replace("\"Docs\"", "\"Guides\"");

        HttpResponse<String> ownerless = send("PUT", repository(KrileRoutes.REPOSITORY, id), guides);
        assertEquals(400, ownerless.statusCode(), ownerless.body());
        assertEquals(
                "required",
                JSON.readTree(ownerless.body()).get("fields").get("owners").asString());

        HttpResponse<String> updated = send(
                "PUT",
                repository(KrileRoutes.REPOSITORY, id),
                guides.replace("\"owners\": []", "\"owners\": [\"" + OWNER + "\"]"));
        assertEquals(200, updated.statusCode(), updated.body());
        assertEquals(
                "Guides",
                JSON.readTree(get(repository(KrileRoutes.REPOSITORY, id)).body())
                        .get("settings")
                        .get("name")
                        .asString());
    }

    @Test
    void savesATagAndRefusesAChangeFromAnOldRevision() throws Exception {
        int id = create("krile");

        HttpResponse<String> created = send("POST", repository(KrileRoutes.TAGS, id), tagBody("install", "First"));
        assertEquals(201, created.statusCode(), created.body());
        assertEquals(1, JSON.readTree(created.body()).get("revision").asInt());

        String change = """
                {"baseRevision": 1, "tag": %s}""".formatted(tagBody("install", "Second"));
        HttpResponse<String> updated = send("PUT", tag(KrileRoutes.TAG, id, "install"), change);
        assertEquals(200, updated.statusCode(), updated.body());
        assertEquals(2, JSON.readTree(updated.body()).get("revision").asInt());

        HttpResponse<String> stale = send("PUT", tag(KrileRoutes.TAG, id, "install"), change);
        assertEquals(409, stale.statusCode(), stale.body());
        assertEquals("tag-changed", JSON.readTree(stale.body()).get("code").asString());

        JsonNode shown = JSON.readTree(get(tag(KrileRoutes.TAG, id, "install")).body());
        assertEquals("Second", shown.get("tag").get("content").asString());
    }

    @Test
    void anInvalidTagAnswersPerFieldAndStoresNoRevision() throws Exception {
        int id = create("krile");

        HttpResponse<String> refused = send("POST", repository(KrileRoutes.TAGS, id), tagBody("install", ""));

        assertEquals(400, refused.statusCode(), refused.body());
        assertTrue(JSON.readTree(refused.body()).get("fields").has("content"), refused.body());
        assertEquals(0, count("tag_revision"));
    }

    @Test
    void deletesAndRestoresATag() throws Exception {
        int id = create("krile");
        send("POST", repository(KrileRoutes.TAGS, id), tagBody("install", "First"));

        assertEquals(
                204, send("DELETE", tag(KrileRoutes.TAG, id, "install"), "").statusCode());
        assertEquals(404, get(tag(KrileRoutes.TAG, id, "install")).statusCode());
        JsonNode revisions =
                JSON.readTree(get(tag(KrileRoutes.REVISIONS, id, "install")).body());
        assertEquals(2, revisions.size());
        assertTrue(revisions.get(0).get("deleted").asBoolean());

        String restore = tag(KrileRoutes.RESTORE, id, "install").replace("{" + KrileRoutes.REVISION_PARAM + "}", "1");
        HttpResponse<String> restored = send("POST", restore, "");

        assertEquals(200, restored.statusCode(), restored.body());
        assertEquals(3, JSON.readTree(restored.body()).get("revision").asInt());
        assertEquals(
                "First",
                JSON.readTree(get(tag(KrileRoutes.TAG, id, "install")).body())
                        .get("tag")
                        .get("content")
                        .asString());
        assertEquals(
                1, JSON.readTree(get(repository(KrileRoutes.TAGS, id)).body()).size());
    }

    @Test
    void anOwnerDownloadsTheRepositoryAsAnArchive() throws IOException, InterruptedException {
        int id = create("krile");
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + server.port() + repository(KrileRoutes.EXPORT, id)))
                .GET()
                .build();

        HttpResponse<byte[]> archive = client.send(request, HttpResponse.BodyHandlers.ofByteArray());

        assertEquals(200, archive.statusCode());
        assertEquals(
                "application/zip", archive.headers().firstValue("Content-Type").orElse(""));
        assertTrue(
                archive.headers().firstValue("Content-Disposition").orElse("").contains("filename=\"krile-docs.zip\""));
        assertEquals('P', (char) archive.body()[0]);
        when(session.userId()).thenReturn(STRANGER);
        assertEquals(404, get(repository(KrileRoutes.EXPORT, id)).statusCode());
    }
}
