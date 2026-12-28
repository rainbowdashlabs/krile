/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.demo;

import com.google.inject.Inject;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.Demo;
import de.chojo.krile.core.Data;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.ProposalData.ProposalKind;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.service.GuildSettingsService;
import de.chojo.krile.service.InvalidFields;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RepoUpdateService;
import de.chojo.krile.service.RepositoryService;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.krile.KrileRepositoryService;
import de.chojo.krile.service.krile.KrileRepositorySettings;
import de.chojo.krile.service.krile.KrileTagInput;
import de.chojo.krile.service.krile.KrileTagService;
import de.chojo.krile.service.krile.KrileTagService.Editor;
import de.chojo.krile.service.krile.NewKrileRepository;
import de.chojo.krile.service.krile.ProposalInput;
import de.chojo.krile.service.krile.ProposalService;
import de.chojo.krile.service.report.ReportService;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.slf4j.LoggerFactory.getLogger;

/**
 * Fills the database with demo data for local development: repositories built from the fixtures, repositories on
 * Krile with revisions and proposals, the demo servers' repository lists, a report channel and tag views.
 *
 * <p>Everything goes through the services the bot and the web interface use, so their checks and side effects run
 * as in operation. The seed links its data to the demo servers and accounts of the {@link Demo} settings, which are
 * real Discord servers and users.
 */
@Singleton
public class DemoService {
    private static final Logger log = getLogger(DemoService.class);
    private static final String NAMESPACE = "demo";
    private static final List<String> KEPT_TABLES = List.of(Data.VERSION_TABLE, "web_session");

    private final Configuration configuration;
    private final Provider<ShardManager> shardManager;
    private final GuildData guilds;
    private final RepositoryData repositoryData;
    private final RepositoryService repositories;
    private final RepoUpdateService updates;
    private final KrileRepositoryService krileRepositories;
    private final KrileTagService krileTags;
    private final ProposalService proposals;
    private final GuildSettingsService guildSettings;
    private final TagCommandService tagCommands;

    @Inject
    public DemoService(
            Configuration configuration,
            Provider<ShardManager> shardManager,
            GuildData guilds,
            RepositoryData repositoryData,
            RepositoryService repositories,
            RepoUpdateService updates,
            KrileRepositoryService krileRepositories,
            KrileTagService krileTags,
            ProposalService proposals,
            GuildSettingsService guildSettings,
            TagCommandService tagCommands) {
        this.configuration = configuration;
        this.shardManager = shardManager;
        this.guilds = guilds;
        this.repositoryData = repositoryData;
        this.repositories = repositories;
        this.updates = updates;
        this.krileRepositories = krileRepositories;
        this.krileTags = krileTags;
        this.proposals = proposals;
        this.guildSettings = guildSettings;
        this.tagCommands = tagCommands;
    }

    /**
     * Seeds when the migrations or fixtures changed since the last seed, or when the database holds no seed yet, and
     * keeps the data otherwise.
     *
     * @throws IOException if the fingerprint or the fixture repositories cannot be read or written
     */
    public synchronized void seedIfNeeded() throws IOException {
        Demo demo = demo();
        String fingerprint = SeedFingerprint.of(demo.migrations(), demo.fixtures());
        Path stored = demo.seedFingerprint();
        boolean current =
                Files.isRegularFile(stored) && Files.readString(stored).equals(fingerprint);
        if (current && hasSeed()) {
            log.info("Demo mode: keeping the seeded data, the migrations and fixtures did not change");
            return;
        }
        seed();
    }

