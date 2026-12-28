/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import de.chojo.krile.tagimport.tag.RawTag;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TagCardTest {
    @Test
    void aCardHoldsTheTextTheFooterAndTheButtonsInItsAccentColour() {
        Button info = Button.secondary("tag_info:1", "❔");

        Container card = TagCard.card("Hello", 0x7f5af0, "-# github:krile/tags", List.of(info));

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
        Container card = TagCard.card("Hello", null, "", List.of());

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
        Container card = TagCard.card("Hello", null, "x".repeat(TagCard.FOOTER_ROOM + 50), List.of());

        assertEquals(
                TagCard.FOOTER_ROOM,
                assertInstanceOf(TextDisplay.class, card.getComponents().get(2))
                        .getContent()
                        .length());
    }

    @Test
    void aPageFitsACardUpToItsLength() {
        assertDoesNotThrow(() -> TagCard.check("x".repeat(RawTag.CARD_PAGE)));
        assertThrows(IllegalArgumentException.class, () -> TagCard.check("x".repeat(RawTag.CARD_PAGE + 1)));
    }
}
