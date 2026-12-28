/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag;

import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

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
        int length = meta.card().isCard() ? CARD_PAGE : PLAIN_PAGE;
        return Arrays.stream(text.split("<new_page>"))
                .map(t -> meta.enhanceMarkdown() ? toDiscordMarkdownAndSplit(t, length) : splitByLength(t, length))
                .flatMap(Collection::stream)
                .toList();
    }
}
