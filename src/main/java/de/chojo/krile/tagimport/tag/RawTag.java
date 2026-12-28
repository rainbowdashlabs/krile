/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag;

import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import de.chojo.krile.tagimport.tag.parsing.VariantText;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static de.chojo.krile.util.Text.splitByLength;
import static de.chojo.krile.util.Text.toDiscordMarkdownAndSplit;

/**
 * A tag as read from a file or a form, before it is stored.
 *
 * @param meta     the meta of the tag
 * @param fileMeta the file the tag comes from
 * @param text     the content of the tag
 */
public record RawTag(RawTagMeta meta, FileMeta fileMeta, String text) {
    /**
     * Longest page of a plain text tag, below Discord's 2000 characters of a message.
     */
    public static final int PLAIN_PAGE = 1990;

    /**
     * Longest page of a card, below the 4000 characters of a Components V2 message, leaving room for its footer.
     */
    public static final int CARD_PAGE = 3800;

    /**
     * The same tag with the default accent colour of its repository, which only a card without its own accent takes.
     *
     * @param accent the default accent colour, or null for none
     * @return the tag with the accent colour applied
     */
    public RawTag withDefaultAccent(@Nullable Integer accent) {
        return new RawTag(meta.withDefaultAccent(accent), fileMeta, text);
    }

    /**
     * Splits the given text by the {@code <new_page>} delimiter and breaks each substring into pages that fit a
     * message: {@value #PLAIN_PAGE} characters for a plain tag, {@value #CARD_PAGE} for a card.
     *
     * @return A list of strings, where each string represents a chunk of the original text.
     */
    public List<String> splitText() {
        return splitText(text, meta);
    }

    public static List<String> splitText(String text, RawTagMeta meta) {
        Optional<VariantText> variants = variantText(text);
        if (variants.isPresent()) return List.of(page(variants.get().intro(), meta));
        return sections(text, meta, 0).stream().flatMap(Collection::stream).toList();
    }

    /**
     * The variants of the tag as Discord shows them.
     *
     * @return the variants, empty for a tag without variants
     */
    public List<TagVariant> variants() {
        return variants(text, meta);
    }

    /**
     * The variants of a text as Discord shows them, each as one page below the introduction.
     *
     * @param text the content of the tag
     * @param meta the meta of the tag
     * @return the variants, empty for a text without variants or with markers that break a rule
     */
    public static List<TagVariant> variants(String text, RawTagMeta meta) {
        return variantText(text)
                .map(parsed -> parsed.variants().stream()
                        .map(variant -> new TagVariant(variant.name(), page(variant.content(), meta)))
                        .toList())
                .orElse(List.of());
    }

    /**
     * Checks the variants of a text: the markers, and that no page break splits them. Whether the introduction with
     * each variant fits one card is left to {@link de.chojo.krile.commands.tag.TagCard#check(List, List, CardMeta)}.
     *
     * @param text the content of the tag
     * @throws IllegalArgumentException if a variant rule is broken, with the line of the content for a marker
     */
    public static void checkVariants(String text) {
        if (!VariantText.has(text)) return;
        if (text.contains("<new_page>")) {
            throw new IllegalArgumentException("a tag with variants can not be split with <new_page>");
        }
        VariantText.parse(text);
    }

    /**
     * Whether the default variant of a tag is one of its variants.
     *
     * @param text the content of the tag
     * @param meta the meta of the tag
     * @return true when the tag sets no default variant or one it has
     */
    public static boolean knowsDefaultVariant(String text, RawTagMeta meta) {
        String shownFirst = meta.card().defaultVariant();
        if (shownFirst == null) return true;
        return variantText(text).map(parsed -> parsed.indexOf(shownFirst) >= 0).orElse(false);
    }

    /**
     * The position of the variant shown first.
     *
     * @param variants the variants of the tag
     * @param meta     the meta of the tag
     * @return the position of the default variant, or 0 when the tag sets none or it is none of them
     */
    public static int defaultVariant(List<TagVariant> variants, CardMeta meta) {
        String shownFirst = meta.defaultVariant();
        if (shownFirst == null) return 0;
        return Math.max(
                0, VariantText.indexOf(variants.stream().map(TagVariant::name).toList(), shownFirst));
    }

    private static Optional<VariantText> variantText(String text) {
        if (!VariantText.has(text)) return Optional.empty();
        try {
            return Optional.of(VariantText.parse(text));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String page(String text, RawTagMeta meta) {
        return String.join(
                "\n",
                sections(text, meta, 0).stream().flatMap(Collection::stream).toList());
    }

    /**
     * Checks that the pages of a tutorial are its steps: at least two sections between {@code <new_page>} markers,
     * none of them empty, a trailing one included, and each short enough for one page, so every page is one step.
     *
     * @param text the content of the tag
     * @param meta the meta of the tag
     * @throws IllegalArgumentException if there are fewer than two steps, or a step is empty or does not fit one page
     */
    public static void checkSteps(String text, RawTagMeta meta) {
        List<List<String>> steps = sections(text, meta, -1);
        if (steps.size() < 2) {
            throw new IllegalArgumentException("steps need at least two pages, separated by <new_page>");
        }
        for (int step = 0; step < steps.size(); step++) {
            if (steps.get(step).stream().allMatch(String::isBlank)) {
                throw new IllegalArgumentException("step %d is empty".formatted(step + 1));
            }
            if (steps.get(step).size() > 1) {
                throw new IllegalArgumentException(
                        "step %d does not fit one page of %d characters; split it with <new_page>"
                                .formatted(step + 1, CARD_PAGE));
            }
        }
    }

    private static List<List<String>> sections(String text, RawTagMeta meta, int limit) {
        int length = meta.card().isCard() ? CARD_PAGE : PLAIN_PAGE;
        return Arrays.stream(text.split("<new_page>", limit))
                .map(t -> meta.enhanceMarkdown() ? toDiscordMarkdownAndSplit(t, length) : splitByLength(t, length))
                .toList();
    }
}
