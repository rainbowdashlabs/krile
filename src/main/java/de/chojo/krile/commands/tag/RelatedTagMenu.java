/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import com.google.inject.Inject;
import de.chojo.krile.commands.Replies;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.TagData;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import de.chojo.krile.util.Numbers;
import io.github.kaktushose.jdac.annotations.interactions.Interaction;
import io.github.kaktushose.jdac.annotations.interactions.StringMenu;
import io.github.kaktushose.jdac.dispatching.events.interactions.ComponentEvent;
import io.github.kaktushose.jdac.dispatching.reply.Component;
import io.github.kaktushose.jdac.dispatching.reply.dynamic.menu.StringSelectComponent;
import net.dv8tion.jda.api.components.selections.SelectOption;

import java.util.List;
import java.util.Optional;

/**
 * The menu of related tags below a tag. Choosing a tag shows it only to the user who chose it.
 * <p>
 * The menu is an independent component: the chosen value is the tag id, so it works after a restart as well. A use is
 * counted for the guild only when the guild uses the repository of the tag.
 */
@Interaction
public class RelatedTagMenu {
    private final TagData tags;
    private final GuildData guilds;

    @Inject
    public RelatedTagMenu(TagData tags, GuildData guilds) {
        this.tags = tags;
        this.guilds = guilds;
    }

    /**
     * Builds the menu for related tags.
     *
     * @param related related tags, at least one
     * @return the menu
     */
    public static StringSelectComponent menu(List<RelatedTag> related) {
        StringSelectComponent menu =
                Component.stringSelect(RelatedTagMenu.class, "onRelated").independent(true);
        for (RelatedTag tag : related) {
            menu = menu.option(label(tag.tag()), String.valueOf(tag.id()));
        }
        return menu;
    }

    private static String label(String tag) {
        if (tag.length() <= SelectOption.LABEL_MAX_LENGTH) return tag;
        return tag.substring(0, SelectOption.LABEL_MAX_LENGTH - 1) + "…";
    }

    @StringMenu("command-tag-related-placeholder")
    public void onRelated(ComponentEvent event, List<String> selection) {
        Optional<Tag> tag =
                selection.stream().findFirst().flatMap(Numbers::parseInt).flatMap(tags::byId);
        if (tag.isEmpty()) {
            Replies.newMessage(event).ephemeral(true).reply("error-tag-notfound");
            return;
        }
        countUse(event, tag.get());
        TagMessages.showPrivately(event, tag.get());
    }

    private void countUse(ComponentEvent event, Tag tag) {
        if (event.getGuild() == null) return;
        TagGuild guild = guilds.guild(event.getGuild());
        if (guild.repositories().byId(tag.repository().id()).isEmpty()) return;
        guild.tags().used(tag);
    }
}
