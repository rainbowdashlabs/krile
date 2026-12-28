/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Data;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.service.report.ReportService;
import de.chojo.krile.service.report.StatusChange;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RepoUpdateServiceTest {
    private static final String URL = "https://github.com/krile/tags.git";
    private Configuration configuration;
    private RepositoryData repositories;
    private RepoUpdateService service;
    private ReportService reports;

    @BeforeEach
    void setUp() {
        configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        repositories = mock(RepositoryData.class);
        when(repositories.leastUpdated(anyInt(), anyInt(), anyBoolean())).thenReturn(List.of());
        reports = mock(ReportService.class);
        service = new RepoUpdateService(configuration, repositories, reports, mock(TagCommandService.class));
        Repository repository = mock(Repository.class);
        when(repository.url()).thenReturn(URL);
        service.schedule(repository);
    }

    @Test
    void neverQueuesARepositoryOnKrile() {
        Repository krile = mock(Repository.class);
        when(krile.url()).thenReturn("https://krile.example/repositories/krile/krile/docs");
        when(krile.source()).thenReturn(Source.KRILE);

        service.schedule(krile);
        service.run();
        service.run();

        verify(repositories, never()).byUrl("https://krile.example/repositories/krile/krile/docs");
    }

    @Test
    void skipsQueuedUrlWhoseRepositoriesWereDeleted() {
        when(repositories.byUrl(URL)).thenReturn(List.of());

        assertDoesNotThrow(service::run);
        verify(repositories).byUrl(URL);
    }

    private Repository repository(int id, Optional<String> before, Optional<String> after) {
        Repository repository = mock(Repository.class);
        Data data = mock(Data.class);
        when(repository.id()).thenReturn(id);
        when(repository.url()).thenReturn(URL);
        when(repository.data()).thenReturn(data);
        when(data.status()).thenReturn(before, after);
        when(repositories.byId(id)).thenReturn(Optional.of(repository));
        return repository;
    }

    @Test
    void reportsStatusChangesOfTheRun() {
        Repository repository = repository(1, Optional.empty(), Optional.of("boom"));
        when(repositories.byUrl(URL)).thenReturn(List.of(repository));

        service.run();

        verify(reports).report(repository, new StatusChange("boom"));
    }

    @Test
    void unchangedStatusIsNotReported() {
        Repository repository = repository(1, Optional.of("boom"), Optional.of("boom"));
        when(repositories.byUrl(URL)).thenReturn(List.of(repository));

        service.run();

        verify(reports, never()).report(any(), any());
    }

    @Test
    void oneFailingReportDoesNotStopTheOthers() {
        Repository first = repository(1, Optional.empty(), Optional.of("boom"));
        Repository second = repository(2, Optional.empty(), Optional.of("bang"));
        when(repositories.byUrl(URL)).thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("discord down")).when(reports).report(first, new StatusChange("boom"));

        service.run();

        verify(reports).report(second, new StatusChange("bang"));
    }

    @Test
    void deletedRepositoriesAreNotReported() {
        Repository repository = repository(1, Optional.of("boom"), Optional.empty());
        when(repositories.byUrl(URL)).thenReturn(List.of(repository));
        when(repositories.byId(1)).thenReturn(Optional.empty());

        service.run();

        verify(reports, never()).report(any(), any());
    }

    @Test
    void pollsTokenedUrlsWhileTheApiIsOff() {
        when(configuration.main().api().enabled()).thenReturn(false);

        service.run();

        verify(repositories).leastUpdated(anyInt(), anyInt(), eq(true));
    }

    @Test
    void leavesTokenedUrlsToTheApiWhileItRuns() {
        when(configuration.main().api().enabled()).thenReturn(true);

        service.run();

        verify(repositories).leastUpdated(anyInt(), anyInt(), eq(false));
    }

    @Test
    void failuresDoNotEscapeTheSchedule() {
        when(repositories.byUrl(URL)).thenThrow(new IllegalStateException("database down"));

        assertDoesNotThrow(service::run);
    }
}
