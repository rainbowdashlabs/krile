/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import de.chojo.krile.api.owner.RefreshHandler;
import de.chojo.krile.api.owner.RefreshRoutes;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import io.javalin.Javalin;
import io.javalin.http.UnauthorizedResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApiServiceTest extends DatabaseTest {
    private Javalin server;
    private HttpClient client;

    /**
     * Routes that fail in each of the ways the error handling distinguishes.
     */
    private static final ApiRoutes FAILING = routes -> {
        routes.get("/api/v1/test/refusal", ctx -> {
            throw new Refusal(RefusalCode.REPOSITORY_PARSING, "line 3", null);
        });
        routes.get("/api/v1/test/unauthorized", ctx -> {
            throw new UnauthorizedResponse();
        });
        routes.get("/api/v1/test/crash", ctx -> {
            throw new IllegalStateException("secret detail");
        });
        routes.post("/api/v1/test/body", ctx -> ctx.json(ctx.bodyAsClass(Body.class)));
        routes.get("/api/v1/test/unwritable", ctx -> ctx.json(new Unwritable()));
    };

    private record Body(int value) {}

    /**
     * A response body whose only property fails when it is written.
     */
    public static class Unwritable {
        public String getValue() {
            throw new IllegalStateException("broken");
        }
    }

    @BeforeEach
    void setUp() {
        RefreshHandler refresh = mock(RefreshHandler.class);
        when(refresh.refresh("42", "Bearer secret")).thenReturn(RefreshHandler.Answer.SCHEDULED);
        when(refresh.refresh("42", null)).thenReturn(RefreshHandler.Answer.UNAUTHORIZED);
        server = ApiService.create(Set.of(new RefreshRoutes(refresh), FAILING), ctx -> {})
                .start("127.0.0.1", 0);
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path));
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return send(request(path).GET());
    }

    private HttpResponse<String> post(String path, String authorization) throws IOException, InterruptedException {
        HttpRequest.Builder request = request(path).POST(HttpRequest.BodyPublishers.noBody());
        if (authorization != null) request.header("Authorization", authorization);
        return send(request);
    }

    @Test
    void scheduledRefreshAnswers202() throws IOException, InterruptedException {
        HttpResponse<String> response = post("/api/v1/repositories/42/refresh", "Bearer secret");

        assertEquals(202, response.statusCode());
        assertEquals("{\"status\":\"scheduled\"}", response.body());
    }

    @Test
    void refusedRefreshAnswers401() throws IOException, InterruptedException {
        HttpResponse<String> response = post("/api/v1/repositories/42/refresh", null);

        assertEquals(401, response.statusCode());
        assertEquals("{\"status\":\"unauthorized\"}", response.body());
    }

    @Test
    void unknownPathIsNotFound() throws IOException, InterruptedException {
        HttpResponse<String> response = get("/api/v1/nothing");

        assertEquals(404, response.statusCode());
        assertEquals("{\"code\":\"not-found\"}", response.body());
    }

    @Test
    void refusalKeepsItsStatusCodeAndDetail() throws IOException, InterruptedException {
        HttpResponse<String> response = get("/api/v1/test/refusal");

        assertEquals(422, response.statusCode());
        assertEquals("{\"code\":\"repository-parsing\",\"message\":\"line 3\"}", response.body());
    }

    @Test
    void javalinResponsesMapToTheCodeOfTheirStatus() throws IOException, InterruptedException {
        HttpResponse<String> response = get("/api/v1/test/unauthorized");

        assertEquals(401, response.statusCode());
        assertEquals("{\"code\":\"unauthorized\"}", response.body());
    }

    @Test
    void unexpectedFailuresHideTheirDetail() throws IOException, InterruptedException {
        HttpResponse<String> response = get("/api/v1/test/crash");

        assertEquals(500, response.statusCode());
        assertEquals("{\"code\":\"internal\"}", response.body());
    }

    @Test
    void malformedBodyIsABadRequest() throws IOException, InterruptedException {
        HttpResponse<String> response =
                send(request("/api/v1/test/body").POST(HttpRequest.BodyPublishers.ofString("{\"value\":")));

        assertEquals(400, response.statusCode());
        assertEquals("{\"code\":\"bad-request\"}", response.body());
    }

    @Test
    void unwritableResponseIsAnInternalError() throws IOException, InterruptedException {
        HttpResponse<String> response = get("/api/v1/test/unwritable");

        assertEquals(500, response.statusCode());
        assertEquals("{\"code\":\"internal\"}", response.body());
    }

    @Test
    void servesTheOpenApiDocument() throws IOException, InterruptedException {
        HttpResponse<String> response = get(ApiService.OPENAPI_PATH);

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"/api/v1/repositories/{id}/refresh\""), response.body());
    }
}
