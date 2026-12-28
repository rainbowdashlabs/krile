/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import de.chojo.krile.api.auth.Role;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.sadu.queries.api.transaction.Transaction;
import io.javalin.Javalin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestTransactionTest extends DatabaseTest {
    private static final String INSERT = "INSERT INTO author(name, mail) VALUES (?, 'mail')";

    private final AtomicBoolean committedWork = new AtomicBoolean();
    private final AtomicBoolean boundInSkipped = new AtomicBoolean();
    private final AtomicBoolean boundInRead = new AtomicBoolean();
    private final AtomicBoolean boundAfterwards = new AtomicBoolean();
    private Javalin server;
    private HttpClient client;

    private final ApiRoutes routes = routes -> {
        routes.post(
                "/api/v1/test/two",
                ctx -> {
                    query(INSERT).single(call().bind("first")).insert();
                    query(INSERT).single(call().bind("second")).insert();
                    Transaction.whenCommitted(() -> committedWork.set(true));
                    ctx.status(204);
                },
                Role.ANYONE);
        routes.post(
                "/api/v1/test/refused",
                ctx -> {
                    query(INSERT).single(call().bind("first")).insert();
                    Transaction.whenCommitted(() -> committedWork.set(true));
                    throw new Refusal(RefusalCode.NOT_FOUND);
                },
                Role.ANYONE);
        routes.post(
                "/api/v1/test/failed-statement",
                ctx -> {
                    query(INSERT).single(call().bind("first")).insert();
                    query("INSERT INTO author(name, mail, user_id) VALUES ('x', NULL, NULL)")
                            .single()
                            .insert();
                    ctx.status(204);
                },
                Role.ANYONE);
        routes.post(
                "/api/v1/test/skipped",
                ctx -> {
                    boundInSkipped.set(Transaction.current().isPresent());
                    query(INSERT).single(call().bind("first")).insert();
                    ctx.status(204);
                },
                Role.ANYONE,
                RequestTransaction.SKIP);
        routes.post(
                "/api/v1/test/crash",
                ctx -> {
                    query(INSERT).single(call().bind("first")).insert();
                    throw new IllegalStateException("broken");
                },
                Role.ANYONE);
        routes.post(
                "/api/v1/test/failing-after-commit",
                ctx -> {
                    query(INSERT).single(call().bind("first")).insert();
                    Transaction.whenCommitted(() -> {
                        throw new IllegalStateException("Discord is down");
                    });
                    ctx.status(204);
                },
                Role.ANYONE);
        routes.get(
                "/api/v1/test/read",
                ctx -> {
                    boundInRead.set(Transaction.current().isPresent());
                    ctx.status(204);
                },
                Role.ANYONE);
        routes.after(ctx -> boundAfterwards.set(Transaction.current().isPresent()));
    };

    @BeforeEach
    void setUp() {
        server = ApiService.create(Set.of(routes), ctx -> {}).start("127.0.0.1", 0);
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> post(String path) throws IOException, InterruptedException {
        return send("POST", path);
    }

    private HttpResponse<String> send(String method, String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertFalse(boundAfterwards.get(), "a transaction stayed bound to the thread of " + path);
        return response;
    }

    private static int authors() {
        return query("SELECT count(*) AS count FROM author")
                .single()
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
    }

    @Test
    void aSuccessfulRequestCommitsAndRunsItsWaitingWork() throws IOException, InterruptedException {
        assertEquals(204, post("/api/v1/test/two").statusCode());

        assertEquals(2, authors());
        assertTrue(committedWork.get());
    }

    @Test
    void aRefusedRequestRollsBackAndDropsItsWaitingWork() throws IOException, InterruptedException {
        assertEquals(404, post("/api/v1/test/refused").statusCode());

        assertEquals(0, authors());
        assertFalse(committedWork.get());
    }

    @Test
    void aFailedStatementRollsBackAndAnswersWithAnInternalError() throws IOException, InterruptedException {
        HttpResponse<String> response = post("/api/v1/test/failed-statement");

        assertEquals(500, response.statusCode());
        assertTrue(response.body().contains("\"internal\""), response.body());
        assertEquals(0, authors());
    }

    @Test
    void anUnexpectedExceptionRollsBack() throws IOException, InterruptedException {
        assertEquals(500, post("/api/v1/test/crash").statusCode());

        assertEquals(0, authors());
    }

    @Test
    void failingWorkAfterTheCommitKeepsTheAnswer() throws IOException, InterruptedException {
        assertEquals(204, post("/api/v1/test/failing-after-commit").statusCode());

        assertEquals(1, authors());
    }

    @Test
    void aReadingRequestRunsWithoutATransaction() throws IOException, InterruptedException {
        assertEquals(204, send("GET", "/api/v1/test/read").statusCode());

        assertFalse(boundInRead.get());
    }

    @Test
    void aFailedRequestLeavesTheNextOneOnItsThreadUntouched() throws IOException, InterruptedException {
        for (int i = 0; i < 20; i++) {
            assertEquals(404, post("/api/v1/test/refused").statusCode());
        }

        assertEquals(204, post("/api/v1/test/two").statusCode());

        assertEquals(2, authors());
    }

    @Test
    void aSkippingRouteRunsWithoutATransaction() throws IOException, InterruptedException {
        assertEquals(204, post("/api/v1/test/skipped").statusCode());

        assertFalse(boundInSkipped.get());
        assertEquals(1, authors());
    }
}
