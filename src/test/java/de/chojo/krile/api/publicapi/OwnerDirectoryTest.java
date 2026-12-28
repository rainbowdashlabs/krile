/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.publicapi;

import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OwnerDirectoryTest {
    private final ShardManager shards = mock(ShardManager.class);

    private User user(long id) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(String.valueOf(id));
        when(user.getEffectiveName()).thenReturn("User " + id);
        when(user.getEffectiveAvatarUrl()).thenReturn("https://cdn.example/" + id + ".png");
        when(shards.getUserById(id)).thenReturn(user);
        return user;
    }

    @Test
    void holdsNoMoreLookupsThanItsLimit() {
        for (long id = 1; id <= 5; id++) user(id);
        OwnerDirectory directory =
                new OwnerDirectory(() -> shards, Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC), 3);

        List<BrowseRoutes.Owner> owners = directory.owners(List.of(1L, 2L, 3L, 4L, 5L));

        assertEquals(5, owners.size());
        assertEquals(2, directory.size());
    }
}
