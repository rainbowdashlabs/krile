/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.base;

/**
 * One variant of a tag as Discord shows it, below the introduction of the tag.
 *
 * @param name    the name the select menu of the variants shows
 * @param content the text of the variant, as Discord shows it
 */
public record TagVariant(String name, String content) {
    /**
     * The text a card shows for this variant: the introduction, then the variant.
     *
     * @param intro the introduction of the tag, possibly blank
     * @return the text of the card
     */
    public String shown(String intro) {
        return intro.isBlank() ? content : intro + "\n\n" + content;
    }
}
