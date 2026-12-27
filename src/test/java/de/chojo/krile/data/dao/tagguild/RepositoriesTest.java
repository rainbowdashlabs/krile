/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.tagguild;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.TagGuild;
import net.dv8tion.jda.api.entities.Guild;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RepositoriesTest extends DatabaseTest {
    private static TagGuild guild(long id) {
        Guild guild = mock(Guild.class);
        when(guild.getIdLong()).thenReturn(id);
        return data().guilds().guild(guild);
    }

    @Test
    void findsOnlyRepositoriesTheGuildUses() {
        int id = insertRepository("tags");
        TagGuild user = guild(10L);
        TagGuild other = guild(11L);
        user.repositories().add(data().repositories().byId(id).orElseThrow());

        assertEquals(id, user.repositories().byId(id).orElseThrow().id());
        assertTrue(other.repositories().byId(id).isEmpty());
    }
}
