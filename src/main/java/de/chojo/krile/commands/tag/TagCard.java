/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.util.Texts;
import net.dv8tion.jda.api.components.Component;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.container.ContainerChildComponent;
import net.dv8tion.jda.api.components.mediagallery.MediaGallery;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.components.thumbnail.Thumbnail;
import net.dv8tion.jda.api.components.tree.ComponentTree;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.emoji.Emoji;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.github.kaktushose.jdac.message.placeholder.Entry.entry;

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

    /**
     * Components Krile adds below a card at most: a row of paging or step buttons (at most three) and a row with the
     * menu of related tags, or a row with the menu of variants and one with the menu of related tags.
     */
    static final int BELOW_CARD = 6;

    private static final int PROGRESS_SEGMENTS = 10;
    private static final int MAX_TITLE = 80;
    private static final Pattern HEADING = Pattern.compile("^#{1,6}\\s+(.*)$");

    /**
     * The buttons Krile puts into a card it posts, for the check and for previews: delete and info.
     */
    public static final List<Button> SAMPLE_BUTTONS = List.of(
            Button.secondary("delete:0", Emoji.fromUnicode("🗑️")),
            Button.secondary("tag_info:0", Emoji.fromUnicode("❔")));

    private TagCard() {}

    /**
     * The card of one page: the text, beside the thumbnail if there is one, the gallery on the first page, then the
     * footer and the buttons.
     *
     * @param text    the text of the page
     * @param meta    the look of the tag
     * @param page    the page shown, counted from 0
     * @param footer  the footer, or blank for none; longer ones are cut to {@link #FOOTER_ROOM}
     * @param buttons the buttons of the tag, inside the card
     * @return the card
     */
    public static Container card(String text, CardMeta meta, int page, String footer, List<Button> buttons) {
        List<ContainerChildComponent> children = new ArrayList<>();
        TextDisplay display = TextDisplay.of(text);
        String thumbnail = meta.thumbnail();
        children.add(thumbnail == null ? display : Section.of(Thumbnail.fromUrl(thumbnail), display));
        if (page == 0 && !meta.images().isEmpty()) {
            children.add(MediaGallery.of(
                    meta.images().stream().map(GalleryImage::item).toList()));
        }
        if (!footer.isBlank()) {
            children.add(Separator.createDivider(Separator.Spacing.SMALL));
            children.add(TextDisplay.of(fitted(footer)));
        }
        if (!buttons.isEmpty()) children.add(ActionRow.of(buttons));
        return Container.of(children).withAccentColor(meta.accent());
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
     * The footer of a page of a card: its step for a tutorial of several pages, otherwise the repository.
     *
     * @param look       how the tag looks
     * @param page       the page shown, counted from 0
     * @param count      how many pages there are
     * @param text       the text of the page
     * @param repository the identifier of the repository, or blank for a tag of no repository
     * @param texts      the texts in the reader's language
     * @return the footer as small text, or blank when there is nothing to show
     */
    public static String footer(CardMeta look, int page, int count, String text, String repository, Texts texts) {
        if (!look.steps() || count < 2) return footer(repository);
        String label = texts.get("command-tag-step", entry("step", page + 1), entry("count", count));
        return stepFooter(page, count, label, text, repository);
    }

    /**
     * Every card a tag can show, as a preview shows them: each variant below the introduction for a tag with variants,
     * otherwise each page with its footer.
     *
     * @param pages      the pages; for a tag with variants, its introduction
     * @param variants   the variants, empty for none
     * @param look       how the tag looks
     * @param repository the identifier of the repository, or blank for a tag of no repository
     * @param texts      the texts in the reader's language
     * @return the cards in order
     */
    public static List<Container> views(
            List<String> pages, List<TagVariant> variants, CardMeta look, String repository, Texts texts) {
        if (!variants.isEmpty()) {
            String intro = pages.isEmpty() ? "" : pages.getFirst();
            return variants.stream()
                    .map(variant -> card(variant.shown(intro), look, 0, footer(repository), SAMPLE_BUTTONS))
                    .toList();
        }
        List<Container> cards = new ArrayList<>();
        for (int page = 0; page < pages.size(); page++) {
            String text = pages.get(page);
            cards.add(
                    card(text, look, page, footer(look, page, pages.size(), text, repository, texts), SAMPLE_BUTTONS));
        }
        return List.copyOf(cards);
    }

    /**
     * The footer of a step of a tutorial: a progress bar, the step as the reader counts it and the title of the step,
     * then the repository of the tag.
     *
     * @param step       the step shown, counted from 0
     * @param count      how many steps there are
     * @param label      the step and the count as the reader's language writes them, such as "Step 2 of 5"
     * @param page       the text of the step, whose first heading is its title
     * @param repository the identifier of the repository, or blank for a tag of no repository
     * @return the footer as small text
     */
    public static String stepFooter(int step, int count, String label, String page, String repository) {
        String progress = "-# " + progressBar(step, count) + " " + label
                + title(page).map(title -> " · " + title).orElse("");
        String below = footer(repository);
        return below.isBlank() ? progress : progress + "\n" + below;
    }

    /**
     * A bar of at most {@value #PROGRESS_SEGMENTS} segments, filled up to the step shown.
     *
     * @param step  the step shown, counted from 0
     * @param count how many steps there are
     * @return the bar
     */
    static String progressBar(int step, int count) {
        int segments = Math.min(count, PROGRESS_SEGMENTS);
        int filled = (int) Math.ceil((double) segments * (step + 1) / count);
        return "▰".repeat(filled) + "▱".repeat(segments - filled);
    }

    /**
     * The title of a step: its first heading outside code blocks, without the heading marks, so a shell comment in
     * a code block is never taken for one.
     *
     * @param page the text of the step
     * @return the title, cut to {@value #MAX_TITLE} characters, or empty when the step has no heading
     */
    static Optional<String> title(String page) {
        boolean code = false;
        for (String line : page.lines().toList()) {
            if (line.strip().startsWith("```")) {
                code = !code;
                continue;
            }
            if (code) continue;
            Matcher heading = HEADING.matcher(line);
            if (!heading.matches()) continue;
            String title = heading.group(1).strip();
            if (title.isEmpty()) continue;
            return Optional.of(title.length() <= MAX_TITLE ? title : title.substring(0, MAX_TITLE - 1) + "…");
        }
        return Optional.empty();
    }

    /**
     * Checks that every page of a tag fits a message as a card. Each page is built as the bot builds it, with the
     * longest footer and every button Krile adds, and its components and text are counted against Discord's limits,
     * with room for the rows Krile adds below the card.
     *
     * @param pages the text of the pages
     * @param meta  the look of the tag
     * @throws IllegalArgumentException if a page would not fit a message
     */
    public static void check(List<String> pages, CardMeta meta) {
        for (int page = 0; page < pages.size(); page++) checkPage(pages.get(page), meta, page);
    }

    /**
     * Checks that a tag fits a message as a card: each variant below the introduction when the tag has variants, as
     * the first and only page, otherwise every page.
     *
     * @param pages    the text of the pages; for a tag with variants, its introduction
     * @param variants the variants of the tag, empty for none
     * @param meta     the look of the tag
     * @throws IllegalArgumentException if a page or a variant would not fit a message
     */
    public static void check(List<String> pages, List<TagVariant> variants, CardMeta meta) {
        if (variants.isEmpty()) {
            check(pages, meta);
            return;
        }
        String intro = pages.isEmpty() ? "" : pages.getFirst();
        for (TagVariant variant : variants) checkPage(variant.shown(intro), meta, 0);
    }

    private static void checkPage(String text, CardMeta meta, int page) {
        ComponentTree<?> tree =
                ComponentTree.of(List.of(card(text, meta, page, "x".repeat(FOOTER_ROOM), SAMPLE_BUTTONS)));
        int characters = tree.findAll(TextDisplay.class).stream()
                .mapToInt(display -> display.getContent().length())
                .sum();
        if (characters > Message.MAX_CONTENT_LENGTH_COMPONENT_V2) {
            throw new IllegalArgumentException("A page of the card holds %d characters, but at most %d fit."
                    .formatted(text.length(), RawTag.CARD_PAGE));
        }
        int components = tree.findAll(Component.class).size() + BELOW_CARD;
        if (components > Message.MAX_COMPONENT_COUNT_IN_COMPONENT_TREE) {
            throw new IllegalArgumentException("A page of the card needs %d components, but at most %d fit."
                    .formatted(components, Message.MAX_COMPONENT_COUNT_IN_COMPONENT_TREE));
        }
    }

    private static String fitted(String footer) {
        return footer.length() <= FOOTER_ROOM ? footer : footer.substring(0, FOOTER_ROOM - 1) + "…";
    }
}
