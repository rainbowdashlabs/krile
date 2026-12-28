/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.repo;

import de.chojo.krile.commands.tag.TagCard;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.RepositoryLocation;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.parsing.ComponentsContent;
import de.chojo.krile.tagimport.tag.parsing.DocTagParser;
import de.chojo.krile.tagimport.tag.parsing.EmbedContent;
import de.chojo.krile.tagimport.tag.parsing.TagParser;
import org.eclipse.jgit.api.CloneCommand;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.slf4j.Logger;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * The RawRepository class represents a repository with raw data.
 * It allows retrieval of repository information and manipulation of its identifier.
 */
public class RawRepository {
    private static final ObjectMapper MAPPER = YAMLMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
            .build();
    private static final Logger log = getLogger(RawRepository.class);
    private final String url;
    private final Identifier identifier;
    private final Path root;
    private final Git git;
    private final Path path;
    private RepoConfig configuration;

    protected RawRepository(String url, Identifier identifier, Path root, Git git) {
        this.url = url;
        this.identifier = identifier;
        this.root = root.toAbsolutePath().normalize();
        this.path = identifier.path() == null ? this.root : this.root.resolve(identifier.path());
        this.git = git;
    }

    /**
     * Returns the same repository but with a new identifier set.
     *
     * @param identifier new identifier
     * @return new repository instance
     * @throws IllegalArgumentException when the old and new identifier are not of the same url
     */
    public RawRepository updateIdentifier(Identifier identifier) {
        if (!this.identifier.equalsRepository(identifier)) {
            throw new IllegalArgumentException(
                    "Identifier %s and %s do not share the same url".formatted(this.identifier, identifier));
        }
        return new RawRepository(url, identifier, root, git);
    }

    /**
     * Creates a remote repository with the specified configuration and identifier.
     *
     * @param configuration the configuration of the remote repository
     * @param identifier the identifier of the remote repository
     * @return a RemoteRepository instance representing the remote repository
     * @throws ImportException if there is an error importing the remote repository
     * @throws ParsingException if there is an error parsing the remote repository
     */
    public static RemoteRepository remote(Configuration configuration, Identifier identifier)
            throws ImportException, ParsingException {
        return remote(configuration, identifier, false);
    }

    /**
     * Creates a remote repository with the specified configuration and identifier.
     *
     * @param configuration the configuration of the remote repository
     * @param identifier the identifier of the remote repository
     * @param flat indicating if a flat repository should be created
     * @return a RemoteRepository instance representing the remote repository
     * @throws ImportException if there is an error importing the remote repository
     * @throws ParsingException if there is an error parsing the remote repository
     */
    public static RemoteRepository remote(Configuration configuration, Identifier identifier, boolean flat)
            throws ImportException, ParsingException {
        RepositoryLocation location =
                configuration.main().repositories().find(identifier).get();
        String url = location.url(identifier);
        Path git = null;
        try {
            git = Files.createTempDirectory("git");
        } catch (IOException e) {
            throw new ImportException("Could not create temporary file", e);
        }
        CloneCommand cloneCommand = Git.cloneRepository().setURI(url).setDirectory(git.toFile());
        if (flat) {
            log.info("Creating flat repo for {}", url);
            cloneCommand.setDepth(1);
        } else {
            log.info("Creating full repo for {}", url);
        }
        try {
            cloneCommand.call();
        } catch (GitAPIException e) {
            throw new ParsingException("Repository url is invalid " + url);
        }
        try {
            return new RemoteRepository(url, identifier, git, Git.open(git.toFile()));
        } catch (IOException e) {
            throw new ParsingException(e.getMessage(), e);
        }
    }

    /**
     * Creates a local repository with the specified git path, repository location, and identifier.
     *
     * @param git the path to the local git repository
     * @param loc the location of the repository
     * @param identifier the identifier of the local repository
     * @return a RawRepository instance representing the local repository
     * @throws IOException if there is an error opening the local git repository
     */
    public static RawRepository local(Path git, RepositoryLocation loc, Identifier identifier) throws IOException {
        String url = loc.url(identifier.user(), identifier.repo());
        return new RawRepository(url, identifier, git, Git.open(git.toFile()));
    }

    public RepoConfig configuration() throws ParsingException {
        if (configuration != null) return configuration;
        Path path = findConfigPath();
        try {
            configuration = MAPPER.readValue(path.toFile(), RepoConfig.class);
        } catch (JacksonException e) {
            log.error("Could not parse config file", e);
            throw new ParsingException("Could not parse configuration file.\n" + e.getMessage(), e);
        }
        return configuration;
    }

