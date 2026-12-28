/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OwnerServiceTest extends DatabaseTest {
    private static final long OWNER = 1;
    private static final long STRANGER = 2;
    private Configuration configuration;
    private OwnerService owners;
    private TagCommandService tagCommands;

    @BeforeEach
    void setUp() {
        configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().api().enabled()).thenReturn(true);
        when(configuration.main().api().url()).thenReturn("https://krile.example.com");
        tagCommands = mock(TagCommandService.class);
        owners = new OwnerService(
                data().repositories(), new Ownership(configuration), configuration, data().guilds(), tagCommands);
    }

    private Repository owned() {
        Repository repository =
                data().repositories().byId(insertRepository("a")).orElseThrow();
        repository.meta().owners().replace(List.of(OWNER));
        return repository;
    }

    @Test
    void onlyOwnersManageARepository() {
        Repository repository = owned();

        assertTrue(owners.managed(OWNER, repository.id()).isPresent());
        assertTrue(owners.managed(STRANGER, repository.id()).isEmpty());
        assertTrue(owners.managed(OWNER, repository.id() + 1).isEmpty());
    }

    @Test
    void aRepositoryOnKrileGetsNoToken() {
        Repository repository = data().repositories()
                .byId(insertKrileRepository("krile", "docs"))
                .orElseThrow();

        Refusal refusal = assertThrows(Refusal.class, () -> owners.createToken(repository));

        assertEquals(RefusalCode.REPOSITORY_CURRENT, refusal.code());
        assertFalse(data().repositories().tokenMatches(repository.id(), ""));
    }

    @Test
    void createdTokenWorksAtTheRefreshUrlOfTheRepository() {
        Repository repository = owned();

        OwnerService.CreatedToken token = owners.createToken(repository);

        assertEquals("https://krile.example.com/api/v1/repositories/" + repository.id() + "/refresh", token.url());
        assertTrue(data().repositories().tokenMatches(repository.id(), token.token()));
    }

    @Test
    void noTokenWhileTheApiIsOff() {
        when(configuration.main().api().enabled()).thenReturn(false);

        Refusal refusal = assertThrows(Refusal.class, () -> owners.createToken(owned()));

        assertEquals(RefusalCode.API_DISABLED, refusal.code());
    }

    @Test
    void revokingTwiceRefusesTheSecondTime() {
        Repository repository = owned();
        owners.createToken(repository);
        owners.revokeToken(repository);

        Refusal refusal = assertThrows(Refusal.class, () -> owners.revokeToken(repository));

        assertEquals(RefusalCode.TOKEN_NONE, refusal.code());
        assertEquals(repository.identifier().toString(), refusal.detail().orElseThrow());
    }

    @Test
    void deleteRemovesTheRepositoryAndUpdatesTheCommandsOfItsGuilds() {
        Repository repository = owned();
        query("INSERT INTO guild_repository(guild_id, repository_id) VALUES (?, ?)")
                .single(call().bind(88L).bind(repository.id()))
                .insert();

        owners.delete(repository);

        assertTrue(data().repositories().byId(repository.id()).isEmpty());
        verify(tagCommands).repositoryDeleted(List.of(88L));
    }
}
