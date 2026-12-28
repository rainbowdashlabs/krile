/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.demo;

import de.chojo.krile.configuration.elements.Demo;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.ProposalData;
import de.chojo.krile.data.access.TagRevisionData;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.service.GuildSettingsService;
import de.chojo.krile.service.RepoUpdateService;
import de.chojo.krile.service.RepositoryService;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.krile.KrileRepositoryService;
import de.chojo.krile.service.krile.KrileTagService;
import de.chojo.krile.service.krile.ProposalService;
import de.chojo.krile.service.report.ReportService;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.requests.restaction.CacheRestAction;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.Set;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoServiceTest extends DatabaseTest {
    private static final long SERVER = 300000000000000001L;
    private static final long CHANNEL = 300000000000000002L;

    private RepoUpdateService updates;
    private Member member;
    private TagCommandService tagCommands;
    private KrileTagService tags;
    private ProposalService proposals;
    private DemoService demo;

    @BeforeEach
    void setUp() {
        Guild guild = mock(Guild.class, RETURNS_DEEP_STUBS);
        when(guild.getIdLong()).thenReturn(SERVER);
        when(guild.getName()).thenReturn("Demo server");
        member = mock(Member.class);
        when(member.hasPermission(Permission.ADMINISTRATOR)).thenReturn(true);
        @SuppressWarnings("unchecked")
        CacheRestAction<Member> lookup = mock(CacheRestAction.class);
        when(lookup.complete()).thenReturn(member);
        when(guild.retrieveMemberById(anyLong())).thenReturn(lookup);
        TextChannel channel = mock(TextChannel.class, RETURNS_DEEP_STUBS);
        when(channel.getIdLong()).thenReturn(CHANNEL);
        when(channel.canTalk()).thenReturn(true);
        when(channel.getGuild()).thenReturn(guild);
        when(guild.getSelfMember().hasPermission(channel, Permission.MESSAGE_EMBED_LINKS))
                .thenReturn(true);
        when(guild.getSystemChannel()).thenReturn(channel);
        ShardManager shardManager = mock(ShardManager.class, RETURNS_DEEP_STUBS);
        when(shardManager.getGuildById(SERVER)).thenReturn(guild);

        updates = mock(RepoUpdateService.class);
        tagCommands = mock(TagCommandService.class);
        tags = new KrileTagService(new TagRevisionData(), data().authors(), tagCommands);
        proposals = new ProposalService(new ProposalData(), tags, mock(ReportService.class), configuration());
        demo = new DemoService(
                configuration(),
                () -> shardManager,
                data().guilds(),
                data().repositories(),
                new RepositoryService(data().repositories(), configuration(), updates, tagCommands),
                updates,
                new KrileRepositoryService(configuration(), data().repositories()),
                tags,
                proposals,
                new GuildSettingsService(data().guilds()),
                tagCommands);
    }

    private static Repository repository(String platform, String owner, String repo) {
        return data().repositories()
                .byIdentifier(Identifier.of(platform, owner, repo))
                .orElseThrow();
    }

    @Test
    void importsTheFixtureRepositoriesWithTheirTags() throws Exception {
        demo.seed();

        assertEquals(
                Set.of("welcome", "install", "faq", "rules", "links"),
                repository(Demo.PLATFORM, "krile-demo", "basics").tags().ids().keySet());
        assertEquals(
                Set.of("setup", "troubleshooting"),
                repository(Demo.PLATFORM, "krile-demo", "docs").tags().ids().keySet());
        assertEquals(
                Set.of("still-fine"),
                repository(Demo.PLATFORM, "krile-demo", "broken").tags().ids().keySet());
    }

    @Test
    void fillsTheRepositoriesOnKrile() throws Exception {
        demo.seed();

        Repository listed = repository(Source.KRILE_PLATFORM, "demo", "listed");
        assertEquals(Set.of("greeting", "notice", "card"), listed.tags().ids().keySet());
        assertTrue(tags.revisions(listed, "greeting").size() >= 4);
        assertEquals(1, proposals.ofRepository(listed, false).size());
        assertEquals(3, proposals.ofRepository(listed, true).size());
        assertEquals(
                1,
                proposals
                        .ofRepository(repository(Source.KRILE_PLATFORM, "demo", "unlisted"), false)
                        .size());
        repository(Source.KRILE_PLATFORM, "demo", "private");
    }

    @Test
    void setsUpTheDemoServer() throws Exception {
        demo.seed();

        int linked = query("SELECT count(*) AS count FROM guild_repository WHERE guild_id = ?")
                .single(call().bind(SERVER))
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
        assertEquals(6, linked);
        assertEquals(CHANNEL, data().guilds().reportChannel(SERVER).orElseThrow());
        int views = query("SELECT coalesce(sum(views), 0) AS views FROM tag_stat WHERE guild_id = ?")
                .single(call().bind(SERVER))
                .map(row -> row.getInt("views"))
                .first()
                .orElseThrow();
        assertTrue(views > 0);
    }

    @Test
    void skipsThePrivateRepositoryWhereNoOwnerIsAnAdministrator() throws Exception {
        when(member.hasPermission(Permission.ADMINISTRATOR)).thenReturn(false);

        demo.seed();

        int linked = query("SELECT count(*) AS count FROM guild_repository WHERE guild_id = ?")
                .single(call().bind(SERVER))
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
        assertEquals(5, linked);
        int hidden = repository(Source.KRILE_PLATFORM, "demo", "private").id();
        int views = query("""
                        SELECT count(*) AS count FROM tag_stat s JOIN tag t ON t.id = s.tag_id
                        WHERE t.repository_id = ?""")
                .single(call().bind(hidden))
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
        assertEquals(0, views);
    }

    @Test
    void registersTheTagCommandsOfTheOldDataAgain() throws Exception {
        demo.seed();
        query("""
                        INSERT INTO guild_tag_command(guild_id, tag_id, name)
                        SELECT ?, id, 'old' FROM tag LIMIT 1""").single(call().bind(SERVER)).insert();

        demo.seed();

        verify(tagCommands).sync(argThat(guild -> guild.getIdLong() == SERVER));
    }

    @Test
    void keepsTheMigrationState() throws Exception {
        demo.seed();

        int versions = query("SELECT count(*) AS count FROM krile_version")
                .single()
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
        assertTrue(versions > 0);
    }

    @Test
    void leavesARepositoryWhoseUpdateFails() throws Exception {
        demo.seed();

        Repository broken = repository(Demo.PLATFORM, "krile-demo", "broken");
        verify(updates).schedule(argThat(repository -> repository.id() == broken.id()));
        try (var raw = RawRepository.remote(configuration(), broken.identifier())) {
            assertThrows(ParsingException.class, () -> broken.update(raw));
        }
    }

    private static int firstRepositoryId() {
        return query("SELECT min(id) AS id FROM repository")
                .single()
                .map(row -> row.getInt("id"))
                .first()
                .orElseThrow();
    }

    @Test
    void seedsWhenNoSeedExists() throws Exception {
        Files.deleteIfExists(configuration().main().demo().seedFingerprint());

        demo.seedIfNeeded();

        assertTrue(Files.isRegularFile(configuration().main().demo().seedFingerprint()));
        repository(Demo.PLATFORM, "krile-demo", "basics");
    }

    @Test
    void keepsTheSeedWhenNothingChanged() throws Exception {
        demo.seed();
        int before = firstRepositoryId();

        demo.seedIfNeeded();

        assertEquals(before, firstRepositoryId());
    }

    @Test
    void seedsAgainWhenTheMigrationsChanged() throws Exception {
        demo.seed();
        int before = firstRepositoryId();
        Files.writeString(configuration().main().demo().seedFingerprint(), "older migrations");

        demo.seedIfNeeded();

        assertNotEquals(before, firstRepositoryId());
    }

    @Test
    void seedsAgainWhenTheDataIsGone() throws Exception {
        demo.seed();
        query("TRUNCATE repository CASCADE").single().delete();

        demo.seedIfNeeded();

        repository(Demo.PLATFORM, "krile-demo", "basics");
    }

    @Test
    void seedsAgainAfterASeedThatFailedHalfway() throws Exception {
        demo.seed();
        doThrow(new IllegalStateException("Discord is gone"))
                .when(tagCommands)
                .sync(argThat(guild -> guild.getIdLong() == SERVER));
        query("""
                        INSERT INTO guild_tag_command(guild_id, tag_id, name)
                        SELECT ?, id, 'old' FROM tag LIMIT 1""").single(call().bind(SERVER)).insert();
        assertThrows(IllegalStateException.class, demo::seed);
        int before = firstRepositoryId();
        reset(tagCommands);

        demo.seedIfNeeded();

        assertNotEquals(before, firstRepositoryId());
    }

    @Test
    void seedingTwiceKeepsOneSeed() throws Exception {
        demo.seed();
        demo.seed();

        int repositories = query("SELECT count(*) AS count FROM repository")
                .single()
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
        assertEquals(6, repositories);
    }
}
