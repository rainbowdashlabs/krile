/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Demo mode for local development: on start the database is wiped and filled with repositories, tags, revisions,
 * proposals and statistics, linked to the test server and the developer's account.
 * <p>
 * Login and the bot stay real Discord, so the servers and owners refer to a real test server and real
 * accounts. Demo mode only runs together with test mode, because seeding deletes everything in the schema.
 */
@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "CanBeFinal", "MismatchedQueryAndUpdateOfCollection"})
public class Demo {
    /**
     * The platform name of the repositories built from the fixtures.
     */
    public static final String PLATFORM = "Demo";

    private static final String FIXTURE_LINK =
            "https://github.com/rainbowdashlabs/krile/tree/main/src/demo/repositories/{user}/{repo}";

    private boolean enabled = false;
    private String fixtures = "src/demo/repositories";
    private String gitDirectory = "build/demo/git";
    private List<Long> guilds = new ArrayList<>();
    private List<Long> owners = new ArrayList<>();
    private List<Long> members = new ArrayList<>();

    /**
     * Whether the database is seeded on start.
     *
     * @return true when demo mode is on
     */
    public boolean enabled() {
        return enabled;
    }

    /**
     * Refuses demo mode outside test mode, so a production configuration can never have its schema wiped.
     *
     * @param settings the base settings
     * @throws IllegalStateException if demo mode is on without test mode
     */
    public void requireTestMode(BaseSettings settings) {
        if (enabled && !settings.testMode()) {
            throw new IllegalStateException(
                    "Demo mode deletes everything in the schema and only runs together with testMode.");
        }
    }

    /**
     * The servers the seeded repositories are added to.
     *
     * @param settings the base settings, whose test server is the default
     * @return the server ids
     */
    public List<Long> guilds(BaseSettings settings) {
        if (!guilds.isEmpty()) return List.copyOf(guilds);
        return settings.botGuild() == 0 ? List.of() : List.of(settings.botGuild());
    }

    /**
     * The accounts that own the seeded repositories.
     *
     * @param settings the base settings, whose bot owners are the default
     * @return the user ids
     */
    public List<Long> owners(BaseSettings settings) {
        return owners.isEmpty() ? settings.botOwners() : List.copyOf(owners);
    }

    /**
     * Further accounts used as authors, second owners and authors of proposals, so lists show more than one person.
     *
     * @return the user ids
     */
    public List<Long> members() {
        return List.copyOf(members);
    }

    /**
     * The folder of the fixture repositories, one folder per owner and repository, each holding its commits.
     *
     * @return the folder
     */
    public Path fixtures() {
        return Path.of(fixtures).toAbsolutePath().normalize();
    }

    /**
     * The folder the git repositories are built in from the fixtures.
     *
     * @return the folder
     */
    public Path gitDirectory() {
        return Path.of(gitDirectory).toAbsolutePath().normalize();
    }

    /**
     * The folder of the database migrations, whose changes lead to a new seed.
     *
     * @return the folder
     */
    public Path migrations() {
        return Path.of("src/main/resources/database").toAbsolutePath().normalize();
    }

    /**
     * The file holding the fingerprint of the migrations and fixtures the last seed was made from, next to the git
     * repositories.
     *
     * @return the file
     */
    public Path seedFingerprint() {
        Path parent = gitDirectory().getParent();
        return (parent == null ? gitDirectory() : parent).resolve("seed.fingerprint");
    }

    /**
     * The location of the repositories built from the fixtures. They are cloned through {@code file://} addresses,
     * and their file and directory links lead to the fixture folder in the Krile repository.
     *
     * @return the location
     */
    public RepositoryLocation location() {
        return new RepositoryLocation(
                PLATFORM,
                "file://%s/{user}/{repo}.git".formatted(gitDirectory()),
                "file:///",
                FIXTURE_LINK,
                FIXTURE_LINK);
    }
}
