/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.data.DatabaseTest;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GuildSettingsServiceTest extends DatabaseTest {
    private static final long GUILD = 91;
    private GuildSettingsService settings;

    @BeforeEach
    void setUp() {
        settings = new GuildSettingsService(data().guilds());
        settings.disableReports(GUILD);
    }

    private static GuildMessageChannel channel(long id, boolean mayPost) {
        GuildMessageChannel channel = mock(GuildMessageChannel.class, RETURNS_DEEP_STUBS);
        when(channel.getIdLong()).thenReturn(id);
        when(channel.getAsMention()).thenReturn("<#" + id + ">");
        when(channel.getGuild().getIdLong()).thenReturn(GUILD);
        when(channel.canTalk()).thenReturn(true);
        when(channel.getGuild().getSelfMember().hasPermission(channel, Permission.MESSAGE_EMBED_LINKS))
                .thenReturn(mayPost);
        return channel;
    }

    @Test
    void storesAChannelKrileCanPostIn() {
        settings.reportChannel(channel(5, true));

        assertEquals(Optional.of(5L), settings.reportChannel(GUILD));
    }

    @Test
    void refusesAChannelKrileCannotPostInAndKeepsTheOldOne() {
        settings.reportChannel(channel(5, true));

        Refusal refusal = assertThrows(Refusal.class, () -> settings.reportChannel(channel(6, false)));

        assertEquals(RefusalCode.REPORT_CHANNEL_PERMISSIONS, refusal.code());
        assertEquals("<#6>", refusal.detail().orElseThrow());
        assertEquals(Optional.of(5L), settings.reportChannel(GUILD));
    }

    @Test
    void disablingRemovesTheChannel() {
        settings.reportChannel(channel(5, true));

        settings.disableReports(GUILD);

        assertEquals(Optional.empty(), settings.reportChannel(GUILD));
    }
}
