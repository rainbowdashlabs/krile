/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.demo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

/**
 * A SHA-256 over the paths and contents of every file in some folders, which changes whenever one of their files is
 * added, removed, renamed or edited. A folder that does not exist counts as empty.
 */
public final class SeedFingerprint {
    private SeedFingerprint() {}

    /**
     * The fingerprint of the folders.
     *
     * @param folders the folders, in a fixed order
     * @return the fingerprint as hex
     * @throws IOException if a file cannot be read
     */
    public static String of(Path... folders) throws IOException {
        MessageDigest digest = sha256();
        for (Path folder : folders) {
            digest.update(folder.toString().getBytes(StandardCharsets.UTF_8));
            for (Path file : files(folder)) {
                digest.update(folder.relativize(file).toString().getBytes(StandardCharsets.UTF_8));
                digest.update(Files.readAllBytes(file));
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static List<Path> files(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> paths = Files.walk(folder)) {
            return paths.filter(Files::isRegularFile).sorted().toList();
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("The JVM has no SHA-256", e);
        }
    }
}
