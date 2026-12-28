/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.owner;

import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.service.RepoUpdateService;
import de.chojo.krile.util.Tokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RefreshHandlerTest {
    private static final String TOKEN = Tokens.generate();
    private static final String OTHER = Tokens.generate();
    private RepositoryData repositories;
    private RepoUpdateService updates;
    private Repository repository;
    private RefreshHandler handler;

    @BeforeEach
    void setUp() {
        repositories = mock(RepositoryData.class);
        updates = mock(RepoUpdateService.class);
        repository = mock(Repository.class);
        when(repositories.tokenMatches(42, TOKEN)).thenReturn(true);
        when(repositories.byId(42)).thenReturn(Optional.of(repository));
        handler = new RefreshHandler(repositories, updates);
    }

    @Test
    void schedulesWithTheRightToken() {
        assertEquals(RefreshHandler.Answer.SCHEDULED, handler.refresh("42", "Bearer " + TOKEN));
        verify(updates).schedule(repository);
    }

    @Test
    void bearerIsCaseInsensitive() {
        assertEquals(RefreshHandler.Answer.SCHEDULED, handler.refresh("42", "bearer " + TOKEN));
    }

    @Test
    void refusesWrongTokensAndUnknownRepositoriesAlike() {
        assertEquals(RefreshHandler.Answer.UNAUTHORIZED, handler.refresh("42", "Bearer " + OTHER));
        assertEquals(RefreshHandler.Answer.UNAUTHORIZED, handler.refresh("43", "Bearer " + TOKEN));
        verify(updates, never()).schedule(any());
    }

    @Test
    void malformedRequestsNeverReachTheDatabase() {
        for (String authorization : new String[] {
            null,
            TOKEN,
            "Bearer ",
            "Bearer short",
            "Bearer " + TOKEN + "x",
            "Bearer " + TOKEN.replace(TOKEN.charAt(0), '+'),
            "Basic " + TOKEN
        }) {
            assertEquals(RefreshHandler.Answer.UNAUTHORIZED, handler.refresh("42", authorization), authorization);
        }
        assertEquals(RefreshHandler.Answer.UNAUTHORIZED, handler.refresh("abc", "Bearer " + TOKEN));
        verifyNoInteractions(repositories, updates);
    }
}
