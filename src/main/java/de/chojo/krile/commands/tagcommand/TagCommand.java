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
import io.github.kaktushose.jdac.annotations.interactions.RuntimeInteraction;
import io.github.kaktushose.jdac.definitions.interactions.command.RuntimeCommand;
import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Shows the tag a guild turned into its own slash command. The {@link de.chojo.krile.service.TagCommandService}
 * registers one command per stored tag command, all of a group together, with this class as handler.
 */
@RuntimeInteraction
public class TagCommand implements RuntimeCommand.Handler {
    private final GuildData guilds;

    @Inject
    public TagCommand(GuildData guilds) {
        this.guilds = guilds;
    }

    /**
     * Shows the tag the guild stored for the full name of this command, like {@code /tag} does.
     *
     * @param event     event of the command
     * @param arguments option values, tag commands have none
     */
    @Override
    public void handle(CommandEvent event, List<@Nullable Object> arguments) {
        event.deferReply(false);
        TagGuild guild = guilds.guild(event.getGuild());
        TagMessages.showFound(
                event, guild, guild.commands().tag(event.jdaEvent().getFullCommandName()));
    }
}
