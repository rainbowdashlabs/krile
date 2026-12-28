/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import de.chojo.krile.tagimport.tag.parsing.ComponentsContent.InvalidComponents;
import de.chojo.krile.tagimport.tag.parsing.ComponentsContent.Problem;
import net.dv8tion.jda.api.components.MessageTopLevelComponentUnion;
import net.dv8tion.jda.api.components.container.Container;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComponentsContentTest {
    private static final String TEXT = "{\"type\": 10, \"content\": \"%s\"}";
    private static final String CARD = """
            [{"type": 17, "accent_color": 5793266, "components": [
              {"type": 10, "content": "# Install"},
              {"type": 9, "components": [{"type": 10, "content": "Download it"}],
               "accessory": {"type": 11, "media": {"url": "https://cdn.example/logo.png"}}},
              {"type": 14, "divider": true, "spacing": 1},
              {"type": 12, "items": [{"media": {"url": "https://cdn.example/shot.png"}}]},
              {"type": 1, "components": [{"type": 2, "style": 5, "label": "Docs", "url": "https://docs.example"}]}
            ]}]""";

    private static String texts(int count) {
        return "[" + String.join(",", Collections.nCopies(count, TEXT.formatted("Hi"))) + "]";
    }

    private static Problem problem(String json, boolean related) {
        return assertThrows(InvalidComponents.class, () -> ComponentsContent.parse(json, related))
                .problem();
    }

    @Test
    void everyAllowedComponentIsRead() throws InvalidComponents {
        List<MessageTopLevelComponentUnion> components = ComponentsContent.parse(CARD, false);

        assertEquals(1, components.size());
        assertTrue(components.getFirst() instanceof Container);
        assertEquals("# Install\nDownload it", ComponentsContent.text(CARD));
    }

    @Test
    void anObjectWithComponentsIsReadLikeAnArray() throws InvalidComponents {
        assertEquals(
                2,
                ComponentsContent.parse("{\"components\": " + texts(2) + "}", false)
                        .size());
    }

    @Test
    void componentsKrileCanNotAnswerAreRefused() {
        String interactive =
                "[{\"type\": 1, \"components\": [{\"type\": 2, \"style\": 1, \"label\": \"A\", \"custom_id\": \"a\"}]}]";
        String select = "[{\"type\": 1, \"components\": [{\"type\": 3, \"custom_id\": \"s\", \"options\": []}]}]";
        String file = "[{\"type\": 13, \"file\": {\"url\": \"attachment://a.txt\"}}]";
        String nestedButton = "[{\"type\": 9, \"components\": [" + TEXT.formatted("Hi")
                + "], \"accessory\": {\"type\": 2, \"style\": 2, \"label\": \"A\", \"custom_id\": \"a\"}}]";

        assertEquals(Problem.INVALID, problem(interactive, false));
        assertEquals(Problem.INVALID, problem(select, false));
        assertEquals(Problem.INVALID, problem(file, false));
        assertEquals(Problem.INVALID, problem(nestedButton, false));
    }

    @Test
    void sectionsRowsAndGalleriesHoldNoMoreThanDiscordTakes() {
        String button = "{\"type\": 2, \"style\": 5, \"label\": \"A\", \"url\": \"https://a.example\"}";
        String image = "{\"media\": {\"url\": \"https://a.example/a.png\"}}";
        String thumbnail = "{\"type\": 11, \"media\": {\"url\": \"https://a.example/a.png\"}}";
        String section = "[{\"type\": 9, \"components\": [%s], \"accessory\": %s}]";
        String row = "[{\"type\": 1, \"components\": [%s]}]";
        String gallery = "[{\"type\": 12, \"items\": [%s]}]";

        assertEquals(
                Problem.TOO_MANY,
                problem(
                        section.formatted(String.join(",", Collections.nCopies(4, TEXT.formatted("A"))), thumbnail),
                        false));
        assertEquals(Problem.TOO_MANY, problem(row.formatted(String.join(",", Collections.nCopies(6, button))), false));
        assertEquals(
                Problem.TOO_MANY, problem(gallery.formatted(String.join(",", Collections.nCopies(11, image))), false));
        assertEquals(Problem.INVALID, problem(row.formatted(""), false));
        assertDoesNotThrow(() -> ComponentsContent.parse(
                section.formatted(String.join(",", Collections.nCopies(3, TEXT.formatted("A"))), thumbnail), false));
        assertDoesNotThrow(() ->
                ComponentsContent.parse(row.formatted(String.join(",", Collections.nCopies(5, button))), false));
        assertDoesNotThrow(() ->
                ComponentsContent.parse(gallery.formatted(String.join(",", Collections.nCopies(10, image))), false));
    }

    @Test
    void contentThatIsNotComponentsIsRefused() {
        assertEquals(Problem.INVALID, problem("not json", false));
        assertEquals(Problem.INVALID, problem("{\"content\": \"Hi\"}", false));
        assertEquals(Problem.INVALID, problem("[]", false));
        assertEquals(Problem.INVALID, problem("[{\"type\": 10}]", false));
        assertEquals(Problem.INVALID, problem("[1]", false));
        assertEquals(Problem.INVALID, problem("[{\"type\": \"x\"}]", false));
        assertEquals(Problem.INVALID, problem("[{\"type\": 2, \"style\": {}}]", false));
    }

    @Test
    void krilesOwnRowsCountAgainstTheComponentLimit() throws InvalidComponents {
        assertEquals(37, ComponentsContent.available(false));
        assertEquals(35, ComponentsContent.available(true));

        assertEquals(37, ComponentsContent.parse(texts(37), false).size());
        assertEquals(Problem.TOO_MANY, problem(texts(38), false));
        assertEquals(35, ComponentsContent.parse(texts(35), true).size());
        assertEquals(Problem.TOO_MANY, problem(texts(36), true));
    }

    @Test
    void nestedComponentsCountAgainstTheLimit() throws InvalidComponents {
        String section = "{\"type\": 9, \"components\": [" + TEXT.formatted("Hi")
                + "], \"accessory\": {\"type\": 11, \"media\": {\"url\": \"https://cdn.example/a.png\"}}}";

        ComponentsContent.parse(container(Collections.nCopies(36, TEXT.formatted("Hi"))), false);
        assertEquals(Problem.TOO_MANY, problem(container(Collections.nCopies(37, TEXT.formatted("Hi"))), false));
        ComponentsContent.parse(container(Collections.nCopies(12, section)), false);
        assertEquals(Problem.TOO_MANY, problem(container(Collections.nCopies(13, section)), false));
    }

    private static String container(List<String> children) {
        return "[{\"type\": 17, \"components\": [" + String.join(",", children) + "]}]";
    }

    @Test
    void textIsLimitedForTheWholeMessage() throws InvalidComponents {
        String half = "a".repeat(2000);
        ComponentsContent.parse("[" + TEXT.formatted(half) + "," + TEXT.formatted(half) + "]", false);

        assertEquals(
                Problem.TOO_LONG,
                problem(
                        "[" + TEXT.formatted(half) + "," + TEXT.formatted(half) + "," + TEXT.formatted("ab") + "]",
                        false));
    }

    @Test
    void unreadableContentHasNoText() {
        assertEquals("", ComponentsContent.text("not json"));
    }
}
