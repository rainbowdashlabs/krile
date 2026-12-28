/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag.meta;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * How a text tag looks: plain, or as a card with an accent colour, a gallery, a thumbnail, pages that are steps and
 * the variant shown first.
 *
 * @param layout    whether the tag is a card
 * @param accent    the accent colour of the card as RGB, or null for none
 * @param images    the gallery below the text of the card, on its first page
 * @param thumbnail the address of the image beside the text of the card, on every page, or null
 * @param steps     whether the pages of the card are the steps of a tutorial
 * @param defaultVariant the name of the variant shown first, or null for the first variant
 */
public record CardMeta(
        TagLayout layout,
        @Nullable Integer accent,
        List<GalleryImage> images,
        @Nullable String thumbnail,
        boolean steps,
        @Nullable String defaultVariant) {
    /**
     * A plain tag.
     */
    public static final CardMeta PLAIN = new CardMeta(TagLayout.PLAIN, null);

    /**
     * How a text tag looks, with its images copied.
     */
    public CardMeta {
        images = List.copyOf(images);
    }

    /**
     * A look without images.
     *
     * @param layout whether the tag is a card
     * @param accent the accent colour as RGB, or null for none
     */
    public CardMeta(TagLayout layout, @Nullable Integer accent) {
        this(layout, accent, List.of(), null);
    }

    /**
     * A look whose pages are no steps.
     *
     * @param layout    whether the tag is a card
     * @param accent    the accent colour as RGB, or null for none
     * @param images    the gallery on the first page
     * @param thumbnail the address of the thumbnail, or null
     */
    public CardMeta(TagLayout layout, @Nullable Integer accent, List<GalleryImage> images, @Nullable String thumbnail) {
        this(layout, accent, images, thumbnail, false);
    }

    /**
     * A look that shows the first variant first.
     *
     * @param layout    whether the tag is a card
     * @param accent    the accent colour as RGB, or null for none
     * @param images    the gallery on the first page
     * @param thumbnail the address of the thumbnail, or null
     * @param steps     whether the pages are steps
     */
    public CardMeta(
            TagLayout layout,
            @Nullable Integer accent,
            List<GalleryImage> images,
            @Nullable String thumbnail,
            boolean steps) {
        this(layout, accent, images, thumbnail, steps, null);
    }

    private static final Pattern COLOUR = Pattern.compile("^#?([0-9a-fA-F]{6})$");

    /**
     * Resolves the look of a tag from what its file sets. A gallery, a thumbnail, an accent colour, steps or variants ask for a card;
     * on a card the single {@code image} becomes a gallery of one.
     *
     * @param type      the type of the tag
     * @param layout    the written layout, or null if the tag sets none
     * @param accent    the written accent colour, or null
     * @param image     the written single image, or null
     * @param images    the written gallery
     * @param thumbnail the written thumbnail address, or null
     * @param steps     whether the pages are the steps of a tutorial
     * @param variants  whether the text of the tag marks variants
     * @param defaultVariant the written name of the variant shown first, or null
     * @return the look of the tag
     * @throws IllegalArgumentException if a colour or address is invalid, a card is asked for on a tag that is not
     *                                  text, a card feature is set on a tag that is plain on purpose, or a card sets
     *                                  both {@code image} and {@code images}
     */
    public static CardMeta resolve(
            TagType type,
            @Nullable String layout,
            @Nullable String accent,
            @Nullable String image,
            List<GalleryImage> images,
            @Nullable String thumbnail,
            boolean steps,
            boolean variants,
            @Nullable String defaultVariant) {
        Integer colour = accent == null ? null : colour(accent);
        String thumb = thumbnail == null || thumbnail.isBlank() ? null : GalleryImage.address(thumbnail);
        TagLayout written = layout == null ? null : TagLayout.of(layout);
        List<String> features = new ArrayList<>();
        if (colour != null) features.add("accent");
        if (!images.isEmpty()) features.add("images");
        if (thumb != null) features.add("thumbnail");
        if (steps) features.add("steps");
        if (variants) features.add("variants");
        String shownFirst = defaultVariant == null || defaultVariant.isBlank() ? null : defaultVariant.strip();
        if (shownFirst != null && !variants) {
            throw new IllegalArgumentException("default is set, but the tag has no variants");
        }
        if (steps && variants) throw new IllegalArgumentException("a tag has either steps or variants, not both");
        if (written == TagLayout.PLAIN && !features.isEmpty()) {
            throw new IllegalArgumentException(
                    "%s need the card layout, but layout is plain".formatted(String.join(", ", features)));
        }
        TagLayout resolved = written != null ? written : features.isEmpty() ? TagLayout.PLAIN : TagLayout.CARD;
        if (resolved == TagLayout.PLAIN) return PLAIN;
        if (type != TagType.TEXT) {
            throw new IllegalArgumentException("the card layout only works for text tags, not " + type);
        }
        List<GalleryImage> gallery = images;
        if (image != null && !image.isBlank()) {
            if (!images.isEmpty()) {
                throw new IllegalArgumentException("a card sets either image or images, not both");
            }
            gallery = List.of(GalleryImage.of(image, null));
        }
        return new CardMeta(TagLayout.CARD, colour, gallery, thumb, steps, shownFirst);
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
        return new CardMeta(layout, accent, images, thumbnail, steps, defaultVariant);
    }
}
