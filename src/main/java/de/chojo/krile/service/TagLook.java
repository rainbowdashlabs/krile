/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.tag.parsing.VariantText;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The fields that decide how a text tag looks, as a form writes them: the layout, the accent colour, the gallery, the
 * thumbnail, steps and the variant shown first. A gallery, a thumbnail, an accent colour, steps or variants in the
 * content ask for a card, which only a text tag can be. Saving a tag and the public preview check these fields with
 * the same rules as the import.
 *
 * @param layout         {@code CARD} for a card, null for a plain tag
 * @param accent         the accent colour as {@code #rrggbb}, or null
 * @param images         the gallery of a card
 * @param thumbnail      the address of the thumbnail of a card, or null
 * @param steps          whether the pages of a card are steps
 * @param defaultVariant the name of the variant shown first, or null
 */
public record TagLook(
        @Nullable TagLayout layout,
        @Nullable String accent,
        List<GalleryImage> images,
        @Nullable String thumbnail,
        boolean steps,
        @Nullable String defaultVariant) {
    /**
     * Longest address of an image.
     */
    public static final int MAX_IMAGE = GalleryImage.MAX_URL;

    /**
     * The look of a tag with its images copied.
     */
    public TagLook {
        images = List.copyOf(images);
    }

    /**
     * Checks the fields of the look and records each broken rule at its field.
     *
     * @param type           the type of the tag
     * @param image          the checked single image of the tag, or null
     * @param content        the content of the tag
     * @param layout         the written layout, or null
     * @param accent         the written accent colour, or null
     * @param images         the written gallery, or null for none
     * @param thumbnail      the written thumbnail address, or null
     * @param steps          whether the pages are steps, or null for no
     * @param defaultVariant the written name of the variant shown first, or null
     * @param errors         where broken rules are recorded
     * @return the look as a save stores it; a field that breaks a rule is left out
     */
    public static TagLook check(
            TagType type,
            @Nullable String image,
            String content,
            @Nullable TagLayout layout,
            @Nullable String accent,
            @Nullable List<GalleryImage> images,
            @Nullable String thumbnail,
            @Nullable Boolean steps,
            @Nullable String defaultVariant,
            FieldErrors errors) {
        String colour = accent(accent, errors);
        List<GalleryImage> gallery = images(images == null ? List.of() : images, errors);
        String thumb = errors.httpsUrl("thumbnail", thumbnail, MAX_IMAGE);
        boolean paged = Boolean.TRUE.equals(steps);
        boolean variants = type == TagType.TEXT && VariantText.has(content);
        TagLayout resolved = layout(type, layout, colour, gallery, thumb, paged, variants, errors);
        if (paged && variants) errors.add("steps", FieldErrors.NOT_WITH_VARIANTS);
        String shownFirst = defaultVariant(defaultVariant, content, variants, errors);
        if (resolved == TagLayout.CARD && image != null && !gallery.isEmpty()) {
            errors.add("images", FieldErrors.NOT_WITH_IMAGE);
        }
        return new TagLook(resolved, colour, gallery, thumb, resolved == TagLayout.CARD && paged, shownFirst);
    }

    /**
     * How the tag looks on Discord, resolved as the import resolves a tag file. A look that breaks a rule has its field
     * errors already, so it is shown as a card without images, or as plain text.
     *
     * @param type    the type of the tag
     * @param image   the single image of the tag, or null
     * @param content the content of the tag
     * @return the look
     */
    public CardMeta card(TagType type, @Nullable String image, String content) {
        try {
            return CardMeta.resolve(
                    type,
                    layout == null ? null : layout.name(),
                    accent,
                    image,
                    images,
                    thumbnail,
                    steps,
                    type == TagType.TEXT && VariantText.has(content),
                    defaultVariant);
        } catch (IllegalArgumentException e) {
            return layout == TagLayout.CARD ? new CardMeta(TagLayout.CARD, null) : CardMeta.PLAIN;
        }
    }

    private static @Nullable String defaultVariant(
            @Nullable String written, String content, boolean variants, FieldErrors errors) {
        String name = errors.optional("defaultVariant", written, VariantText.MAX_NAME);
        if (name == null) return null;
        if (!variants || !marksVariant(content, name)) errors.add("defaultVariant", FieldErrors.UNKNOWN_VARIANT);
        return name;
    }

    private static boolean marksVariant(String content, String name) {
        try {
            return VariantText.parse(content).indexOf(name) >= 0;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private static @Nullable String accent(@Nullable String accent, FieldErrors errors) {
        if (accent == null || accent.isBlank()) return null;
        try {
            return CardMeta.hex(CardMeta.colour(accent));
        } catch (IllegalArgumentException e) {
            errors.add("accent", FieldErrors.INVALID_FORMAT);
            return null;
        }
    }

    private static List<GalleryImage> images(List<GalleryImage> images, FieldErrors errors) {
        if (images.size() > GalleryImage.MAX_IMAGES) errors.add("images", FieldErrors.TOO_MANY);
        List<GalleryImage> checked = new ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            String field = FieldErrors.entry("images", i);
            GalleryImage image = images.get(i);
            if (image == null) {
                errors.add(field, FieldErrors.REQUIRED);
                continue;
            }
            String url = errors.httpsUrl(field + ".url", image.url(), MAX_IMAGE);
            if (url == null && (image.url() == null || image.url().isBlank())) {
                errors.add(field + ".url", FieldErrors.REQUIRED);
            }
            String description =
                    errors.optional(field + ".description", image.description(), GalleryImage.MAX_DESCRIPTION);
            if (url != null) checked.add(new GalleryImage(url, description));
        }
        return List.copyOf(checked);
    }

    /**
     * The layout a tag is stored with: a card when it asks for one or has a card feature, otherwise none, so a plain
     * tag is stored as before. A card is only possible for a text tag, and each feature needs one; variants are a
     * feature of the content.
     */
    private static @Nullable TagLayout layout(
            TagType type,
            @Nullable TagLayout written,
            @Nullable String accent,
            List<GalleryImage> images,
            @Nullable String thumbnail,
            boolean steps,
            boolean variants,
            FieldErrors errors) {
        List<String> features = new ArrayList<>();
        if (accent != null) features.add("accent");
        if (!images.isEmpty()) features.add("images");
        if (thumbnail != null) features.add("thumbnail");
        if (steps) features.add("steps");
        if (variants) features.add("content");
        if (written == TagLayout.PLAIN) {
            features.forEach(field -> errors.add(field, FieldErrors.NEEDS_CARD));
            return null;
        }
        boolean card = written == TagLayout.CARD || !features.isEmpty();
        if (!card) return null;
        if (type != TagType.TEXT) {
            if (written == TagLayout.CARD) errors.add("layout", FieldErrors.TEXT_ONLY);
            features.forEach(field -> errors.add(field, FieldErrors.TEXT_ONLY));
            return null;
        }
        return TagLayout.CARD;
    }
}
