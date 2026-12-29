/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.entities;

import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.tag.parsing.TagFile;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    private static final GalleryImage ONE = new GalleryImage("https://example.com/one.png", null);

    @Test
    void aGalleryOrAThumbnailAsksForACard() throws ParsingException {
        RawTagMeta gallery = parse("images: [https://example.com/one.png]");
        RawTagMeta thumbnail = parse("thumbnail: https://example.com/logo.png");

        assertEquals(new CardMeta(TagLayout.CARD, null, List.of(ONE), null), gallery.card());
        assertEquals(new CardMeta(TagLayout.CARD, null, List.of(), "https://example.com/logo.png"), thumbnail.card());
    }

    @Test
    void onACardTheSingleImageBecomesAGalleryOfOne() throws ParsingException {
        RawTagMeta card = parse("layout: card\nimage: https://example.com/one.png");

        assertNull(card.image());
        assertEquals(List.of(ONE), card.card().images());
    }

    @Test
    void onAPlainTagTheSingleImageStays() throws ParsingException {
        RawTagMeta plain = parse("image: https://example.com/one.png");

        assertEquals("https://example.com/one.png", plain.image());
        assertEquals(CardMeta.PLAIN, plain.card());
    }

    @Test
    void refusesGalleriesThatCanNotBeShown() {
        assertThrows(ParsingException.class, () -> parse("layout: plain\nimages: [https://example.com/one.png]"));
        assertThrows(ParsingException.class, () -> parse("layout: plain\nthumbnail: https://example.com/logo.png"));
        assertThrows(
                ParsingException.class,
                () -> parse("image: https://example.com/a.png\nimages: [https://example.com/one.png]"));
        assertThrows(ParsingException.class, () -> parse("type: EMBED\nimages: [https://example.com/one.png]"));
        assertThrows(ParsingException.class, () -> parse("thumbnail: logo.png"));
    }

    @Test
    void stepsAskForACard() throws ParsingException {
        assertEquals(
                new CardMeta(TagLayout.CARD, null, List.of(), null, true),
                parse("steps: true").card());
        assertEquals(CardMeta.PLAIN, parse("steps: false").card());
    }

    @Test
    void refusesStepsThatCanNotBeShown() {
        assertThrows(ParsingException.class, () -> parse("layout: plain\nsteps: true"));
        assertThrows(ParsingException.class, () -> parse("type: EMBED\nsteps: true"));
    }

    private static final String VARIANTS =
            "<variant name=\"A\">\nOne\n</variant>\n<variant name=\"B\">\nTwo\n</variant>";

    private static RawTagMeta parse(String yaml, String content) throws ParsingException {
        return RawTagMeta.parse(new TagFile(Optional.ofNullable(yaml), content), "os", "os");
    }

    @Test
    void variantsAskForACardAndKeepTheirDefault() throws ParsingException {
        assertEquals(
                new CardMeta(TagLayout.CARD, null, List.of(), null, false, "B"),
                parse("default: B", VARIANTS).card());
        assertEquals(new CardMeta(TagLayout.CARD, null), parse(null, VARIANTS).card());
    }

    @Test
    void refusesVariantsThatCanNotBeShown() {
        assertThrows(ParsingException.class, () -> parse("layout: plain", VARIANTS));
        assertThrows(ParsingException.class, () -> parse("steps: true", VARIANTS));
        assertThrows(ParsingException.class, () -> parse("default: A", "No variants"));
    }

    @Test
    void theMetaOfABlockKnowsTheVariantsOfItsContent() {
        RawTagMeta meta = RawTagMeta.read("tag: OS\ndefault: B", VARIANTS);

        assertEquals(new CardMeta(TagLayout.CARD, null, List.of(), null, false, "B"), meta.card());
    }

    @Test
    void aWrittenVariantsKeyChangesNothing() throws ParsingException {
        assertEquals(TagLayout.CARD, parse("variants: false", VARIANTS).card().layout());
        assertEquals(CardMeta.PLAIN, parse("variants: true", "No variants").card());
    }
}
