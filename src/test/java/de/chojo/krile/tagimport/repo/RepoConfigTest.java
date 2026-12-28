/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.repo;

import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.tagimport.tag.parsing.TagParser;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepoConfigTest {
    private static RepoConfig parse(String yaml) {
        return TagParser.MAPPER.readValue(yaml, RepoConfig.class);
    }

    @Test
    void readsOwnersGuildAndInvite() {
        RepoConfig config = parse("""
                owners:
                  - 123456789012345678
                  - 223456789012345678
                guild: 987654321098765432
                invite: https://discord.gg/abc-DEF1
                """);

        assertEquals(List.of(123456789012345678L, 223456789012345678L), config.owners());
        assertEquals(987654321098765432L, config.guild());
        assertEquals("https://discord.gg/abc-DEF1", config.invite());
    }

    @Test
    void readsTheVisibility() {
        assertEquals(Visibility.PRIVATE, parse("visibility: private\n").visibility());
        assertEquals(Visibility.UNLISTED, parse("visibility: Unlisted\n").visibility());
        assertEquals(
                Visibility.PUBLIC, parse("visibility: public\npublic: false\n").visibility());
    }

    @Test
    void theOldPublicFlagStillWorks() {
        assertEquals(Visibility.PUBLIC, parse("public: true\n").visibility());
        assertEquals(Visibility.UNLISTED, parse("public: false\n").visibility());
        assertEquals(Visibility.UNLISTED, parse("name: tags\n").visibility());
    }

    @Test
    void refusesAnUnknownVisibility() {
        assertThrows(JacksonException.class, () -> parse("visibility: secret\n"));
    }

    @Test
    void keysAreOptional() {
        RepoConfig config = parse("name: tags\n");

        assertTrue(config.owners().isEmpty());
        assertNull(config.guild());
        assertNull(config.invite());
    }

    @Test
    void acceptsDiscordInviteForms() {
        for (String invite : List.of(
                "https://discord.gg/abc",
                "https://discord.com/invite/abc",
                "https://www.discord.com/invite/abc/",
                "https://discordapp.com/invite/abc")) {
            assertEquals(invite, parse("invite: " + invite).invite());
        }
    }

    @Test
    void rejectsOtherLinks() {
        for (String invite : List.of(
                "https://example.com/abc",
                "http://discord.gg/abc",
                "https://discord.gg/abc?evil=1",
                "https://discord.gg.example.com/abc",
                "discord.gg/abc")) {
            assertThrows(JacksonException.class, () -> parse("invite: " + invite), invite);
        }
    }

    @Test
    void rejectsOwnersThatAreNoIds() {
        assertThrows(JacksonException.class, () -> parse("owners:\n  - someone\n"));
        assertThrows(JacksonException.class, () -> parse("owners:\n  -\n  - 123456789012345678\n"));
        assertThrows(JacksonException.class, () -> parse("owners:\n  - 0\n"));
        assertThrows(JacksonException.class, () -> parse("owners:\n  - -5\n"));
    }

    @Test
    void rejectsTooManyOwners() {
        StringBuilder yaml = new StringBuilder("owners:\n");
        for (int i = 1; i <= RepoConfig.MAX_OWNERS + 1; i++)
            yaml.append("  - ").append(i).append("\n");

        assertThrows(JacksonException.class, () -> parse(yaml.toString()));
    }

    @Test
    void rejectsGuildThatIsNoId() {
        assertThrows(JacksonException.class, () -> parse("guild: 0\n"));
    }

    @Test
    void rejectsOverlongInvite() {
        assertThrows(JacksonException.class, () -> parse("invite: https://discord.gg/" + "a".repeat(65) + "\n"));
    }

    @Test
    void docsAreOptional() {
        assertTrue(parse("name: tags\n").docs().isEmpty());
        assertEquals(
                List.of("docs", "wiki/pages"),
                parse("docs: [docs, wiki/pages]\n").docs());
    }

    @Test
    void rejectsBlankDocsEntries() {
        assertThrows(JacksonException.class, () -> parse("docs: [\"\"]\n"));
        assertThrows(JacksonException.class, () -> parse("docs: [\" \"]\n"));
        assertThrows(JacksonException.class, () -> parse("docs:\n  -\n  - docs\n"));
    }

    @Test
    void readsTheDefaultAccentOfCards() {
        assertEquals(0x7f5af0, parse("accent: \"#7f5af0\"\n").accent());
        assertNull(parse("name: Tags\n").accent());
    }

    @Test
    void refusesAnInvalidDefaultAccent() {
        assertThrows(RuntimeException.class, () -> parse("accent: purple\n"));
    }
}
