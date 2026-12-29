/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.commands.tag.TagCard;
import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import de.chojo.krile.tagimport.tag.parsing.ComponentsContent;
import de.chojo.krile.tagimport.tag.parsing.EmbedContent;
import de.chojo.krile.util.Texts;
import net.dv8tion.jda.api.components.utils.ComponentSerializer;
import net.dv8tion.jda.api.utils.data.DataArray;
import net.dv8tion.jda.api.utils.data.DataObject;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Checks the content of a tag by the rules Discord and the import apply, and reads it as Krile sends it: the pages of a
 * text tag, or the message an embed or components tag holds, written back as JSON with what Krile does not keep left
 * out. Every place that accepts a tag uses this check, so the web never accepts what Discord or the import would refuse.
 */
public final class TagContent {
    private TagContent() {}

    /**
     * A checked content.
     *
     * @param pages   the pages of a text tag; empty for other types
     * @param message the message of an embed or components tag as Krile reads it, as JSON; null for a text tag and
     *                while a rule is broken
     * @param errors  the broken rule of the content, by field: {@code content} with a code of {@link FieldErrors}
     * @param detail  what is wrong in the words of the parser, such as the path of a refused component; null if
     *                nothing is
     */
    public record Checked(
            List<String> pages,
            @Nullable String message,
            Map<String, String> errors,
            @Nullable String detail) {
        public Checked {
            pages = List.copyOf(pages);
            errors = Map.copyOf(errors);
        }

        /**
         * Whether the content breaks no rule.
         *
         * @return true if it is valid
         */
        public boolean valid() {
            return errors.isEmpty();
        }

        private static Checked refused(String code, @Nullable String detail) {
            return new Checked(List.of(), null, Map.of("content", code), detail);
        }
    }

    /**
     * Checks a content.
     *
     * @param type            the type of the tag
     * @param content         its content
     * @param enhanceMarkdown whether the markdown of a text tag is enhanced
     * @param related         whether the tag shows a menu of related tags, which takes room of a components tag
     * @param look            how a text tag looks; a card holds more on a page
     * @return the checked content
     */
    public static Checked check(TagType type, String content, boolean enhanceMarkdown, boolean related, CardMeta look) {
        if (content.isBlank()) return Checked.refused(FieldErrors.REQUIRED, null);
        return switch (type) {
            case TEXT -> text(content, enhanceMarkdown, look);
            case EMBED -> embed(content);
            case COMPONENTS -> components(content, related);
        };
    }

    /**
     * The pages of a text tag.
     *
     * @param content         the markdown
     * @param enhanceMarkdown whether the markdown is enhanced
     * @param look            how the tag looks
     * @return the pages Discord shows
     */
    public static List<String> pages(String content, boolean enhanceMarkdown, CardMeta look) {
        return RawTag.splitText(content, meta(enhanceMarkdown, look));
    }

    /**
     * The cards a text tag shows, as Components V2 JSON, for a preview.
     *
     * @param cards        each card as the JSON of the list of top-level components: one per variant for a tag with
     *                     variants, otherwise one per page
     * @param variants     the names of the variants, empty for none
     * @param firstVariant the position of the variant shown first
     */
    public record Cards(List<String> cards, List<String> variants, int firstVariant) {
        /**
         * No cards, for a plain tag or another type.
         */
        public static final Cards NONE = new Cards(List.of(), List.of(), 0);

        public Cards {
            cards = List.copyOf(cards);
            variants = List.copyOf(variants);
        }
    }

    /**
     * The cards a text tag shows, built as the bot builds them.
     *
     * @param content         the markdown
     * @param enhanceMarkdown whether the markdown is enhanced
     * @param look            how the tag looks
     * @param repository      the identifier of the repository, or blank for none
     * @param texts           the texts in the reader's language
     * @return the cards, or {@link Cards#NONE} for a plain tag
     */
    public static Cards cards(String content, boolean enhanceMarkdown, CardMeta look, String repository, Texts texts) {
        if (!look.isCard()) return Cards.NONE;
        RawTagMeta meta = meta(enhanceMarkdown, look);
        return cards(RawTag.splitText(content, meta), RawTag.variants(content, meta), look, repository, texts);
    }

