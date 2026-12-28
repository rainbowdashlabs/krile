/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.repo;

import de.chojo.krile.configuration.elements.Repositories;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.PersonIdent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocTagsTest {
    private static final PersonIdent ALICE = new PersonIdent("Alice", "alice@example.com");
    private static final PersonIdent BOB = new PersonIdent("Bob", "bob@example.com");

    @TempDir
    Path repository;

    private Git git;

    @BeforeEach
    void setUp() throws Exception {
        git = Git.init().setDirectory(repository.toFile()).call();
        Files.createDirectories(repository.resolve("tags"));
        Files.createDirectories(repository.resolve("docs/setup"));
        Files.writeString(repository.resolve("tags/hello.md"), "Hello");
    }

    private void commit(PersonIdent author) throws Exception {
        git.add().addFilepattern(".").call();
        git.commit()
                .setMessage("docs")
                .setAuthor(author)
                .setCommitter(author)
                .setSign(false)
                .call();
    }

    private RawRepository open() throws Exception {
        return RawRepository.local(repository, Repositories.GITHUB, Identifier.of("GitHub", "krile", "tags"));
    }

    private static Map<String, RawTag> byId(List<RawTag> tags) {
        return tags.stream().collect(Collectors.toMap(tag -> tag.meta().id(), Function.identity()));
    }

    @Test
    void importsFileTagsAndDocBlocks() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: tags\ndocs: [docs]\n");
        Files.writeString(repository.resolve("docs/setup/guide.md"), """
                # Guide
                <!-- tag-start
                tag: install
                id: setup/install
                alias: [i]
                -->
                Install it.
                <!-- tag-end -->
                """);
        commit(ALICE);
        Files.writeString(
                repository.resolve("docs/setup/guide.md"),
                Files.readString(repository.resolve("docs/setup/guide.md"))
                        + "<!-- tag-start tag: faq -->\nAsk away.\n<!-- tag-end -->\n");
        commit(BOB);

        Map<String, RawTag> tags = byId(open().tags());

        assertEquals(
                List.of("faq", "hello", "setup/install"),
                tags.keySet().stream().sorted().toList());
        RawTag install = tags.get("setup/install");
        assertEquals("install", install.meta().tag());
        assertEquals(List.of("i"), install.meta().alias());
        assertEquals("Install it.", install.text());
        assertEquals("docs/setup/guide.md", install.fileMeta().fileName());
        assertEquals(
                List.of(RawAuthor.of(ALICE)), List.copyOf(install.fileMeta().authors()));
        assertEquals(
                List.of(RawAuthor.of(BOB)),
                List.copyOf(tags.get("faq").fileMeta().authors()));
        assertEquals("faq", tags.get("faq").meta().tag());
        assertEquals("tags/hello.md", tags.get("hello").fileMeta().fileName());
    }

    private void assertImportError(String message) {
        ParsingException error = assertThrows(ParsingException.class, () -> open().tags());
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @Test
    void blocksNeedATag() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "docs: [docs]\n");
        Files.writeString(
                repository.resolve("docs/guide.md"), "text\n<!-- tag-start\nalias: [a]\n-->\nx\n<!-- tag-end -->\n");
        commit(ALICE);

        assertImportError("docs/guide.md:2: the tag-start needs a tag");
    }

    @Test
    void blockErrorsNameTheFile() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "docs: [docs]\n");
        Files.writeString(repository.resolve("docs/guide.md"), "<!-- tag-start tag: a -->\ntext\n");
        commit(ALICE);

        assertImportError("docs/guide.md: Line 1: tag-start without tag-end");
    }

    @Test
    void idsMustBeUniqueAcrossFilesAndDocs() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: tags\ndocs: [docs]\n");
        Files.writeString(repository.resolve("docs/guide.md"), "<!-- tag-start tag: hello -->\nHi\n<!-- tag-end -->\n");
        commit(ALICE);

        assertImportError("docs/guide.md:1: the tag id hello is already used by tags/hello.md");
    }

    @Test
    void namesMustBeUniqueAcrossBlocks() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "docs: [docs]\n");
        Files.writeString(repository.resolve("docs/guide.md"), """
                <!-- tag-start tag: faq -->
                One
                <!-- tag-end -->
                <!-- tag-start
                tag: faq
                id: other
                -->
                Two
                <!-- tag-end -->
                """);
        commit(ALICE);

        assertImportError("docs/guide.md:4: the tag name faq is already used by docs/guide.md:1");
    }

    @Test
    void overlappingDocsDirectoriesReadEachFileOnce() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "docs: [docs, docs/setup]\n");
        Files.writeString(
                repository.resolve("docs/setup/guide.md"), "<!-- tag-start tag: faq -->\nAsk\n<!-- tag-end -->\n");
        commit(ALICE);

        assertEquals(List.of("faq"), List.copyOf(byId(open().tags()).keySet()));
    }

    @Test
    void missingDocsDirectoryIsReported() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "docs: [missing]\n");
        commit(ALICE);

        assertImportError("The docs directory missing does not exist.");
    }

    @Test
    void docsOutsideTheRepositoryAreRefused() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "docs: [\"../\"]\n");
        commit(ALICE);

        assertImportError("leaves the repository");
    }

    @Test
    void symlinkedDocFilesAreNotRead(@TempDir Path host) throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "docs: [docs]\n");
        Files.writeString(host.resolve("secret.md"), "<!-- tag-start tag: leak -->\nsecret\n<!-- tag-end -->\n");
        Files.createSymbolicLink(repository.resolve("docs/leak.md"), host.resolve("secret.md"));
        commit(ALICE);

        assertTrue(byId(open().tags()).keySet().stream().noneMatch("leak"::equals));
    }

    @Test
    void componentsKrileCanNotShowFailTheImportOfADocBlock() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: tags\ndocs: [docs]\n");
        Files.writeString(repository.resolve("docs/setup/guide.md"), """
                # Guide
                <!-- tag-start
                tag: menu
                type: COMPONENTS
                -->
                [{"type": 1, "components": [{"type": 3, "custom_id": "pick", "options": []}]}]
                <!-- tag-end -->
                """);
        commit(ALICE);

        assertImportError("docs/setup/guide.md:2: ");
    }

    @Test
    void componentsKrileCanShowAreImportedFromATagFile() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: tags\n");
        Files.writeString(repository.resolve("tags/card.md"), """
                ---
                type: COMPONENTS
                ---
                [{"type": 17, "components": [{"type": 10, "content": "# Card"}]}]
                """);
        commit(ALICE);

        assertEquals(TagType.COMPONENTS, byId(open().tags()).get("card").meta().type());
    }

    @Test
    void componentsKrileCanNotShowFailTheImportOfATagFile() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: tags\n");
        Files.writeString(repository.resolve("tags/card.md"), """
                ---
                type: COMPONENTS
                ---
                not json
                """);
        commit(ALICE);

        assertImportError("tags/card.md: ");
    }

    @Test
    void theRepositoryAccentReachesCardsInFilesAndDocsButNoPlainTags() throws Exception {
        Files.writeString(repository.resolve("krile.yml"), "directory: tags\ndocs: [docs]\naccent: \"#123456\"\n");
        Files.writeString(repository.resolve("tags/card.md"), "---\nlayout: card\n---\nA card");
        Files.writeString(repository.resolve("tags/own.md"), "---\naccent: \"#7f5af0\"\n---\nIts own colour");
        Files.writeString(repository.resolve("docs/setup/guide.md"), """
                <!-- tag-start
                tag: block
                layout: card
                -->
                A card in the docs.
                <!-- tag-end -->
                """);
        commit(ALICE);

        Map<String, RawTag> tags = byId(open().tags());

        assertEquals(
                new CardMeta(TagLayout.CARD, 0x123456), tags.get("card").meta().card());
        assertEquals(
                new CardMeta(TagLayout.CARD, 0x7f5af0), tags.get("own").meta().card());
        assertEquals(
                new CardMeta(TagLayout.CARD, 0x123456), tags.get("block").meta().card());
        assertEquals(CardMeta.PLAIN, tags.get("hello").meta().card());
    }
}
