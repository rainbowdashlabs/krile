/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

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
        String content) {
    public KrileTagInput {
        aliases = Lists.copyKeepingNulls(aliases);
        categories = Lists.copyKeepingNulls(categories);
        related = Lists.copyKeepingNulls(related);
        type = type == null ? TagType.TEXT : type;
        enhanceMarkdown = enhanceMarkdown == null || enhanceMarkdown;
    }

    /**
     * The same tag with other related tags.
     *
     * @param related the ids of the related tags
     * @return the tag
     */
    public KrileTagInput withRelated(List<String> related) {
        return new KrileTagInput(id, name, aliases, categories, type, image, enhanceMarkdown, related, content);
    }
}
