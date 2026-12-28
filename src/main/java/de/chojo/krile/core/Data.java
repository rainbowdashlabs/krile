/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.core;

import com.zaxxer.hikari.HikariDataSource;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.access.AdminData;
import de.chojo.krile.data.access.AuthorData;
import de.chojo.krile.data.access.BrowseData;
import de.chojo.krile.data.access.CategoryData;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.ManageData;
import de.chojo.krile.data.access.OwnerData;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.access.SessionData;
import de.chojo.krile.data.access.TagData;
import de.chojo.logutil.marker.LogNotify;
import de.chojo.sadu.datasource.DataSourceCreator;
import de.chojo.sadu.mapper.RowMapperRegistry;
import de.chojo.sadu.postgresql.databases.PostgreSql;
import de.chojo.sadu.postgresql.mapper.PostgresqlMapper;
import de.chojo.sadu.queries.api.configuration.QueryConfiguration;
import de.chojo.sadu.updater.QueryReplacement;
import de.chojo.sadu.updater.SqlUpdater;
import org.slf4j.Logger;

import java.io.IOException;
import java.sql.SQLException;

import static org.slf4j.LoggerFactory.getLogger;

public class Data {
    /**
     * The table that records which migrations ran.
     */
    public static final String VERSION_TABLE = "krile_version";

    private static final Logger log = getLogger(Data.class);
    private final Threading threading;
    private final Configuration configuration;
    private HikariDataSource dataSource;
    private GuildData guilds;
    private AuthorData authors;
    private CategoryData categories;
    private RepositoryData repositoryData;
    private TagData tagData;
    private SessionData sessions;
    private BrowseData browse;
    private ManageData manage;
    private OwnerData owners;
    private AdminData admin;

    private Data(Threading threading, Configuration configuration) {
        this.threading = threading;
        this.configuration = configuration;
    }

    public static Data create(Threading threading, Configuration configuration)
            throws SQLException, IOException, InterruptedException {
        var data = new Data(threading, configuration);
        data.init();
        return data;
    }

    public void init() throws SQLException, IOException, InterruptedException {
        initConnection();
        configure();
        updateDatabase();
        initDao();
    }

    public void initConnection() {
        try {
            dataSource = getConnectionPool();
        } catch (Exception e) {
            log.error("Could not connect to database. Retrying in 10.");
            try {
                Thread.sleep(1000 * 10);
            } catch (InterruptedException ignore) {
            }
            initConnection();
        }
    }

    public void shutDown() {
        dataSource.close();
    }

    public HikariDataSource dataSource() {
        return dataSource;
    }

    public GuildData guilds() {
        return guilds;
    }

    public AuthorData authors() {
        return authors;
    }

    public CategoryData categories() {
        return categories;
    }

    public RepositoryData repositories() {
        return repositoryData;
    }

    public TagData tags() {
        return tagData;
    }

    public SessionData sessions() {
        return sessions;
    }

    public BrowseData browse() {
        return browse;
    }

    /**
     * The data the web interface manages for one guild.
     *
     * @return the data access
     */
    public ManageData manage() {
        return manage;
    }

    /**
     * The repositories the web interface lists for their owners.
     *
     * @return the owner data
     */
    public OwnerData owners() {
        return owners;
    }

    /**
     * Every repository of the instance and its totals, for the bot owners.
     *
     * @return the admin data
     */
    public AdminData admin() {
        return admin;
    }

    private void updateDatabase() throws IOException, SQLException {
        var schema = configuration.main().database().schema();
        SqlUpdater.builder(dataSource, PostgreSql.get())
                .setReplacements(new QueryReplacement("krile", schema))
                .setVersionTable(schema + "." + VERSION_TABLE)
                .setSchemas(schema)
                .execute();
    }

    private void configure() {
        log.info("Configuring QueryBuilder");
        var logger = getLogger("DbLogger");
        RowMapperRegistry rowMapperRegistry = new RowMapperRegistry();
        rowMapperRegistry.register(PostgresqlMapper.getDefaultMapper());
        QueryConfiguration.setDefault(QueryConfiguration.builder(dataSource)
                .setExceptionHandler(
                        err -> logger.error(LogNotify.NOTIFY_ADMIN, "An error occurred during a database request", err))
                .setRowMapperRegistry(rowMapperRegistry)
                .build());
    }

    private void initDao() {
        log.info("Creating DAOs");
        authors = new AuthorData();
        categories = new CategoryData();
        guilds = new GuildData(configuration, authors, categories);
        repositoryData = new RepositoryData(configuration, categories, authors);
        tagData = new TagData(repositoryData, categories, authors);
        sessions = new SessionData();
        browse = new BrowseData();
        manage = new ManageData();
        owners = new OwnerData();
        admin = new AdminData();
    }

    private HikariDataSource getConnectionPool() {
        log.info("Creating connection pool.");
        var data = configuration.main().database();
        return DataSourceCreator.create(PostgreSql.get())
                .configure(config -> config.host(data.host())
                        .port(data.port())
                        .user(data.user())
                        .password(data.password())
                        .database(data.database()))
                .create()
                .withMaximumPoolSize(data.poolSize())
                .withThreadFactory(Threading.createThreadFactory(threading.hikariGroup()))
                .forSchema(data.schema())
                .build();
    }
}
