/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.entities;

import com.fasterxml.jackson.annotation.JacksonInject;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.OptBoolean;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.tag.parsing.TagFile;
import de.chojo.krile.tagimport.tag.parsing.VariantText;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.InjectableValues;

import java.util.Collections;
import java.util.List;

import static de.chojo.krile.tagimport.tag.parsing.TagParser.MAPPER;
import static java.util.Objects.requireNonNullElse;

/**
 * A record representing a tag.
 *
 * @param id       unique id of the tag
 * @param tag      tag name, either user defined or file name
 * @param alias    list of alias of the tag
 * @param category list of categories of the tag
 * @param related  ids of related tags of the same repository, in the order they are offered
 * @param card     how a text tag looks
 */
public record RawTagMeta(
        String id,
        String tag,
        List<String> alias,
        List<String> category,
        String image,
        TagType type,
        boolean enhanceMarkdown,
        List<String> related,
        CardMeta card) {
    /**
     * Most related tags a tag may list, the number of options a Discord select menu holds.
     */
    public static final int MAX_RELATED = 25;

    private static final String VARIANTS = "variants";

    /**
     * The meta of a plain tag.
     *
     * @param id              unique id of the tag
     * @param tag             tag name
     * @param alias           alias of the tag
     * @param category        categories of the tag
     * @param image           the image of the tag, or null
     * @param type            the type of the tag
     * @param enhanceMarkdown whether markdown beyond Discord's own is converted
     * @param related         ids of related tags
     */
    public RawTagMeta(
            String id,
            String tag,
            List<String> alias,
            List<String> category,
            String image,
            TagType type,
            boolean enhanceMarkdown,
            List<String> related) {
        this(id, tag, alias, category, image, type, enhanceMarkdown, related, CardMeta.PLAIN);
    }

    public static RawTagMeta createDefault(String id) {
        return new RawTagMeta(
                id,
                id,
                Collections.emptyList(),
                Collections.emptyList(),
                null,
                TagType.TEXT,
                true,
                List.of(),
                CardMeta.PLAIN);
    }

    @JsonCreator
    public static RawTagMeta create(
            @JsonProperty("id") String id,
            @JsonProperty("tag") String tag,
            @JsonProperty("alias") List<String> alias,
            @JsonProperty("category") List<String> category,
            @JsonProperty("image") String image,
            @JsonProperty("type") TagType type,
            @JsonProperty("enhanceMarkdown") Boolean enhanceMarkdown,
            @JsonProperty("related") List<String> related,
            @JsonProperty("layout") String layout,
            @JsonProperty("accent") String accent,
            @JsonProperty("images") Object images,
            @JsonProperty("thumbnail") String thumbnail,
            @JsonProperty("steps") Boolean steps,
            @JsonProperty("default") String defaultVariant,
            @JacksonInject(value = VARIANTS, optional = OptBoolean.TRUE, useInput = OptBoolean.FALSE)
                    Boolean variants) {
        return of(
                id,
                tag,
                alias,
                category,
                image,
                type,
                enhanceMarkdown,
                related,
                layout,
                accent,
                GalleryImage.read(images),
                thumbnail,
                Boolean.TRUE.equals(steps),
                Boolean.TRUE.equals(variants),
                defaultVariant);
    }

    /**
     * The meta of a tag from its written values, checked as the import checks a tag file. On a card the single
     * image moves into the gallery.
     *
     * @param id              unique id of the tag, or null to take the file's
     * @param tag             tag name, or null to take the file's
     * @param alias           alias of the tag, or null for none
     * @param category        categories of the tag, or null for none
     * @param image           the single image, or null
     * @param type            the type of the tag, or null for text
     * @param enhanceMarkdown whether markdown beyond Discord's own is converted, or null for yes
     * @param related         ids of related tags, or null for none
     * @param layout          the written layout, or null
     * @param accent          the written accent colour, or null
     * @param images          the gallery of a card
     * @param thumbnail       the thumbnail address of a card, or null
     * @param steps           whether the pages of a card are the steps of a tutorial
     * @param variants        whether the text of the tag marks variants
     * @param defaultVariant  the name of the variant shown first, or null
     * @return the meta
     * @throws IllegalArgumentException if a value breaks a rule
     */
    public static RawTagMeta of(
            String id,
            String tag,
            List<String> alias,
            List<String> category,
            String image,
            TagType type,
            Boolean enhanceMarkdown,
            List<String> related,
            String layout,
            String accent,
            List<GalleryImage> images,
            String thumbnail,
            boolean steps,
            boolean variants,
            @Nullable String defaultVariant) {
        List<String> relatedIds = requireNonNullElse(related, Collections.emptyList());
        CardMeta card = CardMeta.resolve(
                requireNonNullElse(type, TagType.TEXT),
                layout,
                accent,
                image,
                images,
                thumbnail,
                steps,
                variants,
                defaultVariant);
        if (relatedIds.size() > MAX_RELATED) {
            throw new IllegalArgumentException("related may list at most %d tags".formatted(MAX_RELATED));
        }
        if (relatedIds.stream().anyMatch(relatedId -> relatedId == null || relatedId.isBlank())) {
            throw new IllegalArgumentException("related must only contain tag ids");
        }
        return new RawTagMeta(
                id,
                tag,
                requireNonNullElse(alias, Collections.emptyList()),
                requireNonNullElse(category, Collections.emptyList()),
                card.isCard() ? null : image,
                requireNonNullElse(type, TagType.TEXT),
                requireNonNullElse(enhanceMarkdown, true),
                List.copyOf(relatedIds),
                card);
    }

    /**
     * Injects values for id and tag into a RawTagMeta object.
     *
     * @param id  the value for the id property of the RawTagMeta object
     * @param tag the value for the tag property of the RawTagMeta object
     * @return a new RawTagMeta object with injected values for id and tag
     */
    public RawTagMeta inject(String id, String tag) {
        return new RawTagMeta(
                requireNonNullElse(this.id, id),
                requireNonNullElse(this.tag, tag),
                alias,
                category,
                image,
                type,
                enhanceMarkdown,
                related,
                card);
    }

    /**
     * The same meta with the default accent colour of the repository, which only a card without its own accent
     * takes.
     *
     * @param accent the default accent colour, or null for none
     * @return the meta with the accent colour applied
     */
    public RawTagMeta withDefaultAccent(@Nullable Integer accent) {
        return new RawTagMeta(
                id, tag, alias, category, image, type, enhanceMarkdown, related, card.withDefaultAccent(accent));
    }

    /**
     * Reads the meta of a tag, knowing whether its content marks variants, which a card needs to know.
     *
     * @param yaml    the meta as YAML
     * @param content the content of the tag
     * @return the meta, or null for an empty meta
     * @throws JacksonException if the meta can not be read or breaks a rule
     */
    public static @Nullable RawTagMeta read(String yaml, String content) {
        return MAPPER.readerFor(RawTagMeta.class)
                .with(new InjectableValues.Std().addValue(VARIANTS, VariantText.has(content)))
                .readValue(yaml);
    }

    public static RawTagMeta parse(TagFile file, String defaultId, String defaultTag) throws ParsingException {
        boolean variants = VariantText.has(file.content());
        if (file.meta().isPresent()) {
            try {
                RawTagMeta meta = read(file.meta().get(), file.content());
                if (meta != null) return meta.inject(defaultId, defaultTag);
            } catch (JacksonException e) {
                throw new ParsingException("Failed to parse tag meta.%n%s".formatted(e.getMessage()), e);
            }
        }
        if (!variants) return RawTagMeta.createDefault(defaultId);
        return RawTagMeta.of(
                defaultId, defaultId, null, null, null, null, null, null, null, null, List.of(), null, false, true,
                null);
    }
}
