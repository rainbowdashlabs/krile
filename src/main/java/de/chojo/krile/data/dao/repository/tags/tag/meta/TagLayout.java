/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag.meta;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

/**
 * How a text tag is shown in Discord. Tags are plain unless they ask for a card.
 */
public enum TagLayout {
    /**
     * A plain message with the text as its content.
     */
    PLAIN,
    /**
     * A Components V2 card: the text in a container with an accent colour and a footer.
     */
    CARD;

    /**
     * Reads a layout as written in a tag file, ignoring case.
     *
     * @param value the written layout
     * @return the layout
     * @throws IllegalArgumentException if no layout has this name
     */
    @JsonCreator
    public static TagLayout of(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("layout must be card or plain, not " + value, e);
        }
    }
}
