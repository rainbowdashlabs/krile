/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.tagguild.GuildRepository;
import de.chojo.krile.tagimport.ImportStep;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RepositoryServiceTest extends DatabaseTest {
    private RepoUpdateService updates;
    private RepositoryService repositories;
    private TagCommandService tagCommands;

    @BeforeEach
    void setUp() {
        updates = mock(RepoUpdateService.class);
        tagCommands = mock(TagCommandService.class);
        repositories = new RepositoryService(data().repositories(), configuration(), updates, tagCommands);
    }

    private Repository checkedMinutesAgo(int minutes) {
        int id = insertRepository("a");
        query("""
                        INSERT INTO repository_data(repository_id, updated, checked, commit, branch)
                        VALUES (?, (now() AT TIME ZONE 'UTC'), (now() AT TIME ZONE 'UTC') - make_interval(mins => ?), 'abc', 'main')""").single(call().bind(id).bind(minutes)).insert();
        return data().repositories().byId(id).orElseThrow();
    }

    private static RefusalCode refusal(Runnable action) {
        return assertThrows(Refusal.class, action::run).code();
    }

    @Test
    void resolvesUrlsOfConfiguredPlatforms() {
        assertEquals(
                Identifier.of("GitHub", "krile", "tags"),
                repositories.identifierOfUrl("https://github.com/krile/tags.git"));
        assertEquals(
                RefusalCode.SOURCE_URL_INVALID,
                refusal(() -> repositories.identifierOfUrl("https://example.com/krile/tags")));
    }

    @Test
    void refusesMalformedIdentifiersAndUnknownPlatforms() {
        assertEquals(RefusalCode.IDENTIFIER_INVALID, refusal(() -> repositories.identifier("krile")));
        assertEquals(RefusalCode.SOURCE_UNKNOWN, refusal(() -> repositories.identifier("Elsewhere:krile/tags")));
        assertEquals(Identifier.of("GitHub", "krile", "tags"), repositories.identifier("github:krile/tags"));
    }

    @Test
    void schedulesAnUpdateAfterTheCooldown() {
        Repository repository = checkedMinutesAgo(10);

        repositories.requestUpdate(repository);

        verify(updates).schedule(repository);
    }

    @Test
    void refusesAnUpdateWithinTheCooldown() {
        Repository repository = checkedMinutesAgo(1);

        UpdateCooldown cooldown = assertThrows(UpdateCooldown.class, () -> repositories.requestUpdate(repository));

        assertEquals(configuration().main().repositories().minCheck(), cooldown.minutes());
        verify(updates, never()).schedule(repository);
    }

    @Test
    void removingARepositoryTheGuildNoLongerHasIsRefused() {
        GuildRepository repository = mock(GuildRepository.class);
        when(repository.unsubscribe()).thenReturn(false);

        assertEquals(
                RefusalCode.REPOSITORY_NOT_ADDED, refusal(() -> repositories.remove(mock(Guild.class), repository)));
        verify(tagCommands, never()).sync(any());
    }

    @Test
    void removingARepositoryUpdatesTheCommandsOfTheGuild() {
        GuildRepository repository = mock(GuildRepository.class);
        when(repository.unsubscribe()).thenReturn(true);
        Guild guild = mock(Guild.class);

        repositories.remove(guild, repository);

        verify(tagCommands).sync(guild);
    }

    @Test
    void addsAKnownRepositoryWithoutImportingItAgain() {
        int id = query("""
                        INSERT INTO repository(url, platform, name, repo)
                        VALUES ('https://github.com/krile/tags.git', 'github', 'krile', 'tags')
                        RETURNING id""").single().map(row -> row.getInt("id")).first().orElseThrow();
        Guild discordGuild = mock(Guild.class);
        when(discordGuild.getIdLong()).thenReturn(77L);
        TagGuild guild = new TagGuild(discordGuild, configuration(), data().categories(), data().authors());
        List<ImportStep> steps = new ArrayList<>();

        Repository added = repositories.add(guild, Identifier.of("GitHub", "krile", "tags"), steps::add);

        assertEquals(id, added.id());
        assertEquals(List.of(ImportStep.RESOLVING, ImportStep.ADDED), steps);
        assertEquals(
                List.of(id),
                guild.repositories().all().stream().map(Repository::id).toList());
    }

    @Test
    void importFailuresAreRefusedWithTheParserError() throws ImportException, ParsingException {
        RepositoryData failing = mock(RepositoryData.class);
        RepositoryService service = new RepositoryService(failing, configuration(), updates, tagCommands);
        Identifier identifier = Identifier.of("GitHub", "krile", "tags");
        TagGuild guild = mock(TagGuild.class);

        when(failing.getOrCreateByIdentifier(any(), any())).thenThrow(new ParsingException("line 3"));
        Refusal parsing = assertThrows(Refusal.class, () -> service.add(guild, identifier, step -> {}));
        assertEquals(RefusalCode.REPOSITORY_PARSING, parsing.code());
        assertEquals("line 3", parsing.detail().orElseThrow());

        doThrow(new ImportException("clone failed")).when(failing).getOrCreateByIdentifier(any(), any());
        Refusal importing = assertThrows(Refusal.class, () -> service.add(guild, identifier, step -> {}));
        assertEquals(RefusalCode.REPOSITORY_IMPORT, importing.code());
        assertTrue(importing.detail().isEmpty());
    }

    @Test
    void anUpdateMayBeRequestedOnceTheCooldownHasPassed() {
        int minutes = configuration().main().repositories().minCheck();
        Instant recent = Instant.now().minus(minutes / 2, ChronoUnit.MINUTES);

        assertEquals(recent.plus(minutes, ChronoUnit.MINUTES), repositories.nextUpdate(recent));
        assertNull(repositories.nextUpdate(Instant.now().minus(minutes + 1, ChronoUnit.MINUTES)));
        assertNull(repositories.nextUpdate(null));
    }

    private TagGuild guild() {
        return guild(mock(Guild.class));
    }

    private TagGuild guild(Guild discordGuild) {
        when(discordGuild.getIdLong()).thenReturn(77L);
        return new TagGuild(discordGuild, configuration(), data().categories(), data().authors());
    }

    private static int privateKrileRepository(long owner) {
        int id = insertKrileRepository("krile", "secret");
        query("INSERT INTO repository_meta(repository_id, visibility) VALUES (?, 'PRIVATE')")
                .single(call().bind(id))
                .insert();
        query("INSERT INTO repository_owner(repository_id, user_id) VALUES (?, ?)")
                .single(call().bind(id).bind(owner))
                .insert();
        return id;
    }

    private static Guild withMember(long userId, boolean administrator) {
        Guild guild = mock(Guild.class, RETURNS_DEEP_STUBS);
        Member member = mock(Member.class);
        when(member.hasPermission(Permission.ADMINISTRATOR)).thenReturn(administrator);
        when(guild.retrieveMemberById(userId).complete()).thenReturn(member);
        return guild;
    }

    @Test
    void aPrivateRepositoryJoinsAGuildAnOwnerAdministrates() {
        int id = privateKrileRepository(5L);
        TagGuild guild = guild(withMember(5L, true));

        Repository added = repositories.add(guild, repositories.identifier("krile:krile/secret"), step -> {});

        assertEquals(id, added.id());
        assertEquals(1, guild.repositories().all().size());
    }

    @Test
    void aKnownPrivateGitRepositoryIsUnknownToOtherGuilds() {
        int id = insertRepository("secret");
        query("INSERT INTO repository_meta(repository_id, visibility) VALUES (?, 'PRIVATE')")
                .single(call().bind(id))
                .insert();
        query("INSERT INTO repository_owner(repository_id, user_id) VALUES (?, 5)")
                .single(call().bind(id))
                .insert();
        TagGuild guild = guild(withMember(5L, false));

        assertEquals(
                RefusalCode.NOT_FOUND,
                refusal(() -> repositories.add(guild, Identifier.of("GitHub", "krile", "secret"), step -> {})));
        assertTrue(guild.repositories().all().isEmpty());
    }

    @Test
    void aPrivateRepositoryIsUnknownToOtherGuilds() {
        privateKrileRepository(5L);
        TagGuild guild = guild(withMember(5L, false));

        assertEquals(
                RefusalCode.NOT_FOUND,
                refusal(() -> repositories.add(guild, repositories.identifier("krile:krile/secret"), step -> {})));
        assertTrue(guild.repositories().all().isEmpty());
    }

    @Test
    void addsARepositoryOnKrileByItsIdentifierWithoutCloning() {
        int id = insertKrileRepository("krile", "docs");
        TagGuild guild = guild();
        List<ImportStep> steps = new ArrayList<>();

        Repository added = repositories.add(guild, repositories.identifier("krile:krile/docs"), steps::add);

        assertEquals(id, added.id());
        assertEquals(Source.KRILE, added.source());
        assertEquals(List.of(ImportStep.RESOLVING, ImportStep.ADDED), steps);
        assertEquals(
                List.of(id),
                guild.repositories().all().stream().map(Repository::id).toList());
    }

    @Test
    void anUnknownRepositoryOnKrileIsRefusedAsUnknown() {
        TagGuild guild = guild();

        assertEquals(
                RefusalCode.NOT_FOUND,
                refusal(() -> repositories.add(guild, repositories.identifier("krile:krile/missing"), step -> {})));
        assertTrue(guild.repositories().all().isEmpty());
    }

    @Test
    void resolvesTheWebAddressOfARepositoryOnKrile() {
        insertKrileRepository("krile", "docs");

        assertEquals(
                "krile:krile/docs",
                repositories
                        .identifierOfUrl("https://krile.example/repositories/krile/krile/docs")
                        .toString());
        assertEquals(
                "krile:krile/docs",
                repositories
                        .identifierOfUrl("https://krile.example/repositories/krile/krile/docs/")
                        .toString());
    }

    @Test
    void anUnknownAddressOfTheWebInterfaceIsRefusedAsUnknown() {
        assertEquals(
                RefusalCode.NOT_FOUND,
                refusal(() -> repositories.identifierOfUrl("https://krile.example/repositories/krile/krile/none")));
        assertEquals(
                RefusalCode.SOURCE_URL_INVALID,
                refusal(() -> repositories.identifierOfUrl("https://elsewhere.example/repositories/krile/krile/none")));
    }

    @Test
    void aRepositoryOnKrileIsAlwaysCurrent() {
        Repository repository = data().repositories()
                .byId(insertKrileRepository("krile", "docs"))
                .orElseThrow();

        assertEquals(RefusalCode.REPOSITORY_CURRENT, refusal(() -> repositories.requestUpdate(repository)));
        assertEquals(RefusalCode.REPOSITORY_CURRENT, refusal(() -> repositories.forceUpdate(repository)));
        verify(updates, never()).schedule(any());
    }
}
