/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.demo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class SeedFingerprintTest {
    @Test
    void staysTheSameForTheSameFiles(@TempDir Path folder) throws Exception {
        Files.writeString(folder.resolve("a.sql"), "one");

        assertEquals(SeedFingerprint.of(folder), SeedFingerprint.of(folder));
    }

    @Test
    void changesWithAnEditedAddedOrRenamedFile(@TempDir Path folder) throws Exception {
        Files.writeString(folder.resolve("a.sql"), "one");
        String before = SeedFingerprint.of(folder);

        Files.writeString(folder.resolve("a.sql"), "two");
        String edited = SeedFingerprint.of(folder);
        Files.writeString(folder.resolve("b.sql"), "three");
        String added = SeedFingerprint.of(folder);
        Files.move(folder.resolve("b.sql"), folder.resolve("c.sql"));
        String renamed = SeedFingerprint.of(folder);

        assertNotEquals(before, edited);
        assertNotEquals(edited, added);
        assertNotEquals(added, renamed);
    }

    @Test
    void aMissingFolderCountsAsEmpty(@TempDir Path folder) throws Exception {
        String missing = SeedFingerprint.of(folder.resolve("x"));
        Files.createDirectories(folder.resolve("x"));

        assertEquals(missing, SeedFingerprint.of(folder.resolve("x")));
    }
}
