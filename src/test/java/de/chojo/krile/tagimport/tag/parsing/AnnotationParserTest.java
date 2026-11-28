/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import de.chojo.krile.tagimport.exception.ParsingException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnnotationParserTest {
    @Test
    void findsEveryBlockWithItsLines() throws ParsingException {
        List<AnnotationParser.Block> blocks = AnnotationParser.parse("""
                # Guide

                <!-- tag-start
                tag: install
                alias: [setup]
                -->

                Install it.
                <!-- tag-end -->
                Between the tags.
                <!-- tag-start
                tag: faq
                --->
                Ask away.
                <!-- tag-end --->
                """);

        assertEquals(2, blocks.size());
        AnnotationParser.Block install = blocks.getFirst();
        assertEquals("tag: install\nalias: [setup]\n", install.meta());
        assertEquals("Install it.", install.content());
        assertEquals(3, install.startLine());
        assertEquals(9, install.endLine());
        AnnotationParser.Block faq = blocks.get(1);
        assertEquals("tag: faq\n", faq.meta());
        assertEquals("Ask away.", faq.content());
        assertEquals(11, faq.startLine());
    }

    @Test
    void readsMetaOnTheStartLine() throws ParsingException {
        List<AnnotationParser.Block> blocks =
                AnnotationParser.parse("<!-- tag-start tag: install -->\nInstall it.\n<!-- tag-end -->\n");

        assertEquals(" tag: install ", blocks.getFirst().meta());
        assertEquals("Install it.", blocks.getFirst().content());
    }

    @Test
    void documentsWithoutBlocksHaveNone() throws ParsingException {
        assertTrue(AnnotationParser.parse("# Just docs\n<!-- a comment -->\n").isEmpty());
    }

    private static void assertError(String text, String message) {
        ParsingException error = assertThrows(ParsingException.class, () -> AnnotationParser.parse(text));
        assertEquals(message, error.getMessage());
    }

    @Test
    void reportsBlocksWithoutEnd() {
        assertError("<!-- tag-start tag: a -->\ntext\n", "Line 1: tag-start without tag-end");
    }

    @Test
    void reportsStartCommentsWithoutClose() {
        assertError(
                "<!-- tag-start\ntag: a\n<!-- tag-end -->\n", "Line 3: the tag-start of line 1 is not closed with -->");
    }

    @Test
    void reportsNestedBlocks() {
        assertError(
                "<!-- tag-start tag: a -->\n<!-- tag-start tag: b -->\n<!-- tag-end -->\n<!-- tag-end -->\n",
                "Line 2: tag-start inside the block of line 1, blocks cannot be nested");
    }

    @Test
    void reportsTextAfterTheStartComment() {
        assertError(
                "<!-- tag-start tag: a --> text\n<!-- tag-end -->\n",
                "Line 1: text after the tag-start comment, the tag text starts on the next line");
        assertError(
                "<!-- tag-start\ntag: a\n--> text\n<!-- tag-end -->\n",
                "Line 3: text after the tag-start comment, the tag text starts on the next line");
    }

    @Test
    void countsLinesLikeGit() throws ParsingException {
        List<AnnotationParser.Block> blocks =
                AnnotationParser.parse("intro\r\n<!-- tag-start tag: a -->\r\ntext\r\n<!-- tag-end -->\r\n");

        assertEquals(2, blocks.getFirst().startLine());
        assertEquals("text", blocks.getFirst().content());
    }

    @Test
    void loneCarriageReturnsDoNotStartALine() throws ParsingException {
        List<AnnotationParser.Block> blocks =
                AnnotationParser.parse("a\rb\n<!-- tag-start tag: x -->\ntext\n<!-- tag-end -->\n");

        assertEquals(2, blocks.getFirst().startLine());
    }

    @Test
    void reportsEndWithoutStart() {
        assertError("text\n<!-- tag-end -->\n", "Line 2: tag-end without tag-start");
    }
}
