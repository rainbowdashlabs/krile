/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import de.chojo.krile.tagimport.tag.parsing.EmbedContent.InvalidEmbeds;
import de.chojo.krile.tagimport.tag.parsing.EmbedContent.Problem;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EmbedContentTest {
    private static String embeds(int count, String description) {
        String embed = "{\"description\": \"%s\"}".formatted(description);
        return "{\"embeds\": [" + String.join(",", Collections.nCopies(count, embed)) + "]}";
    }

    private static Problem problem(String json) {
        return assertThrows(InvalidEmbeds.class, () -> EmbedContent.parse(json)).problem();
    }

    @Test
    void readsTheEmbedsAndTheirText() throws InvalidEmbeds {
        EmbedContent.Embeds embeds = EmbedContent.parse(
                "{\"content\": \"Hello\", \"embeds\": [{\"title\": \"One\"}, {\"title\": \"Two\"}]}");

        assertEquals(2, embeds.embeds().size());
        assertEquals("Hello", embeds.text());
    }

    @Test
    void aSingleEmbedObjectIsOneEmbed() throws InvalidEmbeds {
        assertEquals(1, EmbedContent.parse("{\"title\": \"One\"}").embeds().size());
    }

    @Test
    void tenEmbedsFitElevenDoNot() throws InvalidEmbeds {
        assertEquals(10, EmbedContent.parse(embeds(10, "x")).embeds().size());
        assertEquals(Problem.TOO_MANY, problem(embeds(11, "x")));
    }

    @Test
    void moreThanSixThousandCharactersOverAllEmbedsAreTooLong() throws InvalidEmbeds {
        EmbedContent.parse(embeds(2, "x".repeat(3000)));
        assertEquals(Problem.TOO_LONG, problem(embeds(2, "x".repeat(3001))));
    }

    @Test
    void twoThousandCharactersOfTextFit() throws InvalidEmbeds {
        assertEquals(
                2000,
                EmbedContent.parse("{\"content\": \"%s\", \"embeds\": []}".formatted("x".repeat(2000)))
                        .text()
                        .length());
    }

    @Test
    void noEmbedsAndNoTextIsInvalid() {
        assertEquals(Problem.INVALID, problem("{\"embeds\": []}"));
    }

    @Test
    void textAloneIsEnough() throws InvalidEmbeds {
        assertEquals(
                0,
                EmbedContent.parse("{\"content\": \"hi\", \"embeds\": []}")
                        .embeds()
                        .size());
    }

    @Test
    void moreThanTwoThousandCharactersOfTextAreTooLong() {
        assertEquals(
                Problem.TOO_LONG,
                problem("{\"content\": \"%s\", \"embeds\": [{\"title\": \"One\"}]}".formatted("x".repeat(2001))));
    }

    @Test
    void brokenJsonIsInvalid() {
        assertEquals(Problem.INVALID, problem("{\"embeds\": ["));
    }
}
