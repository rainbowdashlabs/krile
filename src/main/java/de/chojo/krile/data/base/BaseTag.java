/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.base;

import de.chojo.krile.tagimport.tag.parsing.ComponentsContent;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.utils.data.DataObject;

import java.util.ArrayList;
import java.util.List;

public class BaseTag<M extends BaseMeta> {

    protected M meta;
    protected String tag;
    protected List<String> text;
    private List<TagVariant> variants = List.of();

    public BaseTag(String tag, List<String> text) {
        this.tag = tag;
        this.text = text;
    }

    public BaseTag(String tag, List<String> text, M meta) {
        this.tag = tag;
        this.text = text;
        this.meta = meta;
    }

    /**
     * A tag with variants below its introduction.
     *
     * @param tag      the name of the tag
     * @param text     the pages; for a tag with variants, its introduction
     * @param meta     the meta of the tag
     * @param variants the variants, empty for none
     */
    public BaseTag(String tag, List<String> text, M meta, List<TagVariant> variants) {
        this(tag, text, meta);
        this.variants = List.copyOf(variants);
    }

    /**
     * The variants of the tag, shown one at a time below its introduction.
     *
     * @return the variants, empty for a tag without variants
     */
    public List<TagVariant> variants() {
        return variants;
    }

    /**
     * Gets the text of the tag.
     *
     * @return The text of the tag as a string.
     */
    public String text() {
        return switch (meta.tagMeta().type()) {
            case TEXT -> text.get(0);
            case EMBED -> embedContent(text.get(0));
            case COMPONENTS -> ComponentsContent.text(text.get(0));
        };
    }

    /**
     * The message text of an embed tag: the {@code content} of its JSON, or empty.
     *
     * @param json the JSON of the tag
     * @return the text
     */
    public static String embedContent(String json) {
        DataObject dataObject = DataObject.fromJson(json);
        return dataObject.hasKey("content") ? dataObject.getString("content") : "";
    }

    /**
     * Retrieves the list of message embeds from the text.
     *
     * @return A list of message embeds. If there are no embeds, the list will be empty.
     */
    public List<MessageEmbed> embeds() {
        return parseEmbeds(text.get(0));
    }

    /**
     * The embeds of an embed tag: those in its {@code embeds} array, or the JSON itself as one embed.
     *
     * @param json the JSON of the tag
     * @return the embeds
     * @throws RuntimeException if the JSON is no object or an embed is invalid, such as empty or too long
     */
    public static List<MessageEmbed> parseEmbeds(String json) {
        List<MessageEmbed> embeds = new ArrayList<>();
        DataObject dataObject = DataObject.fromJson(json);
        if (dataObject.hasKey("embeds")) {
            var array = dataObject.getArray("embeds");
            for (int i = 0; i < array.length(); i++) {
                embeds.add(EmbedBuilder.fromData(array.getObject(i)).build());
            }
        } else {
            embeds.add(EmbedBuilder.fromData(dataObject).build());
        }
        return embeds;
    }

    /**
     * Retrieves the paged text.
     *
     * @return A list of paged text. If there is no paged text, the list will be empty.
     */
    public List<String> paged() {
        return text;
    }

    /**
     * Checks if the text is paged.
     *
     * @return True if the text is paged, false otherwise.
     */
    public boolean isPaged() {
        return text.size() != 1;
    }

    public M meta() {
        return meta;
    }

    public String tag() {
        return tag;
    }
}
