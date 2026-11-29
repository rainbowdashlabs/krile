/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.pagination;

import de.chojo.krile.commands.Replies;
import de.chojo.krile.util.Texts;
import io.github.kaktushose.jdac.annotations.interactions.Button;
import io.github.kaktushose.jdac.annotations.interactions.Interaction;
import io.github.kaktushose.jdac.dispatching.events.ReplyableEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.ComponentEvent;
import io.github.kaktushose.jdac.dispatching.reply.Component;
import io.github.kaktushose.jdac.dispatching.reply.ConfigurableReply;
import io.github.kaktushose.jdac.dispatching.reply.SendableReply;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.actionrow.ActionRowChildComponent;
import net.dv8tion.jda.api.components.buttons.ButtonStyle;

import java.util.List;
import java.util.Optional;

/**
 * Shows {@link Pages} one at a time, with buttons to the previous and the next page.
 * <p>
 * The pages and the current position are kept in the conversation of the reply, so paging works as long as the
 * conversation lives and ends with it.
 */
@Interaction
public class Pagination {
    private static final String STATE = "pagination";

    /**
     * Replies with the first page.
     *
     * @param event     event to reply to
     * @param pages     pages to show, at least one
     * @param ephemeral whether only the user sees the reply
     * @param buttons   further buttons shown in their own row, may be empty
     */
    public static void reply(
            ReplyableEvent<?> event, Pages pages, boolean ephemeral, List<? extends ActionRowChildComponent> buttons) {
        reply(event, pages, ephemeral, buttons, Optional.empty());
    }

    /**
     * Replies with the first page and a further JDA-Commands component, such as a menu, in its own row.
     *
     * @param event     event to reply to
     * @param pages     pages to show, at least one
     * @param ephemeral whether only the user sees the reply
     * @param buttons   further buttons shown in their own row, may be empty
     * @param component further component, shown in its own row
     */
    public static void reply(
            ReplyableEvent<?> event,
            Pages pages,
            boolean ephemeral,
            List<? extends ActionRowChildComponent> buttons,
            Optional<Component<?, ?, ?, ?>> component) {
        State state = new State(pages, 0, List.copyOf(buttons), component);
        event.keyValueStore().put(STATE, state);
        send(Replies.newMessage(event).ephemeral(ephemeral), state, Texts.of(event));
    }

    @Button(emoji = "◀️", style = ButtonStyle.SECONDARY)
    public void previous(ComponentEvent event) {
        move(event, -1);
    }

    @Button(emoji = "▶️", style = ButtonStyle.SECONDARY)
    public void next(ComponentEvent event) {
        move(event, 1);
    }

    private void move(ComponentEvent event, int step) {
        State state = event.keyValueStore().getOrThrow(STATE, State.class);
        if (!state.pages().mayTurn(event.getUser().getIdLong())) {
            Replies.newMessage(event).ephemeral(true).reply("❌");
            return;
        }
        State turned = new State(
                state.pages(),
                Math.floorMod(state.current() + step, state.pages().count()),
                state.buttons(),
                state.component());
        event.keyValueStore().put(STATE, turned);
        send(event.with().keepComponents(false), turned, Texts.of(event));
    }

    @Button(style = ButtonStyle.SECONDARY)
    public void page(ComponentEvent event) {}

    private static void send(ConfigurableReply reply, State state, Texts texts) {
        SendableReply message = reply.builder(builder -> {
                    state.pages().render(state.current(), builder, texts);
                    if (!state.buttons().isEmpty()) builder.addComponents(ActionRow.of(state.buttons()));
                })
                .components(
                        Component.button(Pagination.class, "previous"),
                        Component.button(Pagination.class, "page")
                                .label("%d/%d"
                                        .formatted(
                                                state.current() + 1,
                                                state.pages().count()))
                                .enabled(false),
                        Component.button(Pagination.class, "next"));
        if (state.component().isPresent())
            message = message.components(state.component().get());
        message.reply();
    }

    private record State(
            Pages pages,
            int current,
            List<? extends ActionRowChildComponent> buttons,
            Optional<Component<?, ?, ?, ?>> component) {}
}
