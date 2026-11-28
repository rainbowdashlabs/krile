/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import io.javalin.Javalin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApiServiceTest {
    private Javalin server;
    private HttpClient client;

    @BeforeEach
    void setUp() {
        RefreshHandler refresh = mock(RefreshHandler.class);
        when(refresh.refresh("42", "Bearer secret")).thenReturn(RefreshHandler.Answer.SCHEDULED);
        when(refresh.refresh("42", null)).thenReturn(RefreshHandler.Answer.UNAUTHORIZED);
        server = ApiService.create(refresh).start("127.0.0.1", 0);
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> post(String path, String authorization) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .POST(HttpRequest.BodyPublishers.noBody());
        if (authorization != null) request.header("Authorization", authorization);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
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
}
