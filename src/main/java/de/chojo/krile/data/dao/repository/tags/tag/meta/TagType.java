/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag.meta;

/**
 * What the content of a tag holds.
 */
public enum TagType {
    /**
     * Markdown, split into pages.
     */
    TEXT,
    /**
     * The JSON of a message with embeds.
     */
    EMBED,
    /**
     * Discord's Components V2 as JSON, see {@link de.chojo.krile.tagimport.tag.parsing.ComponentsContent}.
     */
    COMPONENTS
}
