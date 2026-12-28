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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentCheckTest {
    private static RawTag tag(TagType type, String text) {
        return new RawTag(
                RawTagMeta.create("big", "big", null, null, null, type, true, null),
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
}
