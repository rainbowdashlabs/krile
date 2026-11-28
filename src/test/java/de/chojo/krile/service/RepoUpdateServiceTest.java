/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Repository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RepoUpdateServiceTest {
    private static final String URL = "https://github.com/krile/tags.git";
    private RepositoryData repositories;
    private RepoUpdateService service;

    @BeforeEach
    void setUp() {
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        repositories = mock(RepositoryData.class);
        when(repositories.leastUpdated(anyInt(), anyInt())).thenReturn(List.of());
        service = new RepoUpdateService(configuration, repositories);
        Repository repository = mock(Repository.class);
        when(repository.url()).thenReturn(URL);
        service.schedule(repository);
    }

    @Test
    void skipsQueuedUrlWhoseRepositoriesWereDeleted() {
        when(repositories.byUrl(URL)).thenReturn(List.of());

        assertDoesNotThrow(service::run);
        verify(repositories).byUrl(URL);
    }

    @Test
    void failuresDoNotEscapeTheSchedule() {
        when(repositories.byUrl(URL)).thenThrow(new IllegalStateException("database down"));

        assertDoesNotThrow(service::run);
    }
}
