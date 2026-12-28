/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.publicapi;

import de.chojo.krile.api.ApiService;
import io.javalin.Javalin;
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
import java.util.Collections;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreviewRoutesTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();
    private Javalin server;

    @BeforeEach
    void setUp() {
        server = ApiService.create(Set.of(new PreviewRoutes()), ctx -> {}).start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> send(String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + server.port() + PreviewRoutes.PREVIEW))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode preview(String body) throws IOException, InterruptedException {
        HttpResponse<String> response = send(body);
        assertEquals(200, response.statusCode(), response.body());
        return JSON.readTree(response.body());
    }

    private static String input(String type, String content) {
        return JSON.writeValueAsString(Map.of("type", type, "content", content));
    }

    @Test
    void aTextTagIsSplitIntoItsPages() throws IOException, InterruptedException {
        JsonNode preview = preview(input("TEXT", "One<new_page>Two"));

        assertEquals(2, preview.get("pages").size());
        assertTrue(preview.get("message").isNull());
        assertTrue(preview.get("errors").isEmpty());
    }

    @Test
    void anEmbedTagIsReadBackAsItsMessage() throws IOException, InterruptedException {
        JsonNode preview = preview(input("EMBED", "{\"content\": \"Hi\", \"title\": \"Install\", \"unknown\": 1}"));

        JsonNode message = JSON.readTree(preview.get("message").asString());
        assertEquals("Hi", message.get("content").asString());
        assertEquals("Install", message.get("embeds").get(0).get("title").asString());
        assertTrue(preview.get("pages").isEmpty());
    }

    @Test
    void aComponentsTagIsReadBackAsItsComponents() throws IOException, InterruptedException {
        JsonNode preview = preview(input("COMPONENTS", "{\"components\": [{\"type\": 10, \"content\": \"Hi\"}]}"));

        JsonNode message = JSON.readTree(preview.get("message").asString());
        assertEquals(10, message.get(0).get("type").asInt());
        assertEquals("Hi", message.get(0).get("content").asString());
    }

    @Test
    void aBrokenRuleIsShownWithWhatIsWrong() throws IOException, InterruptedException {
        JsonNode preview = preview(input(
                "COMPONENTS",
                "[{\"type\": 1, \"components\": [{\"type\": 3, \"custom_id\": \"s\", \"options\": []}]}]"));

        assertEquals("invalid-components", preview.get("errors").get("content").asString());
        assertTrue(preview.get("detail").asString().contains("components[0].components[0]"));
        assertTrue(preview.get("message").isNull());
    }

    @Test
    void theMenuOfRelatedTagsTakesRoomOfAComponentsTag() throws IOException, InterruptedException {
        String texts = "[" + String.join(",", Collections.nCopies(36, "{\"type\": 10, \"content\": \"Hi\"}")) + "]";

        assertTrue(preview(input("COMPONENTS", texts)).get("errors").isEmpty());
        JsonNode related =
                preview(JSON.writeValueAsString(Map.of("type", "COMPONENTS", "content", texts, "related", true)));
        assertEquals("too-many", related.get("errors").get("content").asString());
    }

    @Test
    void theContentOfAPreviewIsLimited() throws IOException, InterruptedException {
        String content = "a".repeat(PreviewRoutes.MAX_CONTENT + 1);

        assertEquals(
                "too-long",
                preview(input("TEXT", content)).get("errors").get("content").asString());
    }

    @Test
    void emptyContentIsRequiredAndAMissingTypeIsABadRequest() throws IOException, InterruptedException {
        assertEquals(
                "required",
                preview(input("TEXT", " ")).get("errors").get("content").asString());
        assertEquals(400, send("{\"content\": \"Hi\"}").statusCode());
    }
}
