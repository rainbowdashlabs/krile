/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.core.Data;
import de.chojo.krile.core.Threading;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * Base of tests that need the database. A PostgreSQL container is started once per test run and set up through
 * {@link Data#create}, so the schema patches run exactly as on start of the bot. Every test begins without
 * repositories.
 * <p>
 * The tests are skipped where no Docker is available.
 */
@Testcontainers(disabledWithoutDocker = true)
public abstract class DatabaseTest {
    private static PostgreSQLContainer postgres;
    private static Configuration configuration;
    private static Data data;

    @BeforeAll
    static void startDatabase() throws IOException, SQLException, InterruptedException {
        if (data != null) return;
        postgres = new PostgreSQLContainer("postgres:17");
        postgres.start();
        Path base = Files.createTempDirectory("krile-test-config");
        Files.writeString(base.resolve("config.yml"), """
                database:
                  host: %s
                  port: "%d"
                  database: %s
                  schema: krile
                  user: %s
                  password: %s
                api:
                  url: https://krile.example
                baseSettings:
                  testMode: true
                demo:
                  enabled: true
                  guilds: [300000000000000001]
                  owners: [100000000000000001]
                  members: [100000000000000002, 100000000000000003]
                  gitDirectory: %s
                """.formatted(
                        postgres.getHost(),
                        postgres.getFirstMappedPort(),
                        postgres.getDatabaseName(),
                        postgres.getUsername(),
                        postgres.getPassword(),
                        base.resolve("demo-git")));
        configuration = Configuration.create(base, Path.of("config.yml"));
        data = Data.create(new Threading(), configuration);
    }

    @BeforeEach
    void removeRepositories() {
        query("TRUNCATE repository, guild_settings, author CASCADE").single().delete();
    }

    protected static Data data() {
        return data;
    }

    protected static Configuration configuration() {
        return configuration;
    }

    /**
     * Inserts a repository without importing it.
     *
     * @param repo name of the repository on GitHub
     * @return id of the new repository
     */
    protected static int insertRepository(String repo) {
        return query("""
                        INSERT INTO repository(url, platform, name, repo)
                        VALUES ('https://github.com/krile/' || ? || '.git', 'github', 'krile', ?)
                        RETURNING id""")
                .single(call().bind(repo).bind(repo))
                .map(row -> row.getInt("id"))
                .first()
                .orElseThrow();
    }

    /**
     * Inserts a repository that lives on Krile with its update data, as Krile creates one, without meta.
     *
     * @param namespace namespace of the repository
     * @param name      name of the repository within the namespace
     * @return id of the new repository
     */
    protected static int insertKrileRepository(String namespace, String name) {
        int id = query("""
                        INSERT INTO repository(url, platform, name, repo, source)
                        VALUES ('https://krile.example/repositories/krile/' || ? || '/' || ?, 'krile', ?, ?, 'KRILE')
                        RETURNING id""")
                .single(call().bind(namespace).bind(name).bind(namespace).bind(name))
                .map(row -> row.getInt("id"))
                .first()
                .orElseThrow();
        query("""
                        INSERT INTO repository_data(repository_id, updated, checked, commit, branch)
                        VALUES (?, (now() AT TIME ZONE 'UTC'), (now() AT TIME ZONE 'UTC'), '', '')""").single(call().bind(id)).insert();
        return id;
    }
}
