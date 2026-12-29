/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import de.chojo.krile.configuration.ConfigFile;
import de.chojo.krile.configuration.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnvironmentSecretsTest {
    private static final String CONFIG = """
            baseSettings:
              token: file-token
            api:
              discord:
                clientId: ""
                clientSecret: file-secret
                redirectUri: http://localhost:3000/api/v1/auth/discord/callback
            """;

    private static ConfigFile read(Path base, String yaml) throws IOException {
        Files.writeString(base.resolve("config.yml"), yaml);
        return Configuration.create(base, Path.of("config.yml")).main();
    }

    @AfterEach
    void clear() {
        System.clearProperty("krile.token");
        System.clearProperty("krile.oauth.secret");
        System.clearProperty("krile.url");
        System.clearProperty("krile.oauth.redirect");
    }

    @Test
    void anOverrideReplacesTheFile(@TempDir Path base) throws IOException {
        System.setProperty("krile.token", "override-token");
        System.setProperty("krile.oauth.secret", "override-secret");

        ConfigFile config = read(base, CONFIG);

        assertEquals("override-token", config.baseSettings().token());
        assertEquals("override-secret", config.api().discord().clientSecret());
    }

    @Test
    void anOverrideIsNotWrittenToTheFile(@TempDir Path base) throws IOException {
        System.setProperty("krile.token", "override-token");

        read(base, CONFIG);

        assertFalse(Files.readString(base.resolve("config.yml")).contains("override-token"));
    }

    @Test
    void withoutAnOverrideTheFileCounts(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, CONFIG);

        assertEquals("file-token", config.baseSettings().token());
        assertEquals("file-secret", config.api().discord().clientSecret());
    }

    @Test
    void theClientIdFallsBackToTheBotsApplication(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, CONFIG);

        assertEquals("123", config.api().discord().clientId("123"));
        assertTrue(config.api().discord().enabled("123"));
        assertFalse(config.api().discord().enabled(""));
    }

    @Test
    void aConfiguredClientIdWins(@TempDir Path base) throws IOException {
        ConfigFile config = read(base, CONFIG.replace("clientId: \"\"", "clientId: \"456\""));

        assertEquals("456", config.api().discord().clientId("123"));
        assertTrue(config.api().discord().enabled(""));
    }

    @Test
    void aSecretOnlyAsAnOverrideEnablesLogin(@TempDir Path base) throws IOException {
        System.setProperty("krile.oauth.secret", "override-secret");

        ConfigFile config = read(base, CONFIG.replace("clientSecret: file-secret", "clientSecret: \"\""));

        assertTrue(config.api().discord().enabled("123"));
    }

    @Test
    void theAddressAndRedirectCanBeReplaced(@TempDir Path base) throws IOException {
        System.setProperty("krile.url", "https://demo.trycloudflare.com/");
        System.setProperty("krile.oauth.redirect", "https://demo.trycloudflare.com/api/v1/auth/discord/callback");

        ConfigFile config = read(base, CONFIG);

        assertEquals("https://demo.trycloudflare.com", config.api().url());
        assertEquals(
                "https://demo.trycloudflare.com/api/v1/auth/discord/callback",
                config.api().discord().redirectUri());
        assertFalse(Files.readString(base.resolve("config.yml")).contains("trycloudflare"));
    }
}