    /**
     * Retrieves a list of RawTags for the repository.
     *
     * @return a List of RawTag instances representing the tags in the repository
     * @throws ParsingException if there is an error parsing the tag files
     * @throws ImportException if there is an error importing the tag files
     */
    public List<RawTag> tags() throws ParsingException, ImportException {
        Map<String, String> ids = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        List<RawTag> tags = new ArrayList<>();
        Integer accent = configuration().accent();
        for (RawTag file : fileTags()) {
            RawTag tag = file.withDefaultAccent(accent);
            String location = tag.fileMeta().fileName();
            checkContent(tag, location);
            claim(ids, names, tag, location);
            tags.add(tag);
        }
        for (DocTagParser.DocTag docTag : docTags()) {
            RawTag tag = docTag.tag().withDefaultAccent(accent);
            String location = "%s:%d".formatted(tag.fileMeta().fileName(), docTag.line());
            checkContent(tag, location);
            claim(ids, names, tag, location);
            tags.add(tag);
        }
        return tags;
    }

    /**
     * Refuses a tag whose content Discord would refuse or Krile could not show, so it fails the import instead of
     * failing when someone uses it.
     *
     * @param tag      the tag
     * @param location the file of the tag, with the line for a tag in documentation
     * @throws ParsingException if the content breaks a rule
     */
    public static void checkContent(RawTag tag, String location) throws ParsingException {
        try {
            switch (tag.meta().type()) {
                case COMPONENTS ->
                    ComponentsContent.parse(tag.text(), !tag.meta().related().isEmpty());
                case EMBED -> EmbedContent.parse(tag.text());
                case TEXT -> {
                    if (tag.meta().card().steps()) RawTag.checkSteps(tag.text(), tag.meta());
                    RawTag.checkVariants(tag.text());
                    if (!RawTag.knowsDefaultVariant(tag.text(), tag.meta())) {
                        throw new IllegalArgumentException("default is no variant of the tag: "
                                + tag.meta().card().defaultVariant());
                    }
                    if (tag.meta().card().isCard())
                        TagCard.check(
                                tag.splitText(), tag.variants(), tag.meta().card());
                }
            }
        } catch (ComponentsContent.InvalidComponents | EmbedContent.InvalidEmbeds | IllegalArgumentException e) {
            throw new ParsingException("%s: %s".formatted(location, e.getMessage()), e);
        }
    }

    private static void claim(Map<String, String> ids, Map<String, String> names, RawTag tag, String location)
            throws ParsingException {
        String id = ids.putIfAbsent(tag.meta().id(), location);
        if (id != null) {
            throw new ParsingException("%s: the tag id %s is already used by %s"
                    .formatted(location, tag.meta().id(), id));
        }
        String name = names.putIfAbsent(tag.meta().tag(), location);
        if (name != null) {
            throw new ParsingException("%s: the tag name %s is already used by %s"
                    .formatted(location, tag.meta().tag(), name));
        }
    }

    private List<DocTagParser.DocTag> docTags() throws ParsingException, ImportException {
        Set<Path> files = new TreeSet<>();
        for (String directory : configuration().docs()) {
            Path docs = contained(repositoryPath().resolve(directory), "docs directory");
            if (!Files.isDirectory(docs, LinkOption.NOFOLLOW_LINKS)) {
                throw new ParsingException("The docs directory %s does not exist.".formatted(directory));
            }
            try (var stream = Files.walk(docs)) {
                stream.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                        .filter(RawRepository::isMarkdown)
                        .forEach(files::add);
            } catch (IOException e) {
                throw new ImportException(e);
            }
        }
        List<DocTagParser.DocTag> tags = new ArrayList<>();
        for (Path file : files) tags.addAll(new DocTagParser(this, file).tags());
        return tags;
    }

    private List<RawTag> fileTags() throws ParsingException, ImportException {
        RepoConfig configuration = configuration();
        try (var files = listFiles(tagPath(), configuration.deep())) {
            List<Path> list = files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .filter(p -> p.toFile().getName().endsWith(".md"))
                    .filter(configuration::included)
                    .toList();
            List<RawTag> tags = new ArrayList<>();
            for (Path tagPath : list) {
                TagParser parse = TagParser.parse(this, tagPath);
                try {
                    tags.add(parse.tag());
                } catch (ParsingException e) {
                    log.error("Error while parsing file {}", tagPath.getFileName(), e);
                    throw new ParsingException(
                            "Failed to parse file %s%n%s".formatted(tagPath.getFileName(), e.getMessage()), e);
                }
            }
            return tags;
        } catch (IOException e) {
            throw new ImportException(e);
        }
    }

    /**
     * Returns a stream of file paths for the specified directory.
     *
     * @param path the directory path
     * @param deep indicates whether subdirectories should be included in the search
     * @return a stream of Path instances representing the files in the directory
     * @throws IOException if an I/O error occurs while listing the files
     */
    private Stream<Path> listFiles(Path path, boolean deep) throws IOException {
        return deep ? Files.walk(path) : Files.list(path);
    }

