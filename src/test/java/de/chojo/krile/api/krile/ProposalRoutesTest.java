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
import de.chojo.krile.data.access.ProposalData;
import de.chojo.krile.data.access.TagRevisionData;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Ownership;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.krile.KrileTagService;
import de.chojo.krile.service.krile.ProposalService;
import de.chojo.krile.service.report.ReportService;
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
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProposalRoutesTest extends DatabaseTest {
    private static final long OWNER = 111111111111111111L;
    private static final long ALICE = 222222222222222222L;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String NEW_TAG = """
            {"kind": "CREATE", "message": "please add", "tag": {"id": "install", "name": "Install", "type": "TEXT",
             "enhanceMarkdown": true, "content": "Run it"}}""";

    private final HttpClient client = HttpClient.newHttpClient();
    private final WebSession session = mock(WebSession.class);
    private final Sessions sessions = mock(Sessions.class);
    private final ShardManager shardManager = mock(ShardManager.class);
    private final User alice = mock(User.class);
    private Javalin server;
    private int repositoryId;

    @BeforeEach
    void setUp() {
        as(ALICE);
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().api().url()).thenReturn("https://krile.example");
        TagCommandService tagCommands = mock(TagCommandService.class);
        OwnerService owners = new OwnerService(
                data().repositories(), new Ownership(configuration), configuration, data().guilds(), tagCommands);
        when(shardManager.retrieveUserById(anyLong())).thenReturn(null);
        when(alice.getId()).thenReturn(String.valueOf(ALICE));
        when(alice.getEffectiveName()).thenReturn("Alice");
        when(alice.getEffectiveAvatarUrl()).thenReturn("https://cdn.example/alice.png");
        when(shardManager.getUserById(ALICE)).thenReturn(alice);
        OwnerDirectory directory = new OwnerDirectory(() -> shardManager);
        KrileTagService tags = new KrileTagService(new TagRevisionData(), data().authors(), tagCommands);
        ProposalRoutes routes = new ProposalRoutes(
                sessions,
                owners,
                directory,
                data().repositories(),
                new ProposalService(new ProposalData(), tags, mock(ReportService.class), configuration),
                new Editors(directory, data().authors()),
                language -> (key, entries) -> key);
        AccessCheck check = new AccessCheck(sessions, mock(GuildAccess.class), owners, configuration);
        server = ApiService.create(Set.of(routes), check::check).start("127.0.0.1", 0);
        repositoryId = insertKrileRepository("krile", "docs");
        query("INSERT INTO repository_owner(repository_id, user_id) VALUES (?, ?)")
                .single(call().bind(repositoryId).bind(OWNER))
                .insert();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private void as(long userId) {
        when(session.userId()).thenReturn(userId);
        when(sessions.current(any())).thenReturn(Optional.of(session));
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

    private static String proposalsOf(String identifier) {
        return ProposalRoutes.PROPOSALS + "?identifier=" + URLEncoder.encode(identifier, StandardCharsets.UTF_8);
    }

    private String review(String route, int proposalId) {
        return route.replace("{" + AccessCheck.REPOSITORY_PARAM + "}", String.valueOf(repositoryId))
                .replace("{" + ProposalRoutes.PROPOSAL_PARAM + "}", String.valueOf(proposalId));
    }

    private int propose() throws IOException, InterruptedException {
        HttpResponse<String> response = send("POST", proposalsOf("krile:krile/docs"), NEW_TAG);
        assertEquals(201, response.statusCode(), response.body());
        return JSON.readTree(response.body()).get("id").asInt();
    }

    @Test
    void aLoggedOutVisitorProposesNothing() throws IOException, InterruptedException {
        when(sessions.current(any())).thenReturn(Optional.empty());

        assertEquals(401, send("POST", proposalsOf("krile:krile/docs"), NEW_TAG).statusCode());
        assertEquals(401, send("GET", ProposalRoutes.PROPOSALS, "").statusCode());
    }

    @Test
    void aUserProposesByIdentifierAndSeesTheirProposal() throws IOException, InterruptedException {
        int id = propose();

        JsonNode mine = JSON.readTree(send("GET", ProposalRoutes.PROPOSALS, "").body());
        assertEquals(1, mine.size());
        assertEquals(id, mine.get(0).get("id").asInt());
        assertEquals("krile:krile/docs", mine.get(0).get("repository").asString());
        assertEquals("OPEN", mine.get(0).get("status").asString());
        assertEquals(
                404, send("POST", proposalsOf("krile:krile/unknown"), NEW_TAG).statusCode());
        assertEquals(404, send("POST", ProposalRoutes.PROPOSALS, NEW_TAG).statusCode());
    }

    @Test
    void aProposedCardIsPreviewedAsItsCards() throws IOException, InterruptedException {
        String card = """
                {"id": "card", "name": "Card", "type": "TEXT", "accent": "#7f5af0", "content": "Hi"}""";
        String path =
                ProposalRoutes.PREVIEW + "?identifier=" + URLEncoder.encode("krile:krile/docs", StandardCharsets.UTF_8);

        HttpResponse<String> preview = send("POST", path, card);

        assertEquals(200, preview.statusCode(), preview.body());
        assertEquals(1, JSON.readTree(preview.body()).get("cards").get("cards").size());
    }

    @Test
    void aPrivateRepositoryIsNotFoundForProposals() throws IOException, InterruptedException {
        query("INSERT INTO repository_meta(repository_id, visibility) VALUES (?, 'PRIVATE')")
                .single(call().bind(repositoryId))
                .insert();

        assertEquals(404, send("POST", proposalsOf("krile:krile/docs"), NEW_TAG).statusCode());
        assertEquals(
                404,
                send("GET", ProposalRoutes.BASE + "?identifier=krile:krile/docs&tag=install", "")
                        .statusCode());
    }

    @Test
    void onlyOwnersReviewProposals() throws IOException, InterruptedException {
        int id = propose();

        assertEquals(404, send("GET", review(ProposalRoutes.REVIEWS, id), "").statusCode());
        assertEquals(404, send("POST", review(ProposalRoutes.ACCEPT, id), "{}").statusCode());
        assertEquals(404, send("POST", review(ProposalRoutes.REJECT, id), "{}").statusCode());
    }

    @Test
    void anOwnerReviewsAndAcceptsAProposal() throws IOException, InterruptedException {
        int id = propose();
        as(OWNER);

        JsonNode listed = JSON.readTree(
                send("GET", review(ProposalRoutes.REVIEWS, id), "").body());
        assertEquals(1, listed.size());
        assertEquals("Alice", listed.get(0).get("author").get("name").asString());
        JsonNode reviewed =
                JSON.readTree(send("GET", review(ProposalRoutes.REVIEW, id), "").body());
        assertEquals("Run it", reviewed.get("proposed").get("content").asString());
        assertEquals(204, send("POST", review(ProposalRoutes.ACCEPT, id), "{}").statusCode());

        HttpResponse<String> again = send("POST", review(ProposalRoutes.ACCEPT, id), "{}");
        assertEquals(409, again.statusCode());
        assertEquals("proposal-closed", JSON.readTree(again.body()).get("code").asString());
    }

    @Test
    void theAuthorWithdrawsTheirProposal() throws IOException, InterruptedException {
        int id = propose();
        String withdraw =
                ProposalRoutes.WITHDRAW.replace("{" + ProposalRoutes.PROPOSAL_PARAM + "}", String.valueOf(id));

        as(OWNER);
        assertEquals(404, send("POST", withdraw, "").statusCode());
        as(ALICE);
        assertEquals(204, send("POST", withdraw, "").statusCode());
        assertEquals(409, send("POST", withdraw, "").statusCode());
    }
}
