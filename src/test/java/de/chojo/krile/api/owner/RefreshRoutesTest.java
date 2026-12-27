/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.owner;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.service.RepoUpdateService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RefreshRoutesTest extends DatabaseTest {
    private Javalin server;
    private RepoUpdateService updates;

    @BeforeEach
    void setUp() {
        updates = mock(RepoUpdateService.class);
        RefreshRoutes routes = new RefreshRoutes(new RefreshHandler(data().repositories(), updates));
        server = Javalin.create(config -> routes.register(config.routes)).start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private int refresh(int id, String token) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + server.port() + "/api/v1/repositories/" + id + "/refresh"))
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }

    @Test
    void theTokenOfTheRepositorySchedulesAnUpdate() throws IOException, InterruptedException {
        Repository repository =
                data().repositories().byId(insertRepository("a")).orElseThrow();
        String token = repository.token().create();

        assertEquals(202, refresh(repository.id(), token));
        verify(updates).schedule(any());
    }

    @Test
    void theTokenOfAnotherRepositoryIsRefused() throws IOException, InterruptedException {
        Repository own = data().repositories().byId(insertRepository("a")).orElseThrow();
        Repository other = data().repositories().byId(insertRepository("b")).orElseThrow();
        String token = other.token().create();

        assertEquals(401, refresh(own.id(), token));
        verify(updates, never()).schedule(any());
    }
}
