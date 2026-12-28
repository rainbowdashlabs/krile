/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.util.Lists;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A tag on Krile as the web interface edits it, and as each of its revisions stores it.
 *
 * @param id              the id within the repository, lowercase letters, digits, dashes and underscores
 * @param name            the name the tag is found by
 * @param aliases         other names the tag is found by, at most 25
 * @param categories      the names of its categories, at most 25
 * @param type            {@code TEXT} for markdown, {@code EMBED} for the JSON of an embed message, {@code COMPONENTS}
 *                        for Components V2 as JSON
 * @param image           the {@code https} address of an image, or null
 * @param enhanceMarkdown whether markdown beyond Discord's own is converted, true when left out, as in the import
 * @param related         the ids of related tags in the same repository, at most 25
 * @param content         the markdown, or the JSON of the embed message or the components
 * @param layout          {@code CARD} to show a text tag as a card, {@code PLAIN} or null for a plain message; an
 *                        accent colour alone asks for a card as well
 * @param accent          the accent colour of a card as {@code #rrggbb}, or null
 * @param images          the gallery of a card, at most 10 images with {@code https} addresses; a gallery asks for a
 *                        card, and on a card the single {@code image} becomes a gallery of one
 * @param thumbnail       the {@code https} address of the image beside the text of a card, or null; asks for a card
 * @param steps           whether the pages of a card are the steps of a tutorial, false when left out; asks for a
 *                        card, and needs at least two pages split by {@code <new_page>}
 * @param defaultVariant  the name of the variant shown first, or null for the first; only for a tag whose content
 *                        marks variants with {@code <variant name="…">} and {@code </variant>}
 */
public record KrileTagInput(
        String id,
        String name,
        List<String> aliases,
        List<String> categories,
        TagType type,
        @Nullable String image,
        @Nullable Boolean enhanceMarkdown,
        List<String> related,
        String content,
        @Nullable TagLayout layout,
        @Nullable String accent,
        List<GalleryImage> images,
        @Nullable String thumbnail,
        @Nullable Boolean steps,
        @Nullable String defaultVariant) {
    public KrileTagInput {
        steps = Boolean.TRUE.equals(steps);
        images = images == null ? List.of() : Lists.copyKeepingNulls(images);
        aliases = Lists.copyKeepingNulls(aliases);
        categories = Lists.copyKeepingNulls(categories);
        related = Lists.copyKeepingNulls(related);
        type = type == null ? TagType.TEXT : type;
        enhanceMarkdown = enhanceMarkdown == null || enhanceMarkdown;
    }

    /**
     * A plain tag.
     *
     * @param id              the id within the repository
     * @param name            the name the tag is found by
     * @param aliases         other names the tag is found by
     * @param categories      the names of its categories
     * @param type            the type of the tag
     * @param image           the address of an image, or null
     * @param enhanceMarkdown whether markdown beyond Discord's own is converted
     * @param related         the ids of related tags in the same repository
     * @param content         the content
     */
    public KrileTagInput(
            String id,
            String name,
            List<String> aliases,
            List<String> categories,
            TagType type,
            @Nullable String image,
            @Nullable Boolean enhanceMarkdown,
            List<String> related,
            String content) {
        this(id, name, aliases, categories, type, image, enhanceMarkdown, related, content, null, null);
    }

    /**
     * A tag without gallery or thumbnail.
     *
     * @param id              the id within the repository
     * @param name            the name the tag is found by
     * @param aliases         other names the tag is found by
     * @param categories      the names of its categories
     * @param type            the type of the tag
     * @param image           the address of an image, or null
     * @param enhanceMarkdown whether markdown beyond Discord's own is converted
     * @param related         the ids of related tags in the same repository
     * @param content         the content
     * @param layout          the layout, or null for a plain tag
     * @param accent          the accent colour of a card, or null
     */
    public KrileTagInput(
            String id,
            String name,
            List<String> aliases,
            List<String> categories,
            TagType type,
            @Nullable String image,
            @Nullable Boolean enhanceMarkdown,
            List<String> related,
            String content,
            @Nullable TagLayout layout,
            @Nullable String accent) {
        this(
                id,
                name,
                aliases,
                categories,
                type,
                image,
                enhanceMarkdown,
                related,
                content,
                layout,
                accent,
                List.of(),
                null);
    }

    /**
     * A tag whose pages are no steps.
     *
     * @param id              the id within the repository
     * @param name            the name the tag is found by
     * @param aliases         other names the tag is found by
     * @param categories      the names of its categories
     * @param type            the type of the tag
     * @param image           the address of an image, or null
     * @param enhanceMarkdown whether markdown beyond Discord's own is converted
     * @param related         the ids of related tags in the same repository
     * @param content         the content
     * @param layout          the layout, or null for a plain tag
     * @param accent          the accent colour of a card, or null
     * @param images          the gallery of a card
     * @param thumbnail       the thumbnail of a card, or null
     */
    public KrileTagInput(
            String id,
            String name,
            List<String> aliases,
            List<String> categories,
            TagType type,
            @Nullable String image,
            @Nullable Boolean enhanceMarkdown,
            List<String> related,
            String content,
            @Nullable TagLayout layout,
            @Nullable String accent,
            List<GalleryImage> images,
            @Nullable String thumbnail) {
        this(
                id,
                name,
                aliases,
                categories,
                type,
                image,
                enhanceMarkdown,
                related,
                content,
                layout,
                accent,
                images,
                thumbnail,
                false,
                null);
    }

    /**
     * The same tag with other related tags.
     *
     * @param related the ids of the related tags
     * @return the tag
     */
    public KrileTagInput withRelated(List<String> related) {
        return new KrileTagInput(
                id,
                name,
                aliases,
                categories,
                type,
                image,
                enhanceMarkdown,
                related,
                content,
                layout,
                accent,
                images,
                thumbnail,
                steps,
                defaultVariant);
    }
}
