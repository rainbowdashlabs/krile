/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.tagimport.tag.RawTag;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.mediagallery.MediaGallery;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TagCardTest {
    @Test
    void aCardHoldsTheTextTheFooterAndTheButtonsInItsAccentColour() {
        Button info = Button.secondary("tag_info:1", "❔");

        Container card =
                TagCard.card("Hello", new CardMeta(TagLayout.CARD, 0x7f5af0), 0, "-# github:krile/tags", List.of(info));

        assertEquals(0x7f5af0, card.getAccentColorRaw());
        assertEquals(4, card.getComponents().size());
        assertEquals(
                "Hello",
                assertInstanceOf(TextDisplay.class, card.getComponents().get(0)).getContent());
        assertInstanceOf(Separator.class, card.getComponents().get(1));
        assertEquals(
                "-# github:krile/tags",
                assertInstanceOf(TextDisplay.class, card.getComponents().get(2)).getContent());
        assertEquals(
                List.of(info),
                assertInstanceOf(ActionRow.class, card.getComponents().get(3)).getButtons());
    }

    @Test
    void aCardWithoutFooterOrButtonsHoldsOnlyItsText() {
        Container card = TagCard.card("Hello", CARD, 0, "", List.of());

        assertNull(card.getAccentColorRaw());
        assertEquals(1, card.getComponents().size());
    }

    @Test
    void theFooterNamesTheRepository() {
        assertEquals("-# github:krile/tags", TagCard.footer("github:krile/tags"));
        assertEquals("", TagCard.footer(""));
    }

    @Test
    void aLongFooterIsCutToItsRoom() {
        Container card = TagCard.card("Hello", CARD, 0, "x".repeat(TagCard.FOOTER_ROOM + 50), List.of());

        assertEquals(
                TagCard.FOOTER_ROOM,
                assertInstanceOf(TextDisplay.class, card.getComponents().get(2))
                        .getContent()
                        .length());
    }

    @Test
    void aPageFitsACardUpToItsLength() {
        assertDoesNotThrow(() -> TagCard.check(List.of("x".repeat(RawTag.CARD_PAGE)), CARD));
        assertThrows(
                IllegalArgumentException.class,
                () -> TagCard.check(List.of("short", "x".repeat(RawTag.CARD_PAGE + 1)), CARD));
    }

    @Test
    void aFullCardStaysWithinTheComponentLimit() {
        CardMeta full = new CardMeta(
                TagLayout.CARD,
                0x7f5af0,
                Collections.nCopies(GalleryImage.MAX_IMAGES, new GalleryImage("https://example.com/a.png", "A")),
                "https://example.com/logo.png");

        assertDoesNotThrow(() -> TagCard.check(List.of("x".repeat(RawTag.CARD_PAGE), "y"), full));
    }

    private static final CardMeta CARD = new CardMeta(TagLayout.CARD, null);

    @Test
    void aThumbnailSitsBesideTheTextOnEveryPage() {
        CardMeta meta = new CardMeta(TagLayout.CARD, null, List.of(), "https://example.com/logo.png");

        for (int page : List.of(0, 1)) {
            Section section = assertInstanceOf(
                    Section.class,
                    TagCard.card("Hello", meta, page, "", List.of())
                            .getComponents()
                            .get(0));
            assertEquals(
                    "https://example.com/logo.png",
                    section.getAccessory().asThumbnail().getUrl());
            assertEquals(
                    "Hello",
                    section.getContentComponents().get(0).asTextDisplay().getContent());
        }
    }

    @Test
    void theGalleryFollowsTheTextOnTheFirstPageOnly() {
        CardMeta meta = new CardMeta(
                TagLayout.CARD,
                null,
                List.of(
                        new GalleryImage("https://example.com/one.png", null),
                        new GalleryImage("https://example.com/two.png", "Two")),
                null);

        MediaGallery gallery = assertInstanceOf(
                MediaGallery.class,
                TagCard.card("Hello", meta, 0, "", List.of()).getComponents().get(1));
        assertEquals(
                List.of("https://example.com/one.png", "https://example.com/two.png"),
                gallery.getItems().stream().map(item -> item.getUrl()).toList());
        assertEquals("Two", gallery.getItems().get(1).getDescription());
        assertEquals(
                1, TagCard.card("Hello", meta, 1, "", List.of()).getComponents().size());
    }

    @Test
    void aStepShowsItsProgressItsTitleAndTheRepository() {
        assertEquals(
                "-# ▰▰▱▱▱ Step 2 of 5 · Download the plugin\n-# github:krile/tags",
                TagCard.stepFooter(1, 5, "Step 2 of 5", "Intro\n## Download the plugin\nGet it.", "github:krile/tags"));
        assertEquals("-# ▰▱ Step 1 of 2", TagCard.stepFooter(0, 2, "Step 1 of 2", "No heading", ""));
    }

    @Test
    void theProgressBarHasAtMostTenSegments() {
        assertEquals("▰▰▰▰▰▱▱▱▱▱", TagCard.progressBar(9, 20));
        assertEquals("▰▰▰▰▰▰▰▰▰▰", TagCard.progressBar(19, 20));
        assertEquals("▰▱▱", TagCard.progressBar(0, 3));
    }

    @Test
    void theTitleOfAStepIsItsFirstHeadingCutToItsRoom() {
        assertEquals(Optional.of("Install"), TagCard.title("text\n# Install\n## Later"));
        assertEquals(Optional.empty(), TagCard.title("#hashtag\nplain"));
        assertEquals(
                Optional.of("Install Java"),
                TagCard.title("Run this:\n```sh\n# install java\napt install\n```\n## Install Java"));
        assertEquals(80, TagCard.title("# " + "x".repeat(200)).orElseThrow().length());
    }

    @Test
    void eachVariantIsCheckedBelowTheIntroduction() {
        List<TagVariant> variants =
                List.of(new TagVariant("A", "short"), new TagVariant("B", "x".repeat(RawTag.CARD_PAGE)));

        assertDoesNotThrow(() -> TagCard.check(List.of("Intro"), List.of(new TagVariant("A", "short")), CARD));
        assertThrows(IllegalArgumentException.class, () -> TagCard.check(List.of("Intro"), variants, CARD));
    }
}
