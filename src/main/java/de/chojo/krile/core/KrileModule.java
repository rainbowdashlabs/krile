/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.core;

import com.google.inject.AbstractModule;
import com.google.inject.Provides;
import com.google.inject.Singleton;
import com.google.inject.multibindings.Multibinder;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.admin.AdminRoutes;
import de.chojo.krile.api.auth.AuthRoutes;
import de.chojo.krile.api.dev.DevRoutes;
import de.chojo.krile.api.krile.KrileRoutes;
import de.chojo.krile.api.krile.ProposalRoutes;
import de.chojo.krile.api.manage.ManageRoutes;
import de.chojo.krile.api.owner.OwnerRoutes;
import de.chojo.krile.api.owner.RefreshRoutes;
import de.chojo.krile.api.publicapi.BrowseRoutes;
import de.chojo.krile.api.publicapi.InstanceRoutes;
import de.chojo.krile.api.publicapi.PreviewRoutes;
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
import de.chojo.krile.service.RepoUpdateService;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.report.ReportService;
import de.chojo.krile.util.LanguageTexts;
import dev.goldmensch.fluava.Bundle;
import dev.goldmensch.fluava.Fluava;
import net.dv8tion.jda.api.sharding.ShardManager;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Binds the configuration, the threading setup, the data access classes, the services and the web API areas of Krile.
 * <p>
 * The database is set up before the injector exists, so the data access classes are bound as the instances
 * {@link Data} created.
 */
public class KrileModule extends AbstractModule {
    /**
     * The route areas of the web API, in the order they register. The API description is written from the same list.
     */
    public static final List<Class<? extends ApiRoutes>> ROUTES = List.of(
            RefreshRoutes.class,
            AuthRoutes.class,
            InstanceRoutes.class,
            BrowseRoutes.class,
            PreviewRoutes.class,
            ManageRoutes.class,
            OwnerRoutes.class,
            KrileRoutes.class,
            ProposalRoutes.class,
            AdminRoutes.class);

    /**
     * The route areas of an instance: {@link #ROUTES}, and in demo mode also the routes for local development.
     *
     * @param demo whether demo mode is on
     * @return the areas
     */
    public static List<Class<? extends ApiRoutes>> routes(boolean demo) {
        if (!demo) return ROUTES;
        return Stream.concat(ROUTES.stream(), Stream.of(DevRoutes.class)).toList();
    }

    private final Configuration configuration;
    private final Threading threading;
    private final Data data;

    public KrileModule(Configuration configuration, Threading threading, Data data) {
        this.configuration = configuration;
        this.threading = threading;
        this.data = data;
    }

    @Override
    protected void configure() {
        bind(Configuration.class).toInstance(configuration);
        bind(Threading.class).toInstance(threading);
        bind(Data.class).toInstance(data);
        bind(AuthorData.class).toInstance(data.authors());
        bind(CategoryData.class).toInstance(data.categories());
        bind(GuildData.class).toInstance(data.guilds());
        bind(RepositoryData.class).toInstance(data.repositories());
        bind(TagData.class).toInstance(data.tags());
        bind(SessionData.class).toInstance(data.sessions());
        bind(BrowseData.class).toInstance(data.browse());
        bind(ManageData.class).toInstance(data.manage());
        bind(OwnerData.class).toInstance(data.owners());
        bind(AdminData.class).toInstance(data.admin());
        Multibinder<ApiRoutes> routes = Multibinder.newSetBinder(binder(), ApiRoutes.class);
        routes(configuration.main().demo().enabled())
                .forEach(area -> routes.addBinding().to(area));
    }

    /**
     * Provides the repository update service. The injector is created in the production stage, so the service and
     * its schedule start together with the injector.
     *
     * @param repositoryData repository access
     * @param reports        reports status changes to the guilds of the repositories
     * @param tagCommands    registers the tag commands of the guilds again after an update
     * @return the update service
     */
    @Provides
    @Singleton
    public RepoUpdateService repoUpdateService(
            RepositoryData repositoryData, ReportService reports, TagCommandService tagCommands) {
        return RepoUpdateService.create(threading, configuration, repositoryData, reports, tagCommands);
    }

    /**
     * Provides the Fluent texts in {@code locale/<bundle>/<language>.ftl}, falling back to English.
     *
     * @return the Fluava instance
     */
    @Provides
    @Singleton
    public Fluava fluava() {
        return Fluava.builder().bundleRoot("locale").fallback(Locale.ENGLISH).build();
    }

    /**
     * Provides the default bundle, for texts needed outside JDA-Commands events.
     *
     * @param fluava the Fluava instance
     * @return the default bundle
     */
    @Provides
    @Singleton
    public Bundle texts(Fluava fluava) {
        return fluava.loadBundle("default");
    }

    /**
     * Provides the bot's texts by the language a web page asks for.
     *
     * @param texts the bot's texts
     * @return the texts by language
     */
    @Provides
    @Singleton
    public LanguageTexts languageTexts(Bundle texts) {
        return LanguageTexts.of(texts);
    }

    /**
     * Provides the shard manager of the started bot.
     *
     * @param bot the bot, started by {@link de.chojo.krile.Krile} before anything that needs the shard manager
     * @return the shard manager
     */
    @Provides
    public ShardManager shardManager(Bot bot) {
        return bot.shardManager();
    }
}
