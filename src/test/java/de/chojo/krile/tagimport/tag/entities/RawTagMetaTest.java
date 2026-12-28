/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.entities;

import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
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

    @Test
    void tagsArePlainUnlessTheyAskForACard() throws ParsingException {
        assertEquals(CardMeta.PLAIN, parse("alias: [i]\n").card());
        assertEquals(CardMeta.PLAIN, RawTagMeta.createDefault("install").card());
    }

    @Test
    void readsTheCardLayoutAndItsAccent() throws ParsingException {
        RawTagMeta meta = parse("layout: card\naccent: \"#7F5AF0\"\n");

        assertEquals(TagLayout.CARD, meta.card().layout());
        assertEquals(0x7f5af0, meta.card().accent());
    }

    @Test
    void anAccentAloneAsksForACard() throws ParsingException {
        assertTrue(parse("accent: \"#7f5af0\"\n").card().isCard());
    }

    @Test
    void refusesAnAccentOnAPlainTag() {
        assertThrows(ParsingException.class, () -> parse("layout: plain\naccent: \"#7f5af0\"\n"));
    }

    @Test
    void refusesACardForATagThatIsNotText() {
        assertThrows(ParsingException.class, () -> parse("type: EMBED\nlayout: card\n"));
        assertThrows(ParsingException.class, () -> parse("type: COMPONENTS\naccent: \"#7f5af0\"\n"));
    }

    @Test
    void refusesAnInvalidLayoutOrColour() {
        assertThrows(ParsingException.class, () -> parse("layout: banner\n"));
        assertThrows(ParsingException.class, () -> parse("accent: purple\n"));
    }

    @Test
    void theRepositoryAccentOnlyReachesCardsWithoutTheirOwn() throws ParsingException {
        assertEquals(
                0x123456,
                parse("layout: card\n").withDefaultAccent(0x123456).card().accent());
        assertEquals(
                0x7f5af0,
                parse("accent: \"#7f5af0\"\n")
                        .withDefaultAccent(0x123456)
                        .card()
                        .accent());
        assertEquals(
                CardMeta.PLAIN,
                parse("alias: [i]\n").withDefaultAccent(0x123456).card());
    }
}
