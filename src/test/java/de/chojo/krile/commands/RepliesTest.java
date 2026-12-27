/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands;

import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.ComponentEvent;
import io.github.kaktushose.jdac.dispatching.reply.ConfigurableReply;
import io.github.kaktushose.jdac.dispatching.reply.EditableConfigurableReply;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RepliesTest {
    @Test
    void componentRepliesBecomeNewMessagesWithoutComponents() {
        ComponentEvent event = mock(ComponentEvent.class);
        EditableConfigurableReply reply = mock(EditableConfigurableReply.class);
        when(event.with()).thenReturn(reply);
        when(reply.editReply(false)).thenReturn(reply);
        when(reply.keepComponents(false)).thenReturn(reply);

        assertSame(reply, Replies.newMessage(event));
        verify(reply).editReply(false);
        verify(reply).keepComponents(false);
    }

    @Test
    void commandRepliesStayAsTheyAre() {
        CommandEvent event = mock(CommandEvent.class);
        ConfigurableReply reply = mock(ConfigurableReply.class);
        when(event.with()).thenReturn(reply);

        assertSame(reply, Replies.newMessage(event));
    }
}
