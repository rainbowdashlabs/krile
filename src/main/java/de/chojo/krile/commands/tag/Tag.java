/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import com.google.inject.Inject;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.dao.TagGuild;
import io.github.kaktushose.jdac.annotations.interactions.AutoComplete;
import io.github.kaktushose.jdac.annotations.interactions.Command;
import io.github.kaktushose.jdac.annotations.interactions.Interaction;
import io.github.kaktushose.jdac.annotations.interactions.Param;
import io.github.kaktushose.jdac.dispatching.events.interactions.AutoCompleteEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;

/**
 * Shows a tag of the repositories the guild uses.
 */
@Interaction("tag")
public class Tag {
    private final GuildData guilds;

    @Inject
    public Tag(GuildData guilds) {
        this.guilds = guilds;
    }

    @Command(desc = "Retrieve a tag")
    public void show(CommandEvent event, @Param(name = "tag", value = "Get a tag") String tag) {
        event.deferReply(false);
        TagGuild guild = guilds.guild(event.getGuild());
        TagMessages.showFound(event, guild, guild.tags().resolveTag(tag));
    }

    @AutoComplete(value = "show", options = "tag")
    public void completeTag(AutoCompleteEvent event) {
        TagCompletion.complete(event, guilds.guild(event.getGuild()));
    }
}
