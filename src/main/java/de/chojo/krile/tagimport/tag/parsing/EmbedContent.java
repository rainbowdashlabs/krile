/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import de.chojo.krile.data.base.BaseTag;
import de.chojo.krile.tagimport.exception.ParsingException;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;

import java.util.List;

/**
 * Checks the content of an embed tag against the limits Discord sets on a message: at most
 * {@value Message#MAX_EMBED_COUNT} embeds, {@value MessageEmbed#EMBED_MAX_LENGTH_BOT} characters over all embeds
 * and {@value Message#MAX_CONTENT_LENGTH} characters of text. The import and the web save use the same check, so a
 * tag that is saved can always be sent.
 */
public final class EmbedContent {
    private EmbedContent() {}

    /**
     * How a content breaks the rules.
     */
    public enum Problem {
        /**
         * Not valid JSON or no embed.
         */
        INVALID,
        /**
         * More embeds than a message holds.
         */
        TOO_MANY,
        /**
         * More text than a message holds.
         */
        TOO_LONG
    }

    /**
     * The embeds of a content and the text sent with them.
     *
     * @param embeds the embeds
     * @param text   the text, empty without one
     */
    public record Embeds(List<MessageEmbed> embeds, String text) {
        public Embeds {
            embeds = List.copyOf(embeds);
        }
    }

    /**
     * A content that breaks the rules.
     */
    public static final class InvalidEmbeds extends ParsingException {
        private final Problem problem;

        InvalidEmbeds(Problem problem, String message, Throwable cause) {
            super(message, cause);
            this.problem = problem;
        }

        InvalidEmbeds(Problem problem, String message) {
            super(message);
            this.problem = problem;
        }

        /**
         * The broken rule.
         *
         * @return the problem
         */
        public Problem problem() {
            return problem;
        }
    }

    /**
     * Parses the content and checks it against the limits.
     *
     * @param content the JSON of the embeds
     * @return the embeds and their text
     * @throws InvalidEmbeds if the content breaks a rule
     */
    public static Embeds parse(String content) throws InvalidEmbeds {
        List<MessageEmbed> embeds;
        String text;
        try {
            embeds = BaseTag.parseEmbeds(content);
            text = BaseTag.embedContent(content);
        } catch (RuntimeException e) {
            throw new InvalidEmbeds(Problem.INVALID, "The embeds are not valid: " + e.getMessage(), e);
        }
        if (embeds.isEmpty() && text.isBlank()) {
            throw new InvalidEmbeds(Problem.INVALID, "The tag has neither embeds nor text.");
        }
        if (embeds.size() > Message.MAX_EMBED_COUNT) {
            throw new InvalidEmbeds(
                    Problem.TOO_MANY,
                    "The tag has %d embeds; a message holds %d.".formatted(embeds.size(), Message.MAX_EMBED_COUNT));
        }
        int length = embeds.stream().mapToInt(MessageEmbed::getLength).sum();
        if (length > MessageEmbed.EMBED_MAX_LENGTH_BOT) {
            throw new InvalidEmbeds(
                    Problem.TOO_LONG,
                    "The embeds hold %d characters; a message holds %d."
                            .formatted(length, MessageEmbed.EMBED_MAX_LENGTH_BOT));
        }
        if (text.length() > Message.MAX_CONTENT_LENGTH) {
            throw new InvalidEmbeds(
                    Problem.TOO_LONG,
                    "The text holds %d characters; a message holds %d."
                            .formatted(text.length(), Message.MAX_CONTENT_LENGTH));
        }
        return new Embeds(embeds, text);
    }
}
