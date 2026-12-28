/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import com.google.inject.Inject;
import de.chojo.krile.commands.Replies;
import de.chojo.krile.data.access.TagData;
import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.util.Numbers;
import io.github.kaktushose.jdac.annotations.interactions.Interaction;
import io.github.kaktushose.jdac.annotations.interactions.StringMenu;
import io.github.kaktushose.jdac.dispatching.events.interactions.ComponentEvent;
import io.github.kaktushose.jdac.dispatching.reply.Component;
import io.github.kaktushose.jdac.dispatching.reply.dynamic.menu.StringSelectComponent;
import net.dv8tion.jda.api.entities.Message;

import java.util.List;
import java.util.Optional;

/**
 * The menu of the variants of a tag, below its card. The user who called the tag switches the message to the chosen
 * variant; anyone else sees the chosen variant in a reply only they see.
 * <p>
 * Each option holds the id of the tag and the position of the variant, and the menu is independent, so it keeps working
 * after a restart.
 */
@Interaction
public class VariantMenu {
    private final TagData tags;

    @Inject
    public VariantMenu(TagData tags) {
        this.tags = tags;
    }

    /**
     * Builds the menu of the variants of a tag.
     *
     * @param tag   the tag, with at least one variant
     * @param shown the position of the variant shown
     * @return the menu, with the shown variant chosen
     */
    public static StringSelectComponent menu(Tag tag, int shown) {
        StringSelectComponent menu =
                Component.stringSelect(VariantMenu.class, "onVariant").independent(true);
        List<TagVariant> variants = tag.variants();
        for (int index = 0; index < variants.size(); index++) {
            menu = menu.option(variants.get(index).name(), value(tag.id(), index));
        }
        return menu.defaultValues(value(tag.id(), shown));
    }

    @StringMenu("command-tag-variant-placeholder")
    public void onVariant(ComponentEvent event, List<String> selection) {
        Optional<Choice> choice = selection.stream().findFirst().flatMap(VariantMenu::choice);
        Optional<Tag> tag = choice.flatMap(chosen -> tags.byId(chosen.tagId()));
        if (choice.isEmpty()
                || tag.isEmpty()
                || choice.get().variant() >= tag.get().variants().size()) {
            Replies.newMessage(event).ephemeral(true).reply("error-tag-notfound");
            return;
        }
        if (calledBy(event)) {
            TagMessages.switchVariant(event, tag.get(), choice.get().variant());
        } else {
            TagMessages.showVariantPrivately(event, tag.get(), choice.get().variant());
        }
    }

    private static boolean calledBy(ComponentEvent event) {
        Message.InteractionMetadata called = event.jdaEvent().getMessage().getInteractionMetadata();
        return called != null && called.getUser().getIdLong() == event.getUser().getIdLong();
    }

    static String value(int tagId, int variant) {
        return tagId + ":" + variant;
    }

    /**
     * Reads an option of the menu.
     *
     * @param value the value of the option, the id of the tag and the position of the variant
     * @return the choice, or empty when the value is no option of this menu
     */
    static Optional<Choice> choice(String value) {
        String[] parts = value.split(":", -1);
        if (parts.length != 2) return Optional.empty();
        Optional<Integer> tagId = Numbers.parseInt(parts[0]);
        Optional<Integer> variant = Numbers.parseInt(parts[1]).filter(position -> position >= 0);
        if (tagId.isEmpty() || variant.isEmpty()) return Optional.empty();
        return Optional.of(new Choice(tagId.get(), variant.get()));
    }

    /**
     * A chosen variant.
     *
     * @param tagId   the id of the tag
     * @param variant the position of the variant
     */
    record Choice(int tagId, int variant) {}
}
