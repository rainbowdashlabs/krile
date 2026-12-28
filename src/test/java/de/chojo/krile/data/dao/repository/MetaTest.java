/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.repo.RepoConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MetaTest extends DatabaseTest {
    private RepositoryMeta meta(Long guild, String invite) {
        int id = insertRepository("tags");
        query("INSERT INTO repository_meta(repository_id, name, guild_id, invite) VALUES (?, 'Tags', ?, ?)")
                .single(call().bind(id).bind(guild).bind(invite))
                .insert();
        return data().repositories().byId(id).orElseThrow().meta().get();
    }

    @Test
    void updateWritesGuildInviteAndOwners() throws ParsingException {
        int id = insertRepository("tags");
        Meta meta = data().repositories().byId(id).orElseThrow().meta();

        meta.update(imported(List.of(2L, 1L), 987654321098765432L, "https://discord.gg/abc"));

        assertEquals(987654321098765432L, meta.get().guild());
        assertEquals("https://discord.gg/abc", meta.get().invite());
        assertEquals(List.of(1L, 2L), meta.owners().all());
    }

    @Test
    void updateReplacesEarlierValues() throws ParsingException {
        int id = insertRepository("tags");
        Meta meta = data().repositories().byId(id).orElseThrow().meta();
        meta.update(imported(List.of(1L), 987654321098765432L, "https://discord.gg/abc"));

        meta.update(imported(List.of(3L), null, null));

        assertNull(meta.get().guild());
        assertNull(meta.get().invite());
        assertEquals(List.of(3L), meta.owners().all());
    }

    private static RawRepository imported(List<Long> owners, Long guild, String invite) throws ParsingException {
        RawRepository repository = mock(RawRepository.class);
        when(repository.configuration())
                .thenReturn(RepoConfig.create(
                        "Tags", null, null, null, null, null, null, null, null, null, owners, guild, invite, null,
                        null));
        return repository;
    }

    @Test
    void readsGuildAndInvite() {
        RepositoryMeta meta = meta(987654321098765432L, "https://discord.gg/abc");

        assertEquals(987654321098765432L, meta.guild());
        assertEquals("https://discord.gg/abc", meta.invite());
    }

    @Test
    void guildAndInviteAreOptional() {
        RepositoryMeta meta = meta(null, null);

        assertNull(meta.guild());
        assertNull(meta.invite());
    }
}