    /**
     * Deletes all data in the schema, except the migration state and the login sessions, and seeds it again. The tag
     * commands of servers that had some before are registered again afterwards, so Discord drops the removed ones. The
     * fingerprint of the last seed is removed first and written only once the seed is complete, so a seed that fails
     * halfway is made again on the next start. Seeds run one at a time.
     *
     * @throws IOException if the fixture repositories cannot be built
     */
    public synchronized void seed() throws IOException {
        Demo demo = demo();
        String fingerprint = SeedFingerprint.of(demo.migrations(), demo.fixtures());
        Files.deleteIfExists(demo.seedFingerprint());
        log.warn("Demo mode: deleting all data in the schema and seeding it again");
        List<Long> commandGuilds = guilds.tagCommandGuilds();
        wipe();
        List<Long> owners = demo.owners(configuration.main().baseSettings());
        List<Guild> servers = servers();
        Long reportGuild = servers.isEmpty() ? null : servers.getFirst().getIdLong();
        List<FixtureRepositories.Fixture> fixtures = FixtureRepositories.build(
                demo.fixtures(), demo.gitDirectory(), new Placeholders(owners, demo.members(), reportGuild));

        List<Identifier> identifiers = new ArrayList<>();
        fixtures.forEach(fixture -> identifiers.add(Identifier.of(Demo.PLATFORM, fixture.owner(), fixture.repo())));
        if (owners.isEmpty()) {
            log.warn("Demo mode: no owners and no bot owner are set, so no repositories on Krile are seeded");
        } else {
            try {
                identifiers.addAll(seedKrileRepositories(owners, demo.members(), reportGuild));
            } catch (InvalidFields e) {
                throw new IllegalStateException("The demo data on Krile breaks the rules of " + e.fields(), e);
            }
        }

        if (servers.isEmpty()) {
            log.warn("Demo mode: no demo server is set or the bot is not on it, so no server gets the repositories");
        }
        for (Guild server : servers) seedServer(server, identifiers);

        for (FixtureRepositories.Fixture fixture : fixtures) {
            if (!fixture.hasHeldBack()) continue;
            fixture.commitHeldBack();
            repositoryOf(Identifier.of(Demo.PLATFORM, fixture.owner(), fixture.repo()))
                    .ifPresent(updates::schedule);
        }
        syncTagCommands(commandGuilds);
        Files.createDirectories(demo.gitDirectory());
        Files.writeString(demo.seedFingerprint(), fingerprint);
        log.info("Demo mode: seeded {} repositories into {} servers", identifiers.size(), servers.size());
    }

    private static boolean hasSeed() {
        return query("SELECT EXISTS(SELECT 1 FROM repository WHERE platform = ?) AS seeded")
                .single(call().bind(Demo.PLATFORM.toLowerCase(Locale.ROOT)))
                .map(row -> row.getBoolean("seeded"))
                .first()
                .orElse(false);
    }

    private Demo demo() {
        Demo demo = configuration.main().demo();
        if (!demo.enabled()) throw new IllegalStateException("Seeding needs demo mode");
        demo.requireTestMode(configuration.main().baseSettings());
        return demo;
    }

    private static void wipe() {
        List<String> tables = query("""
                        SELECT tablename FROM pg_tables
                        WHERE schemaname = current_schema()""").single().map(row -> row.getString("tablename")).all().stream()
                .filter(table -> !KEPT_TABLES.contains(table))
                .map(table -> '"' + table.replace("\"", "\"\"") + '"')
                .toList();
        if (tables.isEmpty()) return;
        query("TRUNCATE %s CASCADE".formatted(String.join(", ", tables)))
                .single()
                .delete();
    }

    private List<Guild> servers() {
        List<Guild> servers = new ArrayList<>();
        for (long id : demo().guilds(configuration.main().baseSettings())) {
            Guild guild = shardManager.get().getGuildById(id);
            if (guild == null) {
                log.warn("Demo mode: the bot is not on the demo server {}", id);
            } else {
                servers.add(guild);
            }
        }
        return servers;
    }

    private void seedServer(Guild server, List<Identifier> identifiers) {
        TagGuild guild = guilds.guild(server);
        List<Repository> added = new ArrayList<>();
        for (Identifier identifier : identifiers) {
            try {
                added.add(repositories.add(guild, identifier, step -> {}));
            } catch (Refusal e) {
                log.warn("Demo mode: {} cannot be added to {}: {}", identifier, server.getName(), e.code());
            }
        }
        reportChannel(server).ifPresent(guildSettings::reportChannel);
        int index = 0;
        for (Repository repository : added) {
            for (Tag tag : repository.tags().all()) {
                int views = 1 + (index++ * 7) % 17;
                for (int view = 0; view < views; view++) guild.tags().used(tag);
            }
        }
    }

    private void syncTagCommands(List<Long> commandGuilds) {
        for (long id : commandGuilds) {
            Guild guild = shardManager.get().getGuildById(id);
            if (guild != null) tagCommands.sync(guild);
        }
    }

    private static Optional<GuildMessageChannel> reportChannel(Guild server) {
        return Stream.concat(Stream.ofNullable(server.getSystemChannel()), server.getTextChannels().stream())
                .<GuildMessageChannel>map(channel -> channel)
                .filter(ReportService::canPost)
                .findFirst();
    }

    private Optional<Repository> repositoryOf(Identifier identifier) {
        return repositoryData.byIdentifier(identifier);
    }