    /**
     * The cards of a stored text tag, built as the bot builds them.
     *
     * @param pages      the pages as Discord shows them; for a tag with variants, its introduction
     * @param variants   the variants as Discord shows them, empty for none
     * @param look       how the tag looks
     * @param repository the identifier of the repository, or blank for none
     * @param texts      the texts in the reader's language
     * @return the cards, or {@link Cards#NONE} for a plain tag
     */
    public static Cards cards(
            List<String> pages, List<TagVariant> variants, CardMeta look, String repository, Texts texts) {
        if (!look.isCard()) return Cards.NONE;
        ComponentSerializer serializer = new ComponentSerializer();
        List<String> cards = TagCard.views(pages, variants, look, repository, texts).stream()
                .map(card -> DataArray.fromCollection(serializer.serializeAll(List.of(card)))
                        .toString())
                .toList();
        return new Cards(
                cards, variants.stream().map(TagVariant::name).toList(), RawTag.defaultVariant(variants, look));
    }

    private static RawTagMeta meta(boolean enhanceMarkdown, CardMeta look) {
        return new RawTagMeta(
                "preview", "preview", List.of(), List.of(), null, TagType.TEXT, enhanceMarkdown, List.of(), look);
    }

    private static Checked text(String content, boolean enhanceMarkdown, CardMeta look) {
        List<String> pages = pages(content, enhanceMarkdown, look);
        if (look.steps()) {
            try {
                RawTag.checkSteps(content, meta(enhanceMarkdown, look));
            } catch (IllegalArgumentException e) {
                return Checked.refused(FieldErrors.STEPS, e.getMessage());
            }
        }
        try {
            RawTag.checkVariants(content);
        } catch (IllegalArgumentException e) {
            return Checked.refused(FieldErrors.VARIANTS, e.getMessage());
        }
        if (look.isCard()) {
            try {
                TagCard.check(pages, RawTag.variants(content, meta(enhanceMarkdown, look)), look);
            } catch (IllegalArgumentException e) {
                return Checked.refused(FieldErrors.TOO_LONG, e.getMessage());
            }
        }
        return new Checked(pages, null, Map.of(), null);
    }

    private static Checked embed(String content) {
        EmbedContent.Embeds embeds;
        try {
            embeds = EmbedContent.parse(content);
        } catch (EmbedContent.InvalidEmbeds e) {
            String code = switch (e.problem()) {
                case INVALID -> FieldErrors.INVALID_EMBED;
                case TOO_MANY -> FieldErrors.TOO_MANY;
                case TOO_LONG -> FieldErrors.TOO_LONG;
            };
            return Checked.refused(code, e.problem() == EmbedContent.Problem.INVALID ? e.getMessage() : null);
        }
        DataArray data = DataArray.empty();
        embeds.embeds().forEach(embed -> data.add(embed.toData()));
        DataObject message = DataObject.empty().put("embeds", data);
        if (!embeds.text().isEmpty()) message.put("content", embeds.text());
        return new Checked(List.of(), message.toString(), Map.of(), null);
    }

    private static Checked components(String content, boolean related) {
        try {
            DataArray data = DataArray.fromCollection(
                    new ComponentSerializer().serializeAll(ComponentsContent.parse(content, related)));
            return new Checked(List.of(), data.toString(), Map.of(), null);
        } catch (RuntimeException e) {
            return Checked.refused(FieldErrors.INVALID_COMPONENTS, e.getMessage());
        } catch (ComponentsContent.InvalidComponents e) {
            String code = switch (e.problem()) {
                case INVALID -> FieldErrors.INVALID_COMPONENTS;
                case TOO_MANY -> FieldErrors.TOO_MANY;
                case TOO_LONG -> FieldErrors.TOO_LONG;
            };
            return Checked.refused(code, e.getMessage());
        }
    }
}
