/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.demo;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.PersonIdent;
import org.slf4j.Logger;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * Builds git repositories from the fixture folders, so the import of demo repositories clones, parses and reads
 * history as it does for any other repository.
 *
 * <p>A fixture is a folder {@code <owner>/<repo>} holding one folder per commit, applied in the order of their
 * names. A commit folder holds a {@code commit.yml} with {@code author}, {@code email}, {@code daysAgo},
 * {@code message} and optionally {@code afterImport}; its other files are laid over the repository before the
 * commit, with the {@link Placeholders} replaced. Commits marked {@code afterImport} are held back until
 * {@link Fixture#commitHeldBack()}, so an update finds them after the import.
 */
public final class FixtureRepositories {
    private static final Logger log = getLogger(FixtureRepositories.class);
    private static final String COMMIT_FILE = "commit.yml";
    private static final YAMLMapper YAML = YAMLMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    private FixtureRepositories() {}

    /**
     * Builds every fixture into a fresh git repository at {@code <target>/<owner>/<repo>.git}, replacing what the
     * target held before.
     *
     * @param fixtures     the fixture folder
     * @param target       the folder for the git repositories
     * @param placeholders the ids for the placeholders
     * @return the built repositories, in the order of their folders
     * @throws IOException if a file cannot be read or written, or git fails
     */
    public static List<Fixture> build(Path fixtures, Path target, Placeholders placeholders) throws IOException {
        delete(target);
        List<Fixture> built = new ArrayList<>();
        for (Path owner : folders(fixtures)) {
            for (Path repo : folders(owner)) {
                built.add(buildOne(name(owner), name(repo), repo, target, placeholders));
            }
        }
        log.info("Built {} demo repositories in {}", built.size(), target);
        return built;
    }

    private static Fixture buildOne(String owner, String repo, Path fixture, Path target, Placeholders placeholders)
            throws IOException {
        Path git = target.resolve(owner).resolve(repo + ".git");
        Files.createDirectories(git);
        try (Git repository =
                Git.init().setDirectory(git.toFile()).setInitialBranch("main").call()) {
            List<Path> heldBack = new ArrayList<>();
            for (Path step : folders(fixture)) {
                if (commitInfo(step).afterImport()) {
                    heldBack.add(step);
                } else {
                    commit(repository, git, step, placeholders);
                }
            }
            return new Fixture(owner, repo, git, List.copyOf(heldBack), placeholders);
        } catch (GitAPIException e) {
            throw new IOException("Could not build the demo repository " + fixture, e);
        }
    }

    private static void commit(Git repository, Path git, Path step, Placeholders placeholders)
            throws IOException, GitAPIException {
        CommitInfo info = commitInfo(step);
        try (Stream<Path> files = Files.walk(step)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                Path relative = step.relativize(file);
                if (relative.toString().equals(COMMIT_FILE)) continue;
                Path destination = git.resolve(relative);
                Path folder = destination.getParent();
                if (folder != null) Files.createDirectories(folder);
                String content = Files.readString(file, StandardCharsets.UTF_8);
                Files.writeString(destination, placeholders.apply(content), StandardCharsets.UTF_8);
            }
        }
        repository.add().addFilepattern(".").call();
        Instant when = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(Duration.ofDays(info.daysAgo()));
        PersonIdent person = new PersonIdent(info.author(), info.email(), when, ZoneOffset.UTC);
        repository
                .commit()
                .setAuthor(person)
                .setCommitter(person)
                .setMessage(info.message())
                .setSign(false)
                .call();
    }

    private static CommitInfo commitInfo(Path step) throws IOException {
        Path file = step.resolve(COMMIT_FILE);
        if (!Files.isRegularFile(file)) throw new IOException("The commit folder " + step + " has no " + COMMIT_FILE);
        return YAML.readValue(file.toFile(), CommitInfo.class);
    }

    private static String name(Path folder) throws IOException {
        Path name = folder.getFileName();
        if (name == null) throw new IOException("The fixture folder " + folder + " has no name");
        return name.toString();
    }

    private static List<Path> folders(Path parent) throws IOException {
        try (Stream<Path> children = Files.list(parent)) {
            return children.filter(Files::isDirectory).sorted().toList();
        }
    }

    private static void delete(Path folder) throws IOException {
        if (!Files.exists(folder)) return;
        try (Stream<Path> paths = Files.walk(folder)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    private record CommitInfo(String author, String email, int daysAgo, String message, boolean afterImport) {}

    /**
     * A git repository built from a fixture.
     *
     * @param owner        the owner part of its identifier
     * @param repo         the repository part of its identifier
     * @param git          the folder of the repository
     * @param heldBack     the commit folders held back until after the import
     * @param placeholders the ids for the placeholders
     */
    public record Fixture(String owner, String repo, Path git, List<Path> heldBack, Placeholders placeholders) {
        /**
         * Whether commits are held back for an update after the import.
         *
         * @return true when there are any
         */
        public boolean hasHeldBack() {
            return !heldBack.isEmpty();
        }

        /**
         * Commits the held back commit folders.
         *
         * @throws IOException if a file cannot be written or git fails
         */
        public void commitHeldBack() throws IOException {
            try (Git repository = Git.open(git.toFile())) {
                for (Path step : heldBack) commit(repository, git, step, placeholders);
            } catch (GitAPIException e) {
                throw new IOException("Could not commit to the demo repository " + git, e);
            }
        }
    }
}
