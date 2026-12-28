/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.publicapi;

import de.chojo.krile.api.ApiService;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.Links;
import de.chojo.krile.configuration.elements.WebTheme;
import de.chojo.krile.data.DatabaseTest;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InstanceRoutesTest extends DatabaseTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private Javalin server;

    @BeforeEach
    void setUp() {
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().api().theme()).thenReturn(new WebTheme());
        when(configuration.main().links()).thenReturn(new Links());
        server = ApiService.create(Set.of(new InstanceRoutes(configuration)), ctx -> {})
                .start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private String get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return response.body();
    }

    @Test
    void theThemePolicyHasTheDefaults() throws IOException, InterruptedException {
        assertEquals(
                "{\"defaultTheme\":\"ember\",\"enabledThemes\":[],\"allowUserTheme\":true}", get(InstanceRoutes.THEME));
    }

    @Test
    void unsetLinksAreNull() throws IOException, InterruptedException {
        assertEquals(
                "{\"docs\":\"https://docs.chojo.dev/krile\","
                        + "\"invite\":\"https://discord.com/oauth2/authorize?client_id=1126568385732419615&scope=bot&permissions=274877959168\","
                        + "\"support\":null,"
                        + "\"privacy\":\"https://docs.chojo.dev/krile/privacy\","
                        + "\"tos\":\"https://docs.chojo.dev/krile/tos\"}",
                get(InstanceRoutes.LINKS));
    }
}