    private List<Identifier> seedKrileRepositories(List<Long> owners, List<Long> members, @Nullable Long reportGuild) {
        long creator = owners.getFirst();
        List<String> furtherOwners = Stream.concat(
                        owners.stream().skip(1), members.stream().limit(1))
                .map(String::valueOf)
                .toList();
        String guild = reportGuild == null ? null : reportGuild.toString();
        Repository listed = krileRepository(creator, "listed", "Demo Listed", Visibility.PUBLIC, guild, furtherOwners);
        Repository unlisted =
                krileRepository(creator, "unlisted", "Demo Unlisted", Visibility.UNLISTED, guild, List.of());
        Repository hidden = krileRepository(creator, "private", "Demo Private", Visibility.PRIVATE, guild, List.of());

        Editor owner = editor(creator);
        for (Repository repository : List.of(listed, unlisted, hidden)) seedKrileTags(repository, owner);

        List<Long> authors = members.isEmpty() ? owners : members;
        seedProposals(
                listed, unlisted, editor(authors.getFirst()), editor(authors.get(authors.size() > 1 ? 1 : 0)), creator);
        return Stream.of(listed, unlisted, hidden).map(Repository::identifier).toList();
    }

    private Repository krileRepository(
            long creator,
            String name,
            String title,
            Visibility visibility,
            @Nullable String guild,
            List<String> owners) {
        return krileRepositories.create(
                creator,
                new NewKrileRepository(
                        NAMESPACE,
                        name,
                        new KrileRepositorySettings(
                                title,
                                "A repository on Krile seeded for the demo, %s."
                                        .formatted(visibility.name().toLowerCase()),
                                visibility,
                                "en",
                                guild,
                                null,
                                List.of("demo"),
                                owners)));
    }

    private void seedKrileTags(Repository repository, Editor owner) {
        krileTags.create(repository, owner, text("greeting", "Hello there.", List.of()));
        revise(repository, owner, text("greeting", "Hello there, welcome.", List.of()));
        revise(repository, owner, text("greeting", "Hello there, welcome to the **demo**.", List.of()));
        krileTags.create(repository, owner, embed());
        krileTags.create(repository, owner, components());
        revise(repository, owner, text("greeting", "Hello there, welcome to the **demo**.", List.of("notice", "card")));
    }

    private void revise(Repository repository, Editor owner, KrileTagInput tag) {
        int revision = krileTags.get(repository, tag.id()).revision();
        krileTags.update(repository, owner, tag.id(), revision, tag);
    }

    private void seedProposals(Repository listed, Repository unlisted, Editor first, Editor second, long reviewer) {
        int open = proposals
                .propose(listed, first, create(text("tips", "A tip a day.", List.of()), "A new tag with tips."))
                .id();
        log.debug("Demo mode: open proposal {}", open);
        int greeting = krileTags.get(listed, "greeting").revision();
        int accepted = proposals
                .propose(
                        listed,
                        second,
                        new ProposalInput(
                                ProposalKind.UPDATE,
                                "greeting",
                                greeting,
                                text("greeting", "Hello there, welcome to the **demo**. Have fun!", List.of("notice")),
                                "A friendlier greeting."))
                .id();
        proposals.accept(listed, accepted, reviewer, greeting, this::editor);
        int declined = proposals
                .propose(listed, first, create(text("spam", "Buy now!", List.of()), "Please add this."))
                .id();
        proposals.reject(listed, declined, reviewer, "This does not fit the repository.");
        int unlistedGreeting = krileTags.get(unlisted, "greeting").revision();
        proposals.propose(
                unlisted,
                second,
                new ProposalInput(
                        ProposalKind.UPDATE,
                        "greeting",
                        unlistedGreeting,
                        text("greeting", "Hi!", List.of()),
                        "Shorter is better."));
    }

    private static ProposalInput create(KrileTagInput tag, String message) {
        return new ProposalInput(ProposalKind.CREATE, null, null, tag, message);
    }

    private static KrileTagInput text(String id, String content, List<String> related) {
        return new KrileTagInput(id, id, List.of(), List.of("demo"), TagType.TEXT, null, true, related, content);
    }

    private static KrileTagInput embed() {
        return new KrileTagInput(
                "notice", "notice", List.of("news"), List.of("demo"), TagType.EMBED, null, null, List.of(), """
                {"embeds": [{"title": "Notice", "description": "An embed tag on Krile.", "color": 5793266}]}""");
    }

    private static KrileTagInput components() {
        return new KrileTagInput(
                "card", "card", List.of(), List.of("demo"), TagType.COMPONENTS, null, null, List.of(), """
                [{"type": 17, "accent_color": 16065893, "components": [
                    {"type": 10, "content": "## A card\\nA components tag on Krile."}]}]""");
    }

    private Editor editor(long userId) {
        String name = null;
        try {
            User user = shardManager.get().retrieveUserById(userId).complete();
            if (user != null) name = user.getName();
        } catch (RuntimeException e) {
            log.debug("Demo mode: no name for user {}", userId, e);
        }
        return new Editor(userId, name == null ? "Member " + userId : name);
    }
}
