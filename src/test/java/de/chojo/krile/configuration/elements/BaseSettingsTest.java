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

import static org.junit.jupiter.api.Assertions.assertEquals;

class BaseSettingsTest {
    private static BaseSettings withToken(Path base, String token) throws IOException {
        Files.writeString(base.resolve("config.yml"), "baseSettings:\n  token: \"" + token + "\"\n");
        ConfigFile config = Configuration.create(base, Path.of("config.yml")).main();
        return config.baseSettings();
    }

    @Test
    void readsTheApplicationIdFromTheToken(@TempDir Path base) throws IOException {
        assertEquals(
                "1125400470587412510",
                withToken(base, "MTEyNTQwMDQ3MDU4NzQxMjUxMA.Gx1yZa.secret").applicationId());
    }

    @Test
    void readsATokenWithoutPadding(@TempDir Path base) throws IOException {
        assertEquals("123", withToken(base, "MTIz.a.b").applicationId());
    }

    @Test
    void hasNoApplicationIdWithoutAToken(@TempDir Path base) throws IOException {
        assertEquals("", withToken(base, "").applicationId());
    }

    @Test
    void hasNoApplicationIdForATokenOfAnotherShape(@TempDir Path base) throws IOException {
        assertEquals("", withToken(base, "not-base64!.x.y").applicationId());
        assertEquals("", withToken(base, "aGVsbG8.x.y").applicationId());
    }
}
