/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantTextTest {
    private static final String TEXT = """
            Shared introduction.

            <variant name="Windows">
            Download the installer.
            </variant>

            <variant name="Linux">
            Run the script.
            </variant>
            """;

    private static String refusal(String text) {
        return assertThrows(IllegalArgumentException.class, () -> VariantText.parse(text))
                .getMessage();
    }

    @Test
    void readsTheIntroductionAndTheVariants() {
        VariantText parsed = VariantText.parse(TEXT);

        assertEquals("Shared introduction.", parsed.intro());
        assertEquals(
                List.of(
                        new VariantText.Variant("Windows", "Download the installer."),
                        new VariantText.Variant("Linux", "Run the script.")),
                parsed.variants());
        assertEquals(1, parsed.indexOf("linux"));
        assertEquals(-1, parsed.indexOf("macOS"));
    }

    @Test
    void knowsATextWithVariantsEvenWhenAMarkerIsMalformed() {
        assertTrue(VariantText.has(TEXT));
        assertTrue(VariantText.has("<variant>\nText\n</variant>"));
        assertFalse(VariantText.has("Plain text with a <variant> in a line"));
    }

    @Test
    void refusesMarkersThatBreakARuleWithTheirLine() {
        assertEquals(
                "line 1 of the content: a variant needs a name", refusal("<variant name=\" \">\nText\n</variant>"));
        assertEquals(
                "line 1 of the content: a variant starts with <variant name=\"…\">",
                refusal("<variant>\nText\n</variant>"));
        assertEquals(
                "line 2 of the content: variants can not be nested",
                refusal("<variant name=\"A\">\n<variant name=\"B\">"));
        assertEquals("line 1 of the content: the variant \"A\" is never closed", refusal("<variant name=\"A\">\nText"));
        assertEquals("line 2 of the content: </variant> closes no variant", refusal("Text\n</variant>"));
        assertEquals(
                "line 1 of the content: the variant \"A\" is empty", refusal("<variant name=\"A\">\n\n</variant>"));
        assertEquals(
                "line 4 of the content: the variant \"a\" is named twice",
                refusal("<variant name=\"A\">\nOne\n</variant>\n<variant name=\"a\">\nTwo\n</variant>"));
        assertEquals(
                "line 4 of the content: text after a variant belongs into a variant or above the first one",
                refusal("<variant name=\"A\">\nOne\n</variant>\nLost text"));
    }

    @Test
    void refusesTooManyVariantsAndTooLongNames() {
        StringBuilder many = new StringBuilder();
        for (int index = 0; index <= VariantText.MAX_VARIANTS; index++) {
            many.append("<variant name=\"V").append(index).append("\">\nText\n</variant>\n");
        }
        assertTrue(refusal(many.toString()).contains("at most 25 variants"));
        String name = "x".repeat(VariantText.MAX_NAME + 1);
        assertTrue(refusal("<variant name=\"" + name + "\">\nText\n</variant>").contains("at most"));
    }

    @Test
    void markersInACodeBlockAreText() {
        String shown = "Write it like this:\n```md\n<variant name=\"A\">\n</variant>\n```";

        assertFalse(VariantText.has(shown));
        VariantText parsed = VariantText.parse(shown + "\n<variant name=\"B\">\nB\n</variant>");
        assertEquals(shown, parsed.intro());
        assertEquals(List.of(new VariantText.Variant("B", "B")), parsed.variants());
        assertTrue(VariantText.has("```inline```\n<variant name=\"A\">\nA\n</variant>"));
    }

    @Test
    void aMalformedClosingLineIsNamedAsSuch() {
        assertEquals(
                "line 3 of the content: a variant ends with </variant> on a line of its own",
                refusal("<variant name=\"A\">\nText\n</variant> x"));
    }
}
