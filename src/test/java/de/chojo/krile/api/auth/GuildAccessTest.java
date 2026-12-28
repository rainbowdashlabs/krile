/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import de.chojo.krile.data.dao.WebSession;
import dev.chojo.aether.discordoauth.pojo.DiscordGuild;
import dev.chojo.aether.discordoauth.service.DiscordClient;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GuildAccessTest {
    private static final long USER = 42;
    private static final String ADMINISTRATOR = Long.toString(Permission.ADMINISTRATOR.getRawValue());
    private static final String MANAGE_SERVER = Long.toString(Permission.MANAGE_SERVER.getRawValue());

    private final WebSession session = mock(WebSession.class);
    private final ShardManager shardManager = mock(ShardManager.class);
    private final DiscordClient discord = mock(DiscordClient.class);
    private GuildAccess access;
    private Guild admin;

    @BeforeEach
    void setUp() {
        when(session.userId()).thenReturn(USER);
        when(discord.guilds(session))
                .thenReturn(List.of(
                        guild("1", ADMINISTRATOR, false),
                        guild("2", MANAGE_SERVER, true),
                        guild("3", MANAGE_SERVER, false),
                        guild("4", ADMINISTRATOR, false)));
        admin = botGuild("1");
        botGuild("2");
        botGuild("3");
        access = new GuildAccess(() -> shardManager, discord);
    }

    private static DiscordGuild guild(String id, String permissions, boolean owner) {
        return new DiscordGuild(id, "Guild " + id, null, permissions, permissions, owner);
    }

    private Guild botGuild(String id) {
        Guild guild = mock(Guild.class, RETURNS_DEEP_STUBS);
        when(guild.getId()).thenReturn(id);
        when(shardManager.getGuildById(id)).thenReturn(guild);
        return guild;
    }

    @Test
    void administratorsAndOwnersManageTheGuildsKrileIsIn() {
        List<String> managed =
                access.managed(session).stream().map(Guild::getId).toList();

        assertEquals(List.of("1", "2"), managed);
    }

    @Test
    void listsEveryAdministratedGuildAndMarksThoseKrileIsIn() {
        List<GuildAccess.AdministratedGuild> administrated = access.administrated(session);

        assertEquals(
                List.of("1", "2", "4"),
                administrated.stream().map(GuildAccess.AdministratedGuild::id).toList());
        assertEquals(
                List.of(true, true, false),
                administrated.stream()
                        .map(GuildAccess.AdministratedGuild::krile)
                        .toList());
    }

    @Test
    void readingNeedsTheGuildInTheLogin() {
        assertTrue(access.mayManage(session, 1, false));
        assertTrue(access.mayManage(session, 2, false));
        assertFalse(access.mayManage(session, 3, false));
        assertFalse(access.mayManage(session, 4, false));
        assertFalse(access.mayManage(session, 5, false));
    }

    @Test
    void writingChecksTheMemberThroughDiscord() {
        Member member = mock(Member.class);
        when(admin.retrieveMemberById(USER).complete()).thenReturn(member);
        when(member.hasPermission(Permission.ADMINISTRATOR)).thenReturn(true);

        assertTrue(access.mayManage(session, 1, true));

        when(member.hasPermission(Permission.ADMINISTRATOR)).thenReturn(false);
        assertFalse(access.mayManage(session, 1, true));
    }

    @Test
    void aLoginDiscordRefusesManagesNothing() {
        when(discord.guilds(session)).thenThrow(new RuntimeException("Discord /users/@me/guilds failed: 401"));

        assertTrue(access.managed(session).isEmpty());
        assertFalse(access.mayManage(session, 1, false));
    }

    @Test
    void aMemberWhoLeftMayNotWrite() {
        when(admin.retrieveMemberById(USER).complete()).thenThrow(mock(ErrorResponseException.class));

        assertFalse(access.mayManage(session, 1, true));
    }
}
