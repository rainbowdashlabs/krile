/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.blame.BlameResult;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The content and git history of one file of a repository: who wrote which lines, and when the file was created and
 * last changed. Blame and history are read once and kept, so several tags of one file share them.
 */
public class FileHistory {
    private final RawRepository repository;
    private final Path file;
    private BlameResult blame;
    private List<RevCommit> commits;

    public FileHistory(RawRepository repository, Path file) {
        this.repository = repository;
        this.file = file;
    }

    /**
     * The path of the file relative to the directory of the Krile repository, with {@code /} as separator. Links to
     * the file are built from it.
     *
     * @return the relative path
     */
    public String location() {
        return repository
                .path()
                .toAbsolutePath()
                .normalize()
                .relativize(file.toAbsolutePath().normalize())
                .toString()
                .replace('\\', '/');
    }

    /**
     * Reads the file without following a symbolic link.
     *
     * @return the content
     * @throws ImportException when the file cannot be read
     */
    public String content() throws ImportException {
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ImportException("Could not read file", e);
        }
    }

    /**
     * The authors of every line of the file.
     *
     * @return the authors
     * @throws ImportException when git cannot blame the file
     */
    public Collection<RawAuthor> authors() throws ImportException {
        return authors(1, Integer.MAX_VALUE);
    }

    /**
     * The authors of a range of lines.
     *
     * @param firstLine first line, starting at 1
     * @param lastLine  last line, inclusive
     * @return the authors
     * @throws ImportException when git cannot blame the file
     */
    public Collection<RawAuthor> authors(int firstLine, int lastLine) throws ImportException {
        BlameResult blame = blame();
        Set<RawAuthor> authors = new LinkedHashSet<>();
        int last = Math.min(lastLine, blame.getResultContents().size());
        for (int line = Math.max(firstLine, 1); line <= last; line++) {
            RevCommit commit = blame.getSourceCommit(line - 1);
            if (commit == null) continue;
            PersonIdent author = commit.getAuthorIdent();
            authors.add(new RawAuthor(author.getName(), author.getEmailAddress()));
        }
        return authors;
    }

    /**
     * The commit that added the file.
     *
     * @return time and author of that commit
     * @throws ImportException when the history cannot be read
     */
    public FileEvent created() throws ImportException {
        List<RevCommit> commits = commits();
        return event(commits.getLast());
    }

    /**
     * The commit that changed the file last.
     *
     * @return time and author of that commit
     * @throws ImportException when the history cannot be read
     */
    public FileEvent modified() throws ImportException {
        return event(commits().getFirst());
    }

    private BlameResult blame() throws ImportException {
        if (blame != null) return blame;
        try {
            blame = new Git(repository.git().getRepository())
                    .blame()
                    .setFilePath(gitPath())
                    .call();
        } catch (GitAPIException e) {
            throw new ImportException("Could not create blame", e);
        }
        if (blame == null) throw new ImportException("The file %s is not tracked by git".formatted(location()));
        return blame;
    }

    private List<RevCommit> commits() throws ImportException {
        if (commits != null) return commits;
        List<RevCommit> commits = new ArrayList<>();
        try {
            new Git(repository.git().getRepository())
                    .log()
                    .addPath(gitPath())
                    .call()
                    .forEach(commits::add);
        } catch (GitAPIException e) {
            throw new ImportException(e);
        }
        if (commits.isEmpty()) throw new ImportException("The file %s has no commits".formatted(location()));
        this.commits = commits;
        return commits;
    }

    private static FileEvent event(RevCommit commit) {
        return new FileEvent(commit.getCommitterIdent().getWhenAsInstant(), RawAuthor.of(commit.getAuthorIdent()));
    }

    private String gitPath() {
        return repository.relativize(file).toString().replace('\\', '/');
    }
}
