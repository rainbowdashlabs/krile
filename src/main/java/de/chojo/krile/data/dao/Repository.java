/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.RepositoryLocation;
import de.chojo.krile.data.access.AuthorData;
import de.chojo.krile.data.access.CategoryData;
import de.chojo.krile.data.dao.repository.Data;
import de.chojo.krile.data.dao.repository.Meta;
import de.chojo.krile.data.dao.repository.RepositoryMeta;
import de.chojo.krile.data.dao.repository.RepositoryToken;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.repository.Tags;
import de.chojo.krile.data.dao.repository.tags.RelatedTagWarning;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.util.Texts;
import de.chojo.sadu.mapper.wrapper.Row;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.utils.TimeFormat;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static java.util.Objects.requireNonNullElse;

public class Repository {
    private final int id;
    private final String url;
    private final Identifier identifier;
    private final String directory;
    private final Source source;
    private final Configuration configuration;
    private final Data data;
    private final Meta meta;
    private final Tags tags;
    private final RepositoryToken token;

    public Repository(
            int id,
            String url,
            String identifier,
            String directory,
            Source source,
            Configuration configuration,
            CategoryData categories,
            AuthorData authors) {
        this.id = id;
        this.url = url;
        this.identifier = Identifier.parse(identifier).get();
        this.directory = directory;
        this.source = source;
        this.configuration = configuration;
        data = new Data(this);
        meta = new Meta(this, categories);
        tags = new Tags(this, categories, authors);
        token = new RepositoryToken(this);
    }

    public static Repository build(Row row, Configuration configuration, CategoryData categories, AuthorData authors)
            throws SQLException {
        return new Repository(
                row.getInt("id"),
                row.getString("url"),
                row.getString("identifier"),
                row.getString("directory"),
                Source.valueOf(row.getString("source")),
                configuration,
                categories,
                authors);
    }

    /**
     * Where the tags of this repository come from.
     *
     * @return the source
     */
    public Source source() {
        return source;
    }

    /**
     * Updates the repository by calling the update methods for meta, data, and tags.
     *
     * @param repository the RawRepository to be updated
     * @return related tags that were left out because they do not resolve
     * @throws ParsingException if there is an error in parsing the repository data
     * @throws ImportException  if there is an error in importing the updated data
     */
    public List<RelatedTagWarning> update(RawRepository repository) throws ParsingException, ImportException {
        meta.update(repository);
        data.update(repository);
        return tags.update(repository);
    }

    public int id() {
        return id;
    }

    public String url() {
        return url;
    }

    public Identifier identifier() {
        return identifier;
    }

    /**
     * Generates a directory link for the given path by appending the directory, identifier path, and
     * repositoryLocation dir path. A repository on Krile has no directories and links its web page.
     *
     * @param path the path to generate a directory link for
     * @return the generated directory link
     */
    public String directoryLink(String path) {
        if (source == Source.KRILE) return url;
        if (directory != null && !directory.isBlank()) path = directory + "/" + path;
        if (identifier.path() != null) path = identifier.path() + "/" + path;
        RepositoryLocation repositoryLocation =
                configuration.main().repositories().find(identifier).get();
        return repositoryLocation.dirPath(
                identifier.user(), identifier.repo(), data.get().branch(), path);
    }

    /**
     * Generates a link to a file of the repository. A repository on Krile has no files and links its web page.
     *
     * @param path path of the file relative to the directory of this Krile repository, already URL-encoded
     * @return the generated file link
     */
    public String fileLink(String path) {
        if (source == Source.KRILE) return url;
        if (identifier.path() != null) path = identifier.path() + "/" + path;
        RepositoryLocation repositoryLocation =
                configuration.main().repositories().find(identifier).get();
        return repositoryLocation.filePath(
                identifier.user(), identifier.repo(), data.get().branch(), path);
    }

    public Data data() {
        return data;
    }

