/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands;

import io.github.kaktushose.jdac.dispatching.events.ReplyableEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.ComponentEvent;
import io.github.kaktushose.jdac.dispatching.reply.ConfigurableReply;

/**
 * Starts replies that always become a new message.
 * <p>
 * On a component event, JDA-Commands edits the message of the component by default. A tag chosen from a menu below a
 * public tag would then replace that tag for everyone, so such replies send a new message without copying the
 * components.
 */
public final class Replies {
    private Replies() {}

    /**
     * Starts a reply that is sent as a new message.
     *
     * @param event event to reply to
     * @return the reply
     */
    public static ConfigurableReply newMessage(ReplyableEvent<?> event) {
        if (event instanceof ComponentEvent component) {
            return component.with().editReply(false).keepComponents(false);
        }
        return event.with();
    }
}
