/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.dao.TagGuild;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.GenericInteractionCreateEvent;
import org.intellij.lang.annotations.Language;

import java.util.List;
import java.util.Optional;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

public class GuildData {
    private final Configuration configuration;
    private final AuthorData authors;
    private final CategoryData categories;

    public GuildData(Configuration configuration, AuthorData authors, CategoryData categories) {
        this.configuration = configuration;
        this.authors = authors;
        this.categories = categories;
    }

    /**
     * The guilds that turned tags into their own commands.
     *
     * @return the guild ids
     */
    public List<Long> tagCommandGuilds() {
        return query("SELECT DISTINCT guild_id FROM guild_tag_command")
                .single()
                .map(row -> row.getLong("guild_id"))
                .all();
    }

    /**
     * The guilds that use a repository.
     *
     * @param repositoryId id of the repository
     * @return the guild ids
     */
    public List<Long> guildsUsing(int repositoryId) {
        return query("SELECT guild_id FROM guild_repository WHERE repository_id = ?")
                .single(call().bind(repositoryId))
                .map(row -> row.getLong("guild_id"))
                .all();
    }

    /**
     * The channel a guild set for reports about repositories that belong to it.
     *
     * @param guildId id of the guild
     * @return the channel id, or empty when the guild set none
     */
    public Optional<Long> reportChannel(long guildId) {
        return query("SELECT report_channel FROM guild_settings WHERE guild_id = ? AND report_channel IS NOT NULL")
                .single(call().bind(guildId))
                .map(row -> row.getLong("report_channel"))
                .first();
    }

    /**
     * Sets the channel for reports about repositories that belong to the guild.
     *
     * @param guildId   id of the guild
     * @param channelId id of the channel
     */
    public void reportChannel(long guildId, long channelId) {
        @Language("postgresql")
        var upsert = """
                INSERT INTO guild_settings(guild_id, report_channel) VALUES (?, ?)
                ON CONFLICT(guild_id) DO UPDATE SET report_channel = excluded.report_channel""";
        query(upsert).single(call().bind(guildId).bind(channelId)).insert();
    }

    /**
     * Stops reports for the guild.
     *
     * @param guildId id of the guild
     */
    public void disableReports(long guildId) {
        query("UPDATE guild_settings SET report_channel = NULL WHERE guild_id = ?")
                .single(call().bind(guildId))
                .update();
    }

    /**
     * Creates a TagGuild object.
     *
     * @param guild The Guild object to be associated with the TagGuild.
     * @return A new TagGuild object.
     */
    public TagGuild guild(Guild guild) {
        return new TagGuild(guild, configuration, categories, authors);
    }

    /**
     * Creates a TagGuild instance based on the specified GenericInteractionCreateEvent.
     *
     * @param event The GenericInteractionCreateEvent that triggered the guild creation.
     * @return A new TagGuild instance.
     */
    public TagGuild guild(GenericInteractionCreateEvent event) {
        return new TagGuild(event.getGuild(), configuration, categories, authors);
    }
}
