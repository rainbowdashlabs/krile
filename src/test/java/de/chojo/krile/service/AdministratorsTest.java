/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.restaction.CacheRestAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdministratorsTest {
    private final Guild guild = mock(Guild.class);

    private static Member member(boolean administrator) {
        Member member = mock(Member.class);
        when(member.hasPermission(Permission.ADMINISTRATOR)).thenReturn(administrator);
        return member;
    }

    @Test
    @SuppressWarnings("unchecked")
    void aMemberWithThePermissionAdministratesAndNoMemberDoesNot() {
        CacheRestAction<Member> found = mock(CacheRestAction.class);
        Member administrator = member(true);
        when(found.complete()).thenReturn(administrator);
        when(guild.retrieveMemberById(1L)).thenReturn(found);
        CacheRestAction<Member> missing = mock(CacheRestAction.class);
        ErrorResponseException unknown = mock(ErrorResponseException.class);
        when(missing.complete()).thenThrow(unknown);
        when(guild.retrieveMemberById(2L)).thenReturn(missing);

        assertTrue(Administrators.isAdministrator(guild, 1L));
        assertFalse(Administrators.isAdministrator(guild, 2L));
    }
}
