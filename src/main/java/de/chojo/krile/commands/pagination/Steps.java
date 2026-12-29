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
import net.dv8tion.jda.api.components.buttons.ButtonStyle;

import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Shows {@link Pages} as the steps of a tutorial, one at a time, with a button back and a button to the next step.
 * The last step offers to finish instead, which leaves the last step without the step buttons.
 * <p>
 * Unlike paging, the steps do not wrap around. The steps and the current one are kept in the conversation of the
 * reply, so the buttons work as long as the conversation lives and end with it.
 */
@Interaction
public class Steps {
    private static final String STATE = "steps";

    /**
     * Replies with the first step and a further JDA-Commands component, such as a menu, in its own row.
     *
     * @param event     event to reply to
     * @param pages     the steps, at least two
     * @param ephemeral whether only the user sees the reply
     * @param component further component, shown in its own row
     */
    public static void reply(
            ReplyableEvent<?> event, Pages pages, boolean ephemeral, Optional<Component<?, ?, ?, ?>> component) {
        State state = new State(pages, 0, false, component);
        event.keyValueStore().put(STATE, state);
        send(Replies.newMessage(event).ephemeral(ephemeral), state, Texts.of(event));
    }

    @Button(emoji = "◀️", style = ButtonStyle.SECONDARY)
    public void back(ComponentEvent event) {
        move(event, State::back);
    }

    @Button(emoji = "▶️", style = ButtonStyle.PRIMARY)
    public void next(ComponentEvent event) {
        move(event, State::next);
    }

    @Button(emoji = "✔️", style = ButtonStyle.SUCCESS)
    public void done(ComponentEvent event) {
        move(event, State::finished);
    }

    private void move(ComponentEvent event, UnaryOperator<State> change) {
        State state = event.keyValueStore().getOrThrow(STATE, State.class);
        if (!state.pages().mayTurn(event.getUser().getIdLong())) {
            Replies.newMessage(event).ephemeral(true).reply("❌");
            return;
        }
        State moved = change.apply(state);
        event.keyValueStore().put(STATE, moved);
        send(event.with().keepComponents(false), moved, Texts.of(event));
    }

    private static void send(ConfigurableReply reply, State state, Texts texts) {
        SendableReply message = reply.builder(builder -> state.pages().render(state.current(), builder, texts));
        if (!state.done()) {
            message = message.components(
                    Component.button(Steps.class, "back")
                            .label(texts.get("command-tag-step-back"))
                            .enabled(!state.first()),
                    state.last()
                            ? Component.button(Steps.class, "done").label(texts.get("command-tag-step-done"))
                            : Component.button(Steps.class, "next").label(texts.get("command-tag-step-next")));
        }
        if (state.component().isPresent())
            message = message.components(state.component().get());
        message.reply();
    }

    /**
     * Where a reader stands in the steps.
     *
     * @param pages     the steps
     * @param current   the step shown, counted from 0
     * @param done      whether the reader finished, which removes the step buttons
     * @param component further component shown below the steps
     */
    record State(Pages pages, int current, boolean done, Optional<Component<?, ?, ?, ?>> component) {
        State back() {
            return new State(pages, Math.max(0, current - 1), done, component);
        }

        State next() {
            return new State(pages, Math.min(pages.count() - 1, current + 1), done, component);
        }

        boolean first() {
            return current == 0;
        }

        boolean last() {
            return current == pages.count() - 1;
        }

        State finished() {
            return new State(pages, current, true, component);
        }
    }
}
