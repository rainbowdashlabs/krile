/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tagcommand;

import com.google.inject.Inject;
import de.chojo.krile.commands.tag.TagMessages;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.dao.TagGuild;
import io.github.kaktushose.jdac.annotations.interactions.Command;
import io.github.kaktushose.jdac.annotations.interactions.RuntimeInteraction;
import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;

/**
 * A tag a guild turned into its own slash command. Registered once per guild and command name by the
 * {@link de.chojo.krile.service.TagCommandService}.
 */
@RuntimeInteraction
public class TagCommand {
    private final GuildData guilds;

    @Inject
    public TagCommand(GuildData guilds) {
        this.guilds = guilds;
    }

    /**
     * Shows the tag the guild stored for the name of this command, like {@code /tag show} does.
     *
     * @param event event of the command
     */
    @Command
    public void show(CommandEvent event) {
        event.deferReply(false);
        TagGuild guild = guilds.guild(event.getGuild());
        TagMessages.showFound(
                event, guild, guild.commands().tag(event.jdaEvent().getName()));
    }
}
