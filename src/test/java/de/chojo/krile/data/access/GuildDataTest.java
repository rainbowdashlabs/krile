/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.DatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GuildDataTest extends DatabaseTest {
    @BeforeEach
    void clearSettings() {
        query("TRUNCATE krile.guild_settings").single().delete();
    }

    @Test
    void storesTheReportChannel() {
        data().guilds().reportChannel(10L, 20L);

        assertEquals(Optional.of(20L), data().guilds().reportChannel(10L));
        assertEquals(Optional.empty(), data().guilds().reportChannel(11L));
    }

    @Test
    void replacesTheReportChannel() {
        data().guilds().reportChannel(10L, 20L);

        data().guilds().reportChannel(10L, 21L);

        assertEquals(Optional.of(21L), data().guilds().reportChannel(10L));
    }

    @Test
    void disablingRemovesTheReportChannel() {
        data().guilds().reportChannel(10L, 20L);

        data().guilds().disableReports(10L);

        assertEquals(Optional.empty(), data().guilds().reportChannel(10L));
    }
}
