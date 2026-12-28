/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.TagRevisionData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.krile.KrileTagService.Editor;
import de.chojo.krile.tagimport.repo.RepoConfig;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import de.chojo.krile.tagimport.tag.parsing.TagFile;
import de.chojo.krile.tagimport.tag.parsing.TagParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class KrileExportServiceTest extends DatabaseTest {
    private static final Editor OWNER = new Editor(111111111111111111L, "Owner");
    private static final YAMLMapper IMPORT = YAMLMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private KrileTagService tags;
    private KrileExportService exports;
    private Repository repository;

    @BeforeEach
    void setUp() {
        tags = new KrileTagService(new TagRevisionData(), data().authors(), mock(TagCommandService.class));
        exports = new KrileExportService(tags);
        int id = insertKrileRepository("krile", "docs");
        query("INSERT INTO repository_meta(repository_id, name, visibility) VALUES (?, 'Docs', 'PUBLIC')")
                .single(call().bind(id))
                .insert();
        repository = data().repositories().byId(id).orElseThrow();
    }

    private static Map<String, String> unzip(byte[] archive) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    @Test
    void theImportReadsTheSettingsBack() {
        KrileRepositorySettings settings = new KrileRepositorySettings(
                "Docs",
                "Help: for everyone",
                Visibility.UNLISTED,
                "English",
                "987654321098765432",
                "https://discord.gg/abc",
                List.of("help", "java"),
                List.of("111111111111111111", "222222222222222222"));

        RepoConfig config = IMPORT.readValue(KrileExportService.configuration(settings), RepoConfig.class);

        assertEquals("Docs", config.name());
        assertEquals("Help: for everyone", config.description());
        assertEquals(Visibility.UNLISTED, config.visibility());
        assertEquals("English", config.language());
        assertEquals(KrileExportService.DIRECTORY, config.directory());
        assertEquals(List.of("help", "java"), config.category());
        assertEquals(List.of(111111111111111111L, 222222222222222222L), config.owners());
        assertEquals(987654321098765432L, config.guild());
        assertEquals("https://discord.gg/abc", config.invite());
    }

    @Test
    void anEmptySettingLeavesItsKeyOut() {
        KrileRepositorySettings settings =
                new KrileRepositorySettings(null, null, Visibility.PRIVATE, null, null, null, List.of(), List.of());

        String yaml = KrileExportService.configuration(settings);
        RepoConfig config = IMPORT.readValue(yaml, RepoConfig.class);

        assertFalse(yaml.contains("name"));
        assertFalse(yaml.contains("guild"));
        assertEquals(Visibility.PRIVATE, config.visibility());
        assertNull(config.guild());
    }

    private static final String OS_CONTENT = """
            Pick yours.
            <variant name="Windows">
            Run the installer.
            </variant>
            <variant name="Linux">
            Run the script.
            </variant>""";

    @Test
    void theImportReadsEveryTagBackAndSkipsDeletedOnes() throws Exception {
        tags.create(
                repository,
                OWNER,
                new KrileTagInput(
                        "setup", "Setup", List.of(), List.of(), TagType.TEXT, null, true, List.of(), "Set it up"));
        tags.create(
                repository,
                OWNER,
                new KrileTagInput(
                        "install",
                        "Install: step one",
                        List.of("installing"),
                        List.of("guide"),
                        TagType.TEXT,
                        "https://cdn.example/i.png",
                        false,
                        List.of("setup"),
                        "# Install\n\nRun it.\n<new_page>\nThen more."));
        tags.create(
                repository,
                OWNER,
                new KrileTagInput(
                        "card",
                        "Card",
                        List.of(),
                        List.of(),
                        TagType.TEXT,
                        null,
                        true,
                        List.of(),
                        "A card\n<new_page>\nIts second step",
                        TagLayout.CARD,
                        "#7f5af0",
                        List.of(
                                new GalleryImage("https://example.com/one.png", null),
                                new GalleryImage("https://example.com/two.png", "Two")),
                        "https://example.com/logo.png",
                        true,
                        null));
        tags.create(
                repository,
                OWNER,
                new KrileTagInput(
                        "os",
                        "OS",
                        List.of(),
                        List.of(),
                        TagType.TEXT,
                        null,
                        true,
                        List.of(),
                        OS_CONTENT,
                        null,
                        null,
                        List.of(),
                        null,
                        false,
                        "Linux"));
        tags.create(
                repository,
                OWNER,
                new KrileTagInput("old", "Old", List.of(), List.of(), TagType.TEXT, null, true, List.of(), "Gone"));
        tags.delete(repository, OWNER, "old");

        Map<String, String> files = unzip(exports.export(repository));

        assertEquals(
                List.of("krile.yml", "tags/card.md", "tags/install.md", "tags/os.md", "tags/setup.md"),
                files.keySet().stream().sorted().toList());
        RepoConfig config = IMPORT.readValue(files.get("krile.yml"), RepoConfig.class);
        assertEquals("Docs", config.name());
        assertEquals(Visibility.PUBLIC, config.visibility());
        TagFile file = TagParser.parseTagFile(files.get("tags/install.md"));
        RawTagMeta meta = RawTagMeta.parse(file, "install", "install");
        assertEquals("install", meta.id());
        assertEquals("Install: step one", meta.tag());
        assertEquals(List.of("installing"), meta.alias());
        assertEquals(List.of("guide"), meta.category());
        assertEquals("https://cdn.example/i.png", meta.image());
        assertEquals(TagType.TEXT, meta.type());
        assertFalse(meta.enhanceMarkdown());
        assertEquals(List.of("setup"), meta.related());
        assertEquals("# Install\n\nRun it.\n<new_page>\nThen more.", file.content());
        assertTrue(RawTagMeta.parse(TagParser.parseTagFile(files.get("tags/setup.md")), "setup", "setup")
                .enhanceMarkdown());
        assertEquals(
                new CardMeta(
                        TagLayout.CARD,
                        0x7f5af0,
                        List.of(
                                new GalleryImage("https://example.com/one.png", null),
                                new GalleryImage("https://example.com/two.png", "Two")),
                        "https://example.com/logo.png",
                        true),
                RawTagMeta.parse(TagParser.parseTagFile(files.get("tags/card.md")), "card", "card")
                        .card());
        assertEquals(CardMeta.PLAIN, meta.card());
        TagFile os = TagParser.parseTagFile(files.get("tags/os.md"));
        assertEquals(OS_CONTENT, os.content());
        assertEquals("Linux", RawTagMeta.parse(os, "os", "os").card().defaultVariant());
    }

    @Test
    void aGitRepositoryHasNoExport() {
        Repository git = data().repositories().byId(insertRepository("tags")).orElseThrow();

        assertEquals(
                RefusalCode.NOT_FOUND,
                assertThrows(Refusal.class, () -> exports.export(git)).code());
    }

    @Test
    void theArchiveIsNamedAfterTheRepository() {
        assertEquals("krile-docs.zip", KrileExportService.fileName(repository));
    }
}
