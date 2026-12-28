/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import de.chojo.krile.configuration.ConfigFile;
import de.chojo.krile.configuration.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemoTest {
    private static ConfigFile read(Path base, String yaml) throws IOException {
        Files.writeString(base.resolve("config.yml"), yaml);
        return Configuration.create(base, Path.of("config.yml")).main();
    }

    @Test
    void isOffByDefault(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, "baseSettings:\n  botGuild: 42\n");

        assertFalse(config.demo().enabled());
        assertDoesNotThrow(() -> config.demo().requireTestMode(config.baseSettings()));
    }

    @Test
    void refusesToRunWithoutTestMode(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, "demo:\n  enabled: true\n");

        assertThrows(IllegalStateException.class, () -> config.demo().requireTestMode(config.baseSettings()));
    }

    @Test
    void runsWithTestMode(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, "baseSettings:\n  testMode: true\ndemo:\n  enabled: true\n");

        assertDoesNotThrow(() -> config.demo().requireTestMode(config.baseSettings()));
    }

    @Test
    void fallsBackToTheTestServerAndTheBotOwners(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, "baseSettings:\n  botGuild: 42\n  botOwner: [7, 8]\n");

        assertEquals(List.of(42L), config.demo().guilds(config.baseSettings()));
        assertEquals(List.of(7L, 8L), config.demo().owners(config.baseSettings()));
    }

    @Test
    void prefersItsOwnServersAndOwners(@TempDir Path base) throws IOException {
        ConfigFile config = read(
                base,
                "baseSettings:\n  botGuild: 42\n  botOwner: [7]\n"
                        + "demo:\n  guilds: [1, 2]\n  owners: [3]\n  members: [4, 5]\n");

        assertEquals(List.of(1L, 2L), config.demo().guilds(config.baseSettings()));
        assertEquals(List.of(3L), config.demo().owners(config.baseSettings()));
        assertEquals(List.of(4L, 5L), config.demo().members());
    }

    @Test
    void hasNoServerWithoutATestServer(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, "demo:\n  enabled: true\n");

        assertEquals(List.of(), config.demo().guilds(config.baseSettings()));
    }

    @Test
    void theDevStackConfigRunsDemoModeInTestMode(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, Files.readString(Path.of("docker/config/config.example.yml")));

        assertTrue(config.demo().enabled());
        assertTrue(config.baseSettings().testMode());
        assertTrue(config.api().enabled());
        assertEquals("postgres", config.database().host());
    }
}
