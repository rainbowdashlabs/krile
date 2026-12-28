/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag.meta;

import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * How a text tag looks: plain, or as a card with an optional accent colour.
 * <p>
 * An accent colour on its own asks for a card, so an author who sets one sees it without also writing
 * {@code layout: card}. The default accent of a repository only reaches tags that are cards already.
 *
 * @param layout the layout
 * @param accent the accent colour as RGB, or null for none
 */
public record CardMeta(TagLayout layout, @Nullable Integer accent) {
    /**
     * A plain tag.
     */
    public static final CardMeta PLAIN = new CardMeta(TagLayout.PLAIN, null);

    private static final Pattern COLOUR = Pattern.compile("^#?([0-9a-fA-F]{6})$");

    /**
     * Resolves the layout of a tag from what its file sets.
     *
     * @param type   the type of the tag
     * @param layout the written layout, or null if the tag sets none
     * @param accent the written accent colour, or null
     * @return the layout of the tag
     * @throws IllegalArgumentException if the colour is invalid, the card is asked for on a tag that is not text, or
     *                                  an accent is set on a tag that is plain on purpose
     */
    public static CardMeta resolve(TagType type, @Nullable String layout, @Nullable String accent) {
        Integer colour = accent == null ? null : colour(accent);
        TagLayout written = layout == null ? null : TagLayout.of(layout);
        if (written == TagLayout.PLAIN && colour != null) {
            throw new IllegalArgumentException("accent needs the card layout, but layout is plain");
        }
        TagLayout resolved = written != null ? written : colour != null ? TagLayout.CARD : TagLayout.PLAIN;
        if (resolved == TagLayout.CARD && type != TagType.TEXT) {
            throw new IllegalArgumentException("the card layout only works for text tags, not " + type);
        }
        return new CardMeta(resolved, colour);
    }

    /**
     * Reads a colour written as {@code #rrggbb}.
     *
     * @param value the written colour
     * @return the colour as RGB
     * @throws IllegalArgumentException if the colour is not six hex digits
     */
    public static int colour(String value) {
        var matcher = COLOUR.matcher(value.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("a colour must look like #7f5af0, not " + value);
        }
        return Integer.parseInt(matcher.group(1), 16);
    }

    /**
     * Writes a colour as {@code #rrggbb}.
     *
     * @param colour the colour as RGB
     * @return the written colour
     */
    public static String hex(int colour) {
        return "#%06x".formatted(colour).toLowerCase(Locale.ROOT);
    }

    /**
     * Whether the tag is shown as a card.
     *
     * @return true for a card
     */
    public boolean isCard() {
        return layout == TagLayout.CARD;
    }

    /**
     * The same look with a default accent colour, which only a card without its own accent takes.
     *
     * @param accent the default accent colour, or null for none
     * @return the look with the accent colour applied
     */
    public CardMeta withDefaultAccent(@Nullable Integer accent) {
        if (!isCard() || this.accent != null || accent == null) return this;
        return new CardMeta(layout, accent);
    }
}
