/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.repo;

import de.chojo.krile.configuration.elements.Repositories;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryContainmentTest {
    @TempDir
    Path repository;

    @TempDir
    Path host;

    private Path secret;

    @BeforeEach
    void setUp() throws IOException {
        secret = host.resolve("config.yml");
        Files.writeString(secret, "token: secret-token\n");
        Files.writeString(repository.resolve("tag.md"), "An honest tag");
    }

    private RawRepository open(String path) throws IOException, GitAPIException {
        try (Git git = Git.init().setDirectory(repository.toFile()).call()) {
            git.add().addFilepattern(".").call();
            git.commit().setMessage("tags").setSign(false).call();
        }
        Identifier identifier = path == null
                ? Identifier.of("GitHub", "krile", "tags")
                : Identifier.of("GitHub", "krile", "tags", path);
        return RawRepository.local(repository, Repositories.GITHUB, identifier);
    }

    private static List<String> ids(RawRepository repository) throws ImportException, ParsingException {
        return repository.tags().stream().map(RawTag::meta).map(RawTagMeta::id).toList();
    }

    private static void assertLeaves(Executable executable) {
        ParsingException error = assertThrows(ParsingException.class, executable);
        assertTrue(error.getMessage().contains("leaves the repository"), error.getMessage());
    }

    @Test
    void symlinkedTagFilesAreNotRead() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "name: tags\n");
        Files.createSymbolicLink(repository.resolve("leak.md"), secret);

        assertEquals(List.of("tag"), ids(open(null)));
    }

    @Test
    void symlinkedSubdirectoriesAreNotWalked() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "deep: true\n");
        Files.writeString(host.resolve("leak.md"), "secret-token");
        Files.createSymbolicLink(repository.resolve("outside"), host);

        assertEquals(List.of("tag"), ids(open(null)));
    }

    @Test
    void symlinksInsideTheRepositoryKeepWorking() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: docs-link\n");
        Files.createDirectory(repository.resolve("docs"));
        Files.writeString(repository.resolve("docs").resolve("install.md"), "Install it");
        Files.createSymbolicLink(repository.resolve("docs-link"), repository.resolve("docs"));

        assertEquals(List.of("install"), ids(open(null)));
    }

    @Test
    void directoryOutsideTheRepositoryIsRefused() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: \"../\"\n");

        assertLeaves(() -> open(null).tags());
    }

    @Test
    void absoluteDirectoryIsRefused() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: \"" + host + "\"\n");

        assertLeaves(() -> open(null).tags());
    }

    @Test
    void symlinkedDirectoryOutsideTheRepositoryIsRefused() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: outside\n");
        Files.createSymbolicLink(repository.resolve("outside"), host);

        assertLeaves(() -> open(null).tags());
    }

    @Test
    void symlinkedConfigurationIsNotRead() throws Exception {
        Files.createSymbolicLink(repository.resolve("krile.yml"), secret);

        ParsingException error =
                assertThrows(ParsingException.class, () -> open(null).configuration());
        assertFalse(error.getMessage().contains("secret-token"));
    }

    @Test
    void symlinkedConfigurationDirectoryIsRefused() throws Exception {
        Files.writeString(host.resolve("krile.yml"), "name: host\n");
        Files.createSymbolicLink(repository.resolve(".github"), host);

        assertLeaves(() -> open(null).configuration());
    }

    @Test
    void subPathOutsideTheRepositoryIsRefused() throws Exception {
        Files.writeString(host.resolve("krile.yml"), "name: host\n");

        assertLeaves(() -> open(repository.relativize(host).toString()).configuration());
    }

    @Test
    void symlinkedSubPathIsRefused() throws Exception {
        Files.writeString(host.resolve("krile.yml"), "name: host\n");
        Files.createSymbolicLink(repository.resolve("sub"), host);

        assertLeaves(() -> open("sub").configuration());
    }
}
