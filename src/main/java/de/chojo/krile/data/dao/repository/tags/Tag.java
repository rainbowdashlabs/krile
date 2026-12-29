/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags;

import de.chojo.krile.data.access.AuthorData;
import de.chojo.krile.data.access.CategoryData;
import de.chojo.krile.data.base.BaseTag;
import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.Author;
import de.chojo.krile.data.dao.Category;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.repository.tags.tag.Meta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.FileMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.util.Texts;
import de.chojo.sadu.mapper.wrapper.Row;
import de.chojo.sadu.postgresql.types.PostgreSqlTypes;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.utils.TimeFormat;
import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static io.github.kaktushose.jdac.message.placeholder.Entry.entry;
import static org.slf4j.LoggerFactory.getLogger;

public final class Tag extends BaseTag<Meta> {
    private static final Logger log = getLogger(Tag.class);
    private final int id;
    private final String tagId;
    private final Repository repository;
    private String tag;
    private @Nullable List<TagVariant> variants;

    public Tag(
            int id,
            String tagId,
            String tag,
            List<String> text,
            Repository repository,
            CategoryData categories,
            AuthorData authors) {
        super(tag, text);
        this.meta = new Meta(this, categories, authors);
        this.id = id;
        this.tagId = tagId;
        this.tag = tag;
        this.repository = repository;
    }

    public static Tag build(Row row, Repository repository, CategoryData categories, AuthorData authors)
            throws SQLException {
        return new Tag(
                row.getInt("id"),
                row.getString("tag_id"),
                row.getString("tag"),
                row.getList("content"),
                repository,
                categories,
                authors);
    }

    public Repository repository() {
        return repository;
    }

    /**
     * Deletes the tag from the repository.
     *
     * @return true if the deletion is successful, false otherwise.
     */
    public boolean delete() {
        log.info("Deleted tag {} from {}", tagId, repository);
        return query("DELETE FROM tag WHERE id = ?")
                .single(call().bind(id()))
                .delete()
                .changed();
    }

    public int id() {
        return id;
    }

    public String tagId() {
        return tagId;
    }

    /**
     * Generates a link for the file.
     *
     * @return The link for the file as a string.
     */
    public String link() {
        if (repository.source() == Source.KRILE) return repository.tagLink(tagId, "");
        return repository.tagLink(tagId, encodePath(meta.fileMeta().fileName()));
    }

    /**
     * Encodes every segment of a path for a URL, keeping the separators.
     *
     * @param path path with {@code /} as separator
     * @return the encoded path
     */
    static String encodePath(String path) {
        return Arrays.stream(path.split("/"))
                .map(segment ->
                        URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(Collectors.joining("/"));
    }

    /**
     * Updates a tag in the repository with new content.
     *
     * @param raw The RawTag object containing the new content and metadata for the tag.
     */
    public void update(RawTag raw) {
        log.trace("Updating tag {} in {}", tagId, repository);
        @Language("postgresql")
        var insert = """
                UPDATE tag
                SET
                    content = ?,
                    tag = ?
                WHERE id = ?""";

        List<String> text = switch (raw.meta().type()) {
            case TEXT -> raw.splitText();
            case EMBED, COMPONENTS -> List.of(raw.text());
        };

        query(insert)
                .single(call().bind(text, PostgreSqlTypes.TEXT)
                        .bind(raw.meta().tag())
                        .bind(id()))
                .update();
        this.text = text;
        this.tag = raw.meta().tag();
        meta.update(raw);
        updateVariants(raw.meta().type() == TagType.TEXT ? raw.variants() : List.of());
    }

    private void updateVariants(List<TagVariant> variants) {
        query("DELETE FROM tag_variant WHERE tag_id = ?")
                .single(call().bind(id()))
                .delete();
        this.variants = variants;
        if (variants.isEmpty()) return;
        @Language("postgresql")
        var insert = """
                INSERT INTO tag_variant(tag_id, position, name, content)
                SELECT ?, variant.position - 1, variant.name, variant.content
                FROM unnest(?::TEXT[], ?::TEXT[]) WITH ORDINALITY AS variant(name, content, position)""";
        query(insert)
                .single(call().bind(id())
                        .bind(variants.stream().map(TagVariant::name).toList(), PostgreSqlTypes.TEXT)
                        .bind(variants.stream().map(TagVariant::content).toList(), PostgreSqlTypes.TEXT))
                .insert();
    }

    /**
     * The variants of the tag, loaded once.
     *
     * @return the variants in their order, empty for a tag without variants
     */
    @Override
    public List<TagVariant> variants() {
        if (variants == null) {
            variants = query("SELECT name, content FROM tag_variant WHERE tag_id = ? ORDER BY position")
                    .single(call().bind(id()))
                    .map(row -> new TagVariant(row.getString("name"), row.getString("content")))
                    .all();
        }
        return variants;
    }

    /**
     * Generates a MessageEmbed containing information about the tag.
     *
     * @param texts texts in the language of the reader
     * @return A MessageEmbed object containing the tag information.
     */
    public MessageEmbed infoEmbed(Texts texts) {
        Identifier identifier = repository.identifier();
        EmbedBuilder builder = new EmbedBuilder()
                .setAuthor(
                        texts.get("embeds-tag-author", entry("id", tagId), entry("identifier", identifier.toString())),
                        link())
                .setTitle(tag);
        List<String> aliases = meta.aliases().all();
        if (!aliases.isEmpty()) builder.addField(texts.get("words-aliases"), String.join(", ", aliases), true);
        List<String> categories =
                meta.categories().all().stream().map(Category::name).toList();
        if (!categories.isEmpty()) builder.addField(texts.get("words-categories"), String.join(", ", categories), true);
        List<String> authors =
                meta.tagAuthors().all().stream().map(Author::name).distinct().toList();
        if (!authors.isEmpty()) builder.addField(texts.get("words-authors"), String.join(", ", authors), true);

        FileMeta fileMeta = meta.fileMeta();
        var created = fileMeta.created();
        var modified = fileMeta.modified();
        builder.addField(
                texts.get("words-created"),
                "%s %s %s"
                        .formatted(
                                TimeFormat.RELATIVE.format(created.when()),
                                texts.get("words-by"),
                                created.who().name()),
                true);
        builder.addField(
                texts.get("words-modified"),
                "%s %s %s"
                        .formatted(
                                TimeFormat.RELATIVE.format(modified.when()),
                                texts.get("words-by"),
                                modified.who().name()),
                true);
        builder.addField(
                "",
                "%s: [%s](%s) | [%s](%s)"
                        .formatted(
                                texts.get("words-links"),
                                texts.get("words-file"),
                                link(),
                                texts.get("words-repository"),
                                repository.link()),
                false);
        return builder.build();
    }
}