    /**
     * Resolves the path of the specified directory using the configuration directory value.
     *
     * @return the resolved path of the directory
     * @throws ParsingException if an error occurs while parsing the directory configuration
     */
    public Path tagPath() throws ParsingException {
        return contained(repositoryPath().resolve(configuration().directory()), "directory");
    }

    /**
     * The directory of this Krile repository inside the git repository, the identifier's sub path.
     *
     * @return the directory
     * @throws ParsingException when the sub path leaves the git repository
     */
    private Path repositoryPath() throws ParsingException {
        return contained(path, "path");
    }

    /**
     * Whether the real path of the nearest existing part of a path lies inside the repository. A final link is not
     * followed when looking for that part, so a dangling link counts as outside.
     *
     * @param path the path to check
     * @return true when the path stays inside the repository
     */
    private boolean realPathInside(Path path) {
        Path existing = path;
        while (existing != null && !Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) existing = existing.getParent();
        if (existing == null) return false;
        try {
            return existing.toRealPath().startsWith(root.toRealPath());
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Makes sure a path stays inside the cloned git repository, also after following symbolic links. A repository
     * must not make Krile read files of the host, such as its configuration.
     *
     * @param candidate the path to check
     * @param name      what the path is, for the error message
     * @return the normalized path
     * @throws ParsingException when the path leaves the repository
     */
    private Path contained(Path candidate, String name) throws ParsingException {
        Path normalized = candidate.toAbsolutePath().normalize();
        if (!normalized.startsWith(root) || !realPathInside(normalized))
            throw new ParsingException("The %s leaves the repository.".formatted(name));
        return normalized;
    }

    /**
     * The path of a file relative to the root of the git repository, as git knows it. Symbolic links inside the
     * repository are resolved, because git tracks the file under its real path.
     *
     * @param path the path to relativize
     * @return the relative path of the specified path
     */
    public Path relativize(Path path) {
        try {
            return root.toRealPath().relativize(path.toRealPath());
        } catch (IOException e) {
            return root.relativize(path.toAbsolutePath().normalize());
        }
    }

    /**
     * Returns the name of the current commit in the Git repository.
     *
     * @return the name of the current commit
     * @throws ImportException if an error occurs while determining the commit
     */
    public String currentCommit() throws ImportException {
        try {
            return git().getRepository().resolve("HEAD").getName();
        } catch (IOException e) {
            throw new ImportException("Could not determine commit", e);
        }
    }

    /**
     * Returns the name of the current branch in the Git repository.
     *
     * @return the name of the current branch
     * @throws ImportException if an error occurs while determining the branch
     */
    public String currentBranch() throws ImportException {
        try {
            return git().getRepository().getBranch();
        } catch (IOException e) {
            throw new ImportException("Could not determine branch", e);
        }
    }

    /**
     * Returns the URL of the Git repository.
     *
     * @return the URL of the Git repository
     */
    public String url() {
        return url;
    }

    /**
     * Returns the identifier of the method.
     *
     * @return the identifier of the method
     */
    public Identifier identifier() {
        return identifier;
    }

    /**
     * Returns the root path of the repository.
     *
     * @return the root path of the repository
     */
    public Path root() {
        return root;
    }

    /**
     * Returns the current path of the repository.
     *
     * @return the current path of the repository
     */
    public Path path() {
        return path;
    }

    /**
     * Returns the Git object associated with the repository.
     *
     * @return the Git object associated with the repository
     */
    public Git git() {
        return git;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (RawRepository) obj;
        return Objects.equals(this.url, that.url)
                && Objects.equals(this.identifier, that.identifier)
                && Objects.equals(this.root, that.root)
                && Objects.equals(this.git, that.git);
    }

    @Override
    public int hashCode() {
        return Objects.hash(url, identifier, root, git);
    }

    @Override
    public String toString() {
        return "RawRepository[" + "url="
                + url + ", " + "identifier="
                + identifier + ", " + "path="
                + root + ", " + "git="
                + git + ']';
    }

    /**
     * Finds the path of the configuration file for the repository.
     *
     * @return the path of the configuration file
     * @throws ParsingException if no configuration file is found
     */
    private Path findConfigPath() throws ParsingException {
        // TODO: Probably a bot config value
        final String[] paths = new String[] {".krile", ".github", ".gitlab", ""};
        final String[] files = new String[] {"krile.yaml", "krile.yml", "krile.json"};
        Path base = repositoryPath();
        for (String currPath : paths) {
            for (String currFile : files) {
                Path resolved = base.resolve(currPath).resolve(currFile);
                if (Files.isRegularFile(resolved, LinkOption.NOFOLLOW_LINKS))
                    return contained(resolved, "configuration");
            }
        }
        throw new ParsingException(
                "No configuration file found. Create a file called krile.yaml, krile.yml or krile.json");
    }

    private static boolean isMarkdown(Path file) {
        Path name = file.getFileName();
        return name != null && name.toString().endsWith(".md");
    }
}
