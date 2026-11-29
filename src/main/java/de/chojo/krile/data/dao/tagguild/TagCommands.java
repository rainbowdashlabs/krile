/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.tagguild;

import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.Tag;
import org.intellij.lang.annotations.Language;

import java.util.List;
import java.util.Optional;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * The tags a guild uses as its own slash commands.
 */
public class TagCommands {
    private final TagGuild guild;

    public TagCommands(TagGuild guild) {
        this.guild = guild;
    }

    /**
     * Lists the tag commands of the guild. Commands whose tag no longer belongs to one of the guild's repositories are
     * deleted first.
     *
     * @return the tag commands, ordered by name
     */
    public List<GuildTagCommand> list() {
        @Language("postgresql")
        var delete = """
                DELETE FROM guild_tag_command c
                WHERE c.guild_id = ?
                  AND NOT exists(SELECT 1
                                 FROM tag t
                                          JOIN guild_repository gr ON gr.repository_id = t.repository_id
                                 WHERE t.id = c.tag_id
                                   AND gr.guild_id = c.guild_id)""";
        query(delete).single(call().bind(guild.id())).delete();

        @Language("postgresql")
        var select = """
                SELECT c.name, c.tag_id, t.tag
                FROM guild_tag_command c
                         JOIN tag t ON t.id = c.tag_id
                WHERE c.guild_id = ?
                ORDER BY c.name""";
        return query(select)
                .single(call().bind(guild.id()))
                .map(row -> new GuildTagCommand(row.getString("name"), row.getInt("tag_id"), row.getString("tag")))
                .all();
    }

    /**
     * Lists the names of the guild's tag commands, without deleting commands of repositories the guild no longer uses.
     *
     * @return the names, ordered by name
     */
    public List<String> names() {
        @Language("postgresql")
        var select = """
                SELECT name FROM guild_tag_command WHERE guild_id = ? ORDER BY name""";
        return query(select)
                .single(call().bind(guild.id()))
                .map(row -> row.getString("name"))
                .all();
    }

    /**
     * Adds a tag command.
     *
     * @param tag  the tag the command shows
     * @param name the name of the command
     * @return {@code false} if the guild already has a tag command with this name
     */
    public boolean add(Tag tag, String name) {
        @Language("postgresql")
        var insert = """
                INSERT INTO guild_tag_command(guild_id, tag_id, name) VALUES (?, ?, ?) ON CONFLICT DO NOTHING""";
        return query(insert)
                .single(call().bind(guild.id()).bind(tag.id()).bind(name))
                .insert()
                .changed();
    }

    /**
     * Removes a tag command.
     *
     * @param name the name of the command
     * @return {@code false} if the guild has no tag command with this name
     */
    public boolean remove(String name) {
        @Language("postgresql")
        var delete = """
                DELETE FROM guild_tag_command WHERE guild_id = ? AND name = ?""";
        return query(delete).single(call().bind(guild.id()).bind(name)).delete().changed();
    }

    /**
     * Gets the tag a command shows.
     *
     * @param name the name of the command
     * @return the tag, or empty if the guild has no tag command with this name or the tag is gone
     */
    public Optional<Tag> tag(String name) {
        @Language("postgresql")
        var select = """
                SELECT tag_id FROM guild_tag_command WHERE guild_id = ? AND name = ?""";
        return query(select)
                .single(call().bind(guild.id()).bind(name))
                .map(row -> row.getInt("tag_id"))
                .first()
                .flatMap(id -> guild.tags().getById(id));
    }

    /**
     * A tag command of a guild.
     *
     * @param name  the name of the command
     * @param tagId the id of the tag the command shows
     * @param tag   the name of the tag the command shows
     */
    public record GuildTagCommand(String name, int tagId, String tag) {}
}
