/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.repo;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static java.util.Collections.emptyList;
import static java.util.Objects.requireNonNullElse;

// TODO: Idea: Parent repositories, to directly include them.
// Also add a priority for this repo and parent repos to allow overwriting tags. (Probably too complex),
public record RepoConfig(
        @Nullable String name,
        @Nullable String description,
        String directory,
        List<String> category,
        Visibility visibility,
        @Nullable String language,
        List<String> include,
        List<String> exclude,
        boolean deep,
        List<Long> owners,
        @Nullable Long guild,
        @Nullable String invite,
        List<String> docs,
        @Nullable Integer accent) {
    /**
     * Most owners a repository may list, so they fit into one field of the repository info.
     */
    public static final int MAX_OWNERS = 25;

    private static final Pattern INVITE =
            Pattern.compile("^https://(?:www\\.)?(?:discord\\.gg|discord(?:app)?\\.com/invite)/[A-Za-z0-9-]{1,64}/?$");

    /**
     * Creates a new {@code RepoConfig} object with the given parameters.
     *
     * @param name        the name of the repository
     * @param description the description of the repository
     * @param category    the category of the repository
     * @param publicRepo  the old flag for the visibility: set stands for {@link Visibility#PUBLIC}, unset for
     *                    {@link Visibility#UNLISTED}; {@code visibility} takes its place when both are given
     * @param visibility  who finds and imports the repository: {@code public}, {@code unlisted} or {@code private}
     * @param language    the language of the repository
     * @param directory   the directory of the repository
     * @param include     the list of files to include in the repository
     * @param exclude     the list of files to exclude from the repository
     * @param deep        whether to include subdirectories in the repository
     * @param owners      Discord user ids of the users who own the repository
     * @param guild       id of the Discord guild responsible for the repository
     * @param invite      invite to that guild, a {@code discord.gg} or {@code discord.com/invite} link
     * @param docs        directories of documentation files whose tag blocks become tags, relative to the
     *                    repository; scanned recursively, independent of {@code include}, {@code exclude} and
     *                    {@code deep}
     * @return a new {@code RepoConfig} object with the given parameters
     * @throws IllegalArgumentException when the invite is no Discord invite link, an owner or the guild is no id, more
     *                                  than {@link #MAX_OWNERS} owners are listed, or the visibility is unknown
     */
    @JsonCreator
    public static RepoConfig create(
            @JsonProperty("name") String name,
            @JsonProperty("description") String description,
            @JsonProperty("category") List<String> category,
            @JsonProperty("public") Boolean publicRepo,
            @JsonProperty("visibility") String visibility,
            @JsonProperty("language") String language,
            @JsonProperty("directory") String directory,
            @JsonProperty("include") List<String> include,
            @JsonProperty("exclude") List<String> exclude,
            @JsonProperty("deep") Boolean deep,
            @JsonProperty("owners") List<Long> owners,
            @JsonProperty("guild") Long guild,
            @JsonProperty("invite") String invite,
            @JsonProperty("docs") List<String> docs,
            @JsonProperty("accent") String accent) {
        List<String> docDirectories = requireNonNullElse(docs, emptyList());
        if (docDirectories.stream().anyMatch(docDirectory -> docDirectory == null || docDirectory.isBlank())) {
            throw new IllegalArgumentException("docs must only contain directories");
        }
        List<Long> ownerIds = requireNonNullElse(owners, emptyList());
        if (ownerIds.size() > MAX_OWNERS) {
            throw new IllegalArgumentException("owners may list at most %d users".formatted(MAX_OWNERS));
        }
        if (ownerIds.stream().anyMatch(owner -> owner == null || owner <= 0)) {
            throw new IllegalArgumentException("owners must only contain Discord user ids");
        }
        if (guild != null && guild <= 0) {
            throw new IllegalArgumentException("guild must be a Discord guild id");
        }
        if (invite != null && !INVITE.matcher(invite).matches()) {
            throw new IllegalArgumentException(
                    "invite must be a Discord invite link like https://discord.gg/abc, not " + invite);
        }
        return new RepoConfig(
                name,
                description,
                requireNonNullElse(directory, ""),
                requireNonNullElse(category, emptyList()),
                visibility(visibility, publicRepo),
                language,
                requireNonNullElse(include, emptyList()),
                requireNonNullElse(exclude, emptyList()),
                requireNonNullElse(deep, false),
                List.copyOf(ownerIds),
                guild,
                invite,
                List.copyOf(docDirectories),
                accent == null ? null : CardMeta.colour(accent));
    }

    private static Visibility visibility(@Nullable String visibility, @Nullable Boolean publicRepo) {
        if (visibility == null) return Visibility.ofPublicFlag(requireNonNullElse(publicRepo, false));
        try {
            return Visibility.valueOf(visibility.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("visibility must be public, unlisted or private, not " + visibility, e);
        }
    }

    /**
     * Checks if the given file path is included in the repository.
     *
     * @param path the path of the file to check
     * @return true if the file is included in the repository, false otherwise
     */
    public boolean included(Path path) {
        String name = path.toFile().getName();
        if (!name.endsWith(".md")) return false;
        name = name.replace(".md", "");
        if (!include.isEmpty()) return include.contains(name);
        if (!exclude.isEmpty()) return !exclude.contains(name);
        return true;
    }
}
