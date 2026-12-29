/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag.meta;

import org.jspecify.annotations.Nullable;

/**
 * What Krile shows a tag with besides its pages.
 *
 * @param image the image below a plain text tag, or null
 * @param type  the type of the tag
 * @param card  how a text tag looks
 */
public record TagMeta(@Nullable String image, TagType type, CardMeta card) {
    /**
     * The meta of a tag without card.
     *
     * @param image the image, or null
     * @param type  the type of the tag
     */
    public TagMeta(@Nullable String image, TagType type) {
        this(image, type, CardMeta.PLAIN);
    }
}
