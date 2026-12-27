/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.entities;

import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.tag.parsing.TagFile;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RawTagMetaTest {
    private static RawTagMeta parse(String yaml) throws ParsingException {
        return RawTagMeta.parse(new TagFile(Optional.of(yaml), "text"), "install", "install");
    }

    @Test
    void readsRelatedTags() throws ParsingException {
        assertEquals(
                List.of("setup", "docs/faq"),
                parse("related:\n  - setup\n  - docs/faq\n").related());
    }

    @Test
    void relatedIsOptional() throws ParsingException {
        assertTrue(parse("alias: [i]\n").related().isEmpty());
        assertTrue(RawTagMeta.createDefault("install").related().isEmpty());
    }

    @Test
    void rejectsTooManyRelatedTags() {
        StringBuilder yaml = new StringBuilder("related:\n");
        for (int i = 0; i <= RawTagMeta.MAX_RELATED; i++)
            yaml.append("  - tag").append(i).append("\n");

        assertThrows(ParsingException.class, () -> parse(yaml.toString()));
    }

    @Test
    void rejectsEmptyEntries() {
        assertThrows(ParsingException.class, () -> parse("related:\n  -\n  - setup\n"));
    }
}
