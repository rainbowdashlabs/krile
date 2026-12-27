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
import io.github.kaktushose.jdac.annotations.interactions.Interaction;
import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;

/**
 * Shows the tag a guild turned into its own slash command. The {@link de.chojo.krile.service.TagCommandService}
 * registers one command per stored tag command, all of a group together, with {@link #onTag(CommandEvent)} as target.
 */
@Interaction
public class TagCommand {
    /** The method every tag command runs. */
    public static final String METHOD = "onTag";

    private final GuildData guilds;

    @Inject
    public TagCommand(GuildData guilds) {
        this.guilds = guilds;
    }

    /**
     * Shows the tag the guild stored for the full name of this command, like {@code /tag} does.
     *
     * @param event event of the command
     */
    @Command(dynamic = true)
    public void onTag(CommandEvent event) {
        event.deferReply(false);
        TagGuild guild = guilds.guild(event.getGuild());
        TagMessages.showFound(
                event, guild, guild.commands().tag(event.jdaEvent().getFullCommandName()));
    }
}
