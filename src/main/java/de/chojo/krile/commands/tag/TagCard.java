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
import net.dv8tion.jda.api.components.container.ContainerChildComponent;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.entities.Message;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the card of a text tag: one page of text in a container with the tag's accent colour, a small footer with
 * the repository, and the tag's own buttons. Paging buttons and the menu of related tags are added
 * below the card by the message that shows it.
 * <p>
 * The bot and the import's limit check build the card the same way, so a tag that imports can always be shown.
 */
public final class TagCard {
    /**
     * Room the footer may take, so a page and its footer stay within a message.
     */
    public static final int FOOTER_ROOM = Message.MAX_CONTENT_LENGTH_COMPONENT_V2 - RawTag.CARD_PAGE;

    private TagCard() {}

    /**
     * The card of one page.
     *
     * @param text    the text of the page
     * @param accent  the accent colour as RGB, or null for none
     * @param footer  the footer, or blank for none; longer ones are cut to {@link #FOOTER_ROOM}
     * @param buttons the buttons of the tag, inside the card
     * @return the card
     */
    public static Container card(String text, @Nullable Integer accent, String footer, List<Button> buttons) {
        List<ContainerChildComponent> children = new ArrayList<>();
        children.add(TextDisplay.of(text));
        if (!footer.isBlank()) {
            children.add(Separator.createDivider(Separator.Spacing.SMALL));
            children.add(TextDisplay.of(fitted(footer)));
        }
        if (!buttons.isEmpty()) children.add(ActionRow.of(buttons));
        return Container.of(children).withAccentColor(accent);
    }

    /**
     * The footer of a card: the repository of the tag. The page of a paged card is shown by its paging buttons.
     *
     * @param repository the identifier of the repository, or blank for a tag of no repository
     * @return the footer as small text, or blank when there is nothing to show
     */
    public static String footer(String repository) {
        return repository.isBlank() ? "" : "-# " + repository;
    }

    /**
     * Checks that a page fits a card, with room for the footer.
     *
     * @param page the text of the page
     * @throws IllegalArgumentException if the page and a footer would not fit a message
     */
    public static void check(String page) {
        if (page.length() + FOOTER_ROOM > Message.MAX_CONTENT_LENGTH_COMPONENT_V2) {
            throw new IllegalArgumentException("A page of the card holds %d characters, but at most %d fit."
                    .formatted(page.length(), RawTag.CARD_PAGE));
        }
    }

    private static String fitted(String footer) {
        return footer.length() <= FOOTER_ROOM ? footer : footer.substring(0, FOOTER_ROOM - 1) + "…";
    }
}
