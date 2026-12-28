/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.repo;

import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentCheckTest {
    private static RawTag tag(TagType type, String text) {
        return new RawTag(
                RawTagMeta.create("big", "big", null, null, null, type, true, null, null, null, null, null),
                new FileMeta("tags/big.json", List.of(), null, null),
                text);
    }

    @Test
    void anEmbedTagOverTheLimitsFailsTheImportWithItsFile() {
        String embeds = "{\"embeds\": [" + String.join(",", Collections.nCopies(11, "{\"title\": \"x\"}")) + "]}";

        ParsingException e = assertThrows(
                ParsingException.class, () -> RawRepository.checkContent(tag(TagType.EMBED, embeds), "tags/big.json"));
        assertTrue(e.getMessage().startsWith("tags/big.json: "));
    }

    @Test
    void anEmbedTagWithinTheLimitsPasses() {
        assertDoesNotThrow(
                () -> RawRepository.checkContent(tag(TagType.EMBED, "{\"title\": \"Fine\"}"), "tags/big.json"));
    }

    @Test
    void textTagsAreNotChecked() {
        assertDoesNotThrow(() -> RawRepository.checkContent(tag(TagType.TEXT, "{ not json"), "tags/big.md"));
    }

    @Test
    void cardPagesAreSplitToFitACard() throws ParsingException {
        RawTag card = new RawTag(
                RawTagMeta.create("big", "big", null, null, null, TagType.TEXT, false, null, "card", null, null, null),
                new FileMeta("tags/big.md", List.of(), null, null),
                "line of text\n".repeat(400));

        List<String> pages = card.splitText();
        assertEquals(2, pages.size());
        assertTrue(pages.stream().allMatch(page -> page.length() <= RawTag.CARD_PAGE));
        assertTrue(pages.getFirst().length() > RawTag.PLAIN_PAGE);
        assertDoesNotThrow(() -> RawRepository.checkContent(card, "tags/big.md"));
    }

    @Test
    void plainPagesKeepTheirLength() {
        RawTag plain = new RawTag(
                RawTagMeta.create("big", "big", null, null, null, TagType.TEXT, false, null, null, null, null, null),
                new FileMeta("tags/big.md", List.of(), null, null),
                "line of text\n".repeat(400));

        List<String> pages = plain.splitText();
        assertEquals(3, pages.size());
        assertTrue(pages.stream().allMatch(page -> page.length() <= RawTag.PLAIN_PAGE));
    }

    @Test
    void aCardPageThatDoesNotFitFailsTheImportWithItsFile() {
        RawTag card = new RawTag(
                RawTagMeta.create("big", "big", null, null, null, TagType.TEXT, false, null, "card", null, null, null),
                new FileMeta("tags/big.md", List.of(), null, null),
                "x".repeat(RawTag.CARD_PAGE + 1));

        ParsingException e =
                assertThrows(ParsingException.class, () -> RawRepository.checkContent(card, "tags/big.md"));
        assertTrue(e.getMessage().startsWith("tags/big.md: "));
    }
}
