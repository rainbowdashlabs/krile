/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.repo;

import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import de.chojo.krile.tagimport.tag.parsing.TagFile;
import de.chojo.krile.tagimport.tag.parsing.TagParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentCheckTest {
    private static RawTag tag(TagType type, String text) {
        return new RawTag(
                RawTagMeta.create(
                        "big", "big", null, null, null, type, true, null, null, null, null, null, null, null, null),
                new FileMeta("tags/big.json", List.of(), null, null),
                text);
    }

    @Test
    void anEmbedTagOverTheLimitsFailsTheImportWithItsFile() {
        String embeds = "{\"embeds\": [" + String.join(",", Collections.nCopies(11, "{\"title\": \"x\"}")) + "]}";

        ParsingException e = assertThrows(
                ParsingException.class, () -> RawRepository.checkContent(tag(TagType.EMBED, embeds), "tags/big.json"));
        assertTrue(e.getMessage().startsWith("tags/big.json: "));
    }

    @Test
    void anEmbedTagWithinTheLimitsPasses() {
        assertDoesNotThrow(
                () -> RawRepository.checkContent(tag(TagType.EMBED, "{\"title\": \"Fine\"}"), "tags/big.json"));
    }

    @Test
    void textTagsAreNotChecked() {
        assertDoesNotThrow(() -> RawRepository.checkContent(tag(TagType.TEXT, "{ not json"), "tags/big.md"));
    }

    @Test
    void cardPagesAreSplitToFitACard() throws ParsingException {
        RawTag card = new RawTag(
                RawTagMeta.create(
                        "big",
                        "big",
                        null,
                        null,
                        null,
                        TagType.TEXT,
                        false,
                        null,
                        "card",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null),
                new FileMeta("tags/big.md", List.of(), null, null),
                "line of text\n".repeat(400));

        List<String> pages = card.splitText();
        assertEquals(2, pages.size());
        assertTrue(pages.stream().allMatch(page -> page.length() <= RawTag.CARD_PAGE));
        assertTrue(pages.getFirst().length() > RawTag.PLAIN_PAGE);
        assertDoesNotThrow(() -> RawRepository.checkContent(card, "tags/big.md"));
    }

    @Test
    void plainPagesKeepTheirLength() {
        RawTag plain = new RawTag(
                RawTagMeta.create(
                        "big",
                        "big",
                        null,
                        null,
                        null,
                        TagType.TEXT,
                        false,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null),
                new FileMeta("tags/big.md", List.of(), null, null),
                "line of text\n".repeat(400));

        List<String> pages = plain.splitText();
        assertEquals(3, pages.size());
        assertTrue(pages.stream().allMatch(page -> page.length() <= RawTag.PLAIN_PAGE));
    }

    @Test
    void aCardPageThatDoesNotFitFailsTheImportWithItsFile() {
        RawTag card = new RawTag(
                RawTagMeta.create(
                        "big",
                        "big",
                        null,
                        null,
                        null,
                        TagType.TEXT,
                        false,
                        null,
                        "card",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null),
                new FileMeta("tags/big.md", List.of(), null, null),
                "x".repeat(RawTag.CARD_PAGE + 1));

        ParsingException e =
                assertThrows(ParsingException.class, () -> RawRepository.checkContent(card, "tags/big.md"));
        assertTrue(e.getMessage().startsWith("tags/big.md: "));
    }

    private static String refusal(RawTag tag) {
        return assertThrows(ParsingException.class, () -> RawRepository.checkContent(tag, "tags/steps.md"))
                .getMessage();
    }

    private static RawTag steps(String text) {
        return new RawTag(
                RawTagMeta.create(
                        "steps",
                        "steps",
                        null,
                        null,
                        null,
                        TagType.TEXT,
                        true,
                        null,
                        null,
                        null,
                        null,
                        null,
                        true,
                        null,
                        null),
                new FileMeta("tags/steps.md", List.of(), null, null),
                text);
    }

    @Test
    void stepsKeepOnePagePerStep() throws ParsingException {
        RawTag tag = steps("## Install Java\nGet it.\n<new_page>\n## Download the plugin\nGet that.");

        assertDoesNotThrow(() -> RawRepository.checkContent(tag, "tags/steps.md"));
        assertEquals(2, tag.splitText().size());
    }

    @Test
    void stepsNeedTwoPagesThatAreNotEmptyAndFitOnePage() {
        assertTrue(refusal(steps("Only one")).contains("at least two pages"));
        assertTrue(refusal(steps("One\n<new_page>\n  \n<new_page>\nThree")).contains("step 2 is empty"));
        assertTrue(refusal(steps("One\n<new_page>\nTwo\n<new_page>\n")).contains("step 3 is empty"));
        assertTrue(refusal(steps("One<new_page>Two<new_page>")).contains("step 3 is empty"));
        ParsingException tooLong = assertThrows(
                ParsingException.class,
                () -> RawRepository.checkContent(
                        steps("One\n<new_page>\n" + "line of text\n\n".repeat(400)), "tags/steps.md"));
        assertTrue(tooLong.getMessage().contains("step 2"));
    }

    private static RawTag variants(String text, String shownFirst) {
        return new RawTag(
                RawTagMeta.create(
                        "os",
                        "os",
                        null,
                        null,
                        null,
                        TagType.TEXT,
                        true,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        shownFirst,
                        true),
                new FileMeta("tags/os.md", List.of(), null, null),
                text);
    }

    private static final String VARIANTS =
            "Pick yours.\n<variant name=\"Windows\">\nRun the installer.\n</variant>\n<variant name=\"Linux\">\nRun the script.\n</variant>";

    @Test
    void aTagWithVariantsStoresItsIntroductionAsItsPage() throws ParsingException {
        RawTag tag = variants(VARIANTS, "linux");

        assertDoesNotThrow(() -> RawRepository.checkContent(tag, "tags/os.md"));
        assertEquals(List.of("Pick yours."), tag.splitText());
        assertEquals(
                List.of(new TagVariant("Windows", "Run the installer."), new TagVariant("Linux", "Run the script.")),
                tag.variants());
        assertEquals(1, RawTag.defaultVariant(tag.variants(), tag.meta().card()));
    }

    @Test
    void variantsThatBreakARuleFailTheImport() {
        assertTrue(refusal(variants(VARIANTS, "macOS")).contains("default is no variant"));
        assertTrue(refusal(variants(VARIANTS + "\n<new_page>\nMore", null)).contains("<new_page>"));
        assertTrue(refusal(variants("<variant name=\"A\">\nText", null)).contains("line 1"));
        String longIntro = "word ".repeat(700) + "\n" + "<variant name=\"A\">\n" + "word ".repeat(200) + "\n</variant>";
        assertTrue(refusal(variants(longIntro, null)).contains("A page of the card holds"));
    }

    @Test
    void everyExampleAndHelpTagPassesTheImportWhole() throws IOException {
        for (String directory : List.of("tags", "help-tags")) {
            try (Stream<Path> files = Files.list(Path.of(directory))) {
                for (Path file :
                        files.filter(path -> path.toString().endsWith(".md")).toList()) {
                    String name = file.getFileName().toString().replace(".md", "");
                    String written = Files.readString(file);
                    TagFile tagFile = TagParser.parseTagFile(written);
                    String last = written.strip()
                            .lines()
                            .reduce((first, second) -> second)
                            .orElse("");
                    assertTrue(tagFile.content().strip().endsWith(last), file + " loses the end of its content");
                    assertDoesNotThrow(
                            () -> RawRepository.checkContent(
                                    new RawTag(
                                            RawTagMeta.parse(tagFile, name, name),
                                            new FileMeta(file.toString(), List.of(), null, null),
                                            tagFile.content()),
                                    file.toString()),
                            file.toString());
                }
            }
        }
    }
}
