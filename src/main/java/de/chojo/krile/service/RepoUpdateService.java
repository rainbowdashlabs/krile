/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.core.Threading;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.repository.tags.RelatedTagWarning;
import de.chojo.krile.service.report.ReportService;
import de.chojo.krile.service.report.StatusChange;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.logutil.marker.LogNotify;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * The RepoUpdateService class represents a service for scheduling and performing updates for repositories.
 * It implements the Runnable interface, allowing it to be scheduled and executed by a separate thread.
 */
public class RepoUpdateService implements Runnable {
    private static final Logger log = getLogger(RepoUpdateService.class);
    private final Configuration configuration;
    private final RepositoryData repositoryData;
    private final ReportService reports;
    private final TagCommandService tagCommands;
    private final Queue<String> priorityQueue = new ArrayDeque<>();
    private final Queue<String> repositoryQueue = new ArrayDeque<>();

    RepoUpdateService(
            Configuration configuration,
            RepositoryData repositoryData,
            ReportService reports,
            TagCommandService tagCommands) {
        this.configuration = configuration;
        this.repositoryData = repositoryData;
        this.reports = reports;
        this.tagCommands = tagCommands;
    }

    /**
     * Creates a new instance of RepoUpdateService.
     *
     * @param threading the Threading object to be used for scheduling repository updates
     * @param configuration the Configuration object containing the configuration details
     * @param repositoryData the RepositoryData object containing the repository data
     * @param reports the service that reports status changes to the guilds of the repositories
     * @param tagCommands the service that registers the tag commands of the guilds again after an update
     * @return a new instance of RepoUpdateService
     */
    public static RepoUpdateService create(
            Threading threading,
            Configuration configuration,
            RepositoryData repositoryData,
            ReportService reports,
            TagCommandService tagCommands) {
        log.info("Starting repository update service");
        RepoUpdateService repoUpdateService =
                new RepoUpdateService(configuration, repositoryData, reports, tagCommands);
        threading.botWorker().scheduleAtFixedRate(repoUpdateService, 30, 30, TimeUnit.SECONDS);
        return repoUpdateService;
    }

    /**
     * Schedules a repository for update. A repository on Krile is always current and is left out.
     *
     * @param repository the repository to be scheduled for update
     */
    public synchronized void schedule(Repository repository) {
        if (repository.source() == Source.KRILE) return;
        if (priorityQueue.contains(repository.url())) return;
        repositoryQueue.remove(repository.url());
        priorityQueue.add(repository.url());
    }

    /**
     * Updates the next queued repository. Errors are logged and never propagate, because an exception would cancel
     * the fixed-rate schedule and stop every later update.
     */
    @Override
    public void run() {
        try {
            String next = next();
            if (next != null) update(next);
        } catch (RuntimeException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Repository update failed", e);
        }
    }

    /**
     * Updates the specified repository and its associated repositories.
     *
     * @param repository the URL of the repository to be updated
     */
    private void update(String repository) {
        List<Repository> repositories = repositoryData.byUrl(repository);
        if (repositories.isEmpty()) {
            log.info("Skipping {}, its repositories were deleted", repository);
            return;
        }
        Map<Integer, String> before = statuses(repositories);
        try {
            updateAll(repository, repositories);
        } finally {
            reportChanges(repositories, before);
        }
    }

    private static Map<Integer, String> statuses(List<Repository> repositories) {
        Map<Integer, String> statuses = new HashMap<>();
        for (Repository repository : repositories) {
            statuses.put(repository.id(), repository.data().status().orElse(null));
        }
        return statuses;
    }

    private void reportChanges(List<Repository> repositories, Map<Integer, String> before) {
        for (Repository repository : repositories) {
            try {
                if (repositoryData.byId(repository.id()).isEmpty()) {
                    log.debug("Not reporting {}, it was deleted during the update", repository);
                    continue;
                }
                StatusChange.of(
                                before.get(repository.id()),
                                repository.data().status().orElse(null))
                        .ifPresent(change -> reports.report(repository, change));
            } catch (RuntimeException e) {
                log.error("Could not report the status of {}", repository, e);
            }
        }
    }

    private void updateAll(String repository, List<Repository> repositories) {
        Repository first = repositories.getFirst();
        log.info("Checking {} for updates", repository);
        try (var flat = RawRepository.remote(configuration, first.identifier(), true)) {
            if (flat.currentCommit().equals(first.data().get().commit())) {
                log.info("Repository {} is up to date", repository);
                for (Repository repo : repositories) repo.checked();
                return;
            }
        } catch (ImportException | IOException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Could not check repository {} for updates", repository, e);
        } catch (ParsingException e) {
            for (Repository repo : repositories) repo.updateFailed(e.getMessage());
            return;
        }

        log.info(
                "Repository {} is outdated. Performing update for {} outdated repositories",
                first.url(),
                repositories.size());
        try (var raw = RawRepository.remote(configuration, first.identifier())) {
            for (Repository repo : repositories) {
                updateRepository(raw.updateIdentifier(repo.identifier()), repo);
            }
        } catch (IOException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Could not update repository {}", repository, e);
            return;
        } catch (CancellationException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Repository {} timed out during update", repository);
        } catch (Throwable e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Severe error during repository update of {}", repository, e);
        }
        tagCommands.repositoriesUpdated(
                repositories.stream().map(Repository::id).toList());
        log.info("Updated {}.", repository);
    }

    /**
     * Takes the next repository URL to update. Scheduled repositories come first, then the least recently updated
     * ones. The queues are filled from the API and from commands as well, so access is synchronized.
     *
     * @return the URL, or null when nothing is to be updated
     */
    private synchronized String next() {
        if (repositoryQueue.isEmpty()) {
            schedule();
        }
        if (!priorityQueue.isEmpty()) return priorityQueue.poll();
        return repositoryQueue.poll();
    }

    /**
     * Schedules the update of repositories.
     * The method adds the least updated repositories to the repository queue for further processing.
     */
    void schedule() {
        repositoryQueue.addAll(repositoryData.leastUpdated(
                configuration.main().repositories().check(),
                10,
                !configuration.main().api().enabled()));
    }

    /**
     * Updates a repository.
     * The method runs the update process for the given repository asynchronously.
     * If the update takes longer than 1 minute, it is considered failed.
     *
     * @param raw The raw repository data used for update.
     * @param repo The repository to be updated.
     */
    private void updateRepository(RawRepository raw, Repository repo) {
        var update = CompletableFuture.runAsync(() -> {
            try {
                log.info(LogNotify.STATUS, "Updating {}", repo);
                List<RelatedTagWarning> warnings = repo.update(raw);
                if (!warnings.isEmpty()) reports.warn(repo, warnings);
            } catch (ImportException e) {
                log.error(LogNotify.NOTIFY_ADMIN, "Could not update repository {}", repo, e);
            } catch (ParsingException e) {
                repo.updateFailed(e.getMessage());
            }
        });
        try {
            update.orTimeout(1, TimeUnit.MINUTES).join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof TimeoutException) {
                repo.updateFailed("Update took too long.");
            } else {
                log.error(LogNotify.NOTIFY_ADMIN, "Unexpected error while updating {}", repo, e.getCause());
                repo.updateFailed("Unexpected error during the update.");
            }
        }
    }
}
