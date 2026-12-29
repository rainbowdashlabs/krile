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
import java.util.List;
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
        server = ApiService.create(Set.of(new PreviewRoutes(language -> (key, entries) -> key)), ctx -> {})
                .start("127.0.0.1", 0);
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

    @Test
    void aCardIsShownAsTheComponentsTheBotSends() throws IOException, InterruptedException {
        JsonNode preview = preview(JSON.writeValueAsString(Map.of(
                "type",
                "TEXT",
                "content",
                "## One\nFirst<new_page>## Two\nSecond",
                "steps",
                true,
                "accent",
                "#7f5af0")));

        JsonNode cards = preview.get("cards").get("cards");
        assertEquals(2, cards.size());
        JsonNode container = JSON.readTree(cards.get(1).asString()).get(0);
        assertEquals(17, container.get("type").asInt());
        assertEquals(0x7f5af0, container.get("accent_color").asInt());
        assertTrue(cards.get(1).asString().contains("command-tag-step"));
    }

    @Test
    void theVariantsOfACardAreShownOneByOne() throws IOException, InterruptedException {
        String content = "Intro\n<variant name=\"A\">\nFirst\n</variant>\n<variant name=\"B\">\nSecond\n</variant>";
        JsonNode cards = preview(
                        JSON.writeValueAsString(Map.of("type", "TEXT", "content", content, "defaultVariant", "b")))
                .get("cards");

        assertEquals(2, cards.get("cards").size());
        assertEquals("A", cards.get("variants").get(0).asString());
        assertEquals(1, cards.get("firstVariant").asInt());
        assertTrue(cards.get("cards").get(1).asString().contains("Intro\\n\\nSecond"));
    }

    @Test
    void theFieldsOfACardAreCheckedAsASaveChecksThem() throws IOException, InterruptedException {
        JsonNode errors = preview(JSON.writeValueAsString(Map.of(
                        "type",
                        "TEXT",
                        "content",
                        "Hi",
                        "layout",
                        "PLAIN",
                        "accent",
                        "#7f5af0",
                        "defaultVariant",
                        "A")))
                .get("errors");

        assertEquals("needs-card", errors.get("accent").asString());
        assertEquals("unknown-variant", errors.get("defaultVariant").asString());
        assertTrue(preview(input("TEXT", "Hi")).get("cards").get("cards").isEmpty());
        JsonNode broken = preview(JSON.writeValueAsString(Map.of(
                "type",
                "TEXT",
                "content",
                "Hi",
                "accent",
                "#7f5af0",
                "images",
                List.of(Map.of("url", "http://example.com/a.png")))));
        assertEquals("not-https", broken.get("errors").get("images.0.url").asString());
        assertTrue(broken.get("cards").get("cards").isEmpty());
    }
}