    /**
     * Counts the guilds that use this repository.
     *
     * @return the number of guilds
     */
    public int guildCount() {
        return query("SELECT count(1) AS count FROM guild_repository WHERE repository_id = ?")
                .single(call().bind(id))
                .map(row -> row.getInt("count"))
                .first()
                .orElse(0);
    }

    /**
     * Deletes the repository. Its tags, metadata, owners and the subscriptions of guilds go with it.
     */
    public void delete() {
        query("DELETE FROM repository WHERE id = ?").single(call().bind(id)).delete();
    }

    public Meta meta() {
        return meta;
    }

    public Tags tags() {
        return tags;
    }

    public RepositoryToken token() {
        return token;
    }

    public String link() {
        return directoryLink("");
    }

    /**
     * Links a tag of this repository: its file on the platform for git, its web page for a repository on Krile.
     *
     * @param tagId    id of the tag
     * @param fileName path of its file relative to the directory, for git
     * @return the link
     */
    public String tagLink(String tagId, String fileName) {
        if (source == Source.KRILE)
            return url + "/tags/"
                    + URLEncoder.encode(tagId, StandardCharsets.UTF_8).replace("+", "%20");
        return fileLink(fileName);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Repository that = (Repository) o;

        return identifier.equals(that.identifier);
    }

    /**
     * Generates an embed message with information about a repository.
     *
     * @param texts texts in the language of the reader
     * @return the generated embed message
     */
    public MessageEmbed infoEmbed(Texts texts) {
        List<String> categories =
                meta.categories().all().stream().map(Category::name).toList();
        RepositoryMeta meta = this.meta.get();
        Data.RepositoryData data = this.data.get();
        EmbedBuilder builder = new EmbedBuilder()
                .setAuthor(identifier.toString())
                .setTitle(requireNonNullElse(meta.name(), identifier.name()), link());
        if (meta.description() != null) builder.setDescription(meta.description());
        if (meta.language() != null) builder.addField(texts.get("words-language"), meta.language(), true);
        builder.addField(texts.get("words-public"), texts.get(meta.visible() ? "words-yes" : "words-no"), true);
        if (!categories.isEmpty()) builder.addField(texts.get("words-categories"), String.join(", ", categories), true);
        builder.addField(texts.get("words-tags"), String.valueOf(tags.count()), true);
        List<Long> owners = this.meta.owners().all();
        if (!owners.isEmpty()) {
            builder.addField(
                    texts.get("words-owners"),
                    owners.stream()
                            .map(UserSnowflake::fromId)
                            .map(UserSnowflake::getAsMention)
                            .collect(Collectors.joining(", ")),
                    true);
        }
        if (meta.invite() != null) {
            builder.addField(
                    texts.get("embeds-repository-community"), "[%s](%s)".formatted(meta.invite(), meta.invite()), true);
        }
        builder.addBlankField(false);
        if (source == Source.GIT) {
            builder.addField(
                    texts.get("words-status"),
                    "%s / %s"
                            .formatted(
                                    data.commit()
                                            .substring(
                                                    0, Math.min(8, data.commit().length())),
                                    data.branch()),
                    true);
            builder.addField(
                    texts.get("embeds-repository-last-checked"), TimeFormat.RELATIVE.format(data.checked()), true);
        }
        builder.addField(texts.get("embeds-repository-last-update"), TimeFormat.RELATIVE.format(data.updated()), true);
        // TODO add rankings and metrics c:
        return builder.build();
    }

    @Override
    public int hashCode() {
        return identifier.hashCode();
    }

    @Override
    public String toString() {
        return identifier.toString();
    }

    /**
     * Marks the repository as checked.
     * The checked time will be updated to the current time.
     */
    public void checked() {
        data.checked();
    }

    /**
     * Updates the repository status to indicate a failed update with the given reason.
     *
     * @param reason the reason for the update failure
     */
    public void updateFailed(String reason) {
        data.updateFailed(reason);
    }
}
