/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.commands.tagcommand.TagCommand;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import io.github.kaktushose.jdac.JDACommands;
import io.github.kaktushose.jdac.definitions.interactions.CommandRegistry;
import io.github.kaktushose.jdac.definitions.interactions.CommandSession;
import io.github.kaktushose.jdac.definitions.interactions.InteractionRegistry;
import io.github.kaktushose.jdac.definitions.interactions.command.CommandSpec;
import io.github.kaktushose.jdac.definitions.interactions.command.CommandTarget;
import io.github.kaktushose.jdac.exceptions.ConfigurationException;
import io.github.kaktushose.jdac.exceptions.InvalidDeclarationException;
import io.github.kaktushose.jdac.internal.register.CommandRegistryImpl;
import io.github.kaktushose.jdac.internal.register.CommandSessionImpl;
import io.github.kaktushose.jdac.property.JDACProperty;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TagCommandServiceTest extends DatabaseTest {
    private static final RawAuthor AUTHOR = new RawAuthor("Krile", "krile@example.com");

    private static Guild guild(long id) {
        Guild guild = mock(Guild.class);
        when(guild.getIdLong()).thenReturn(id);
        when(guild.getId()).thenReturn(String.valueOf(id));
        return guild;
    }

    private static Repository repository(String name, String tag) throws ImportException, ParsingException {
        Repository repository =
                data().repositories().byId(insertRepository(name)).orElseThrow();
        RawTagMeta meta = new RawTagMeta(tag, tag, List.of(), List.of(), null, TagType.TEXT, true, List.of());
        FileEvent event = new FileEvent(Instant.now(), AUTHOR);
        RawTag raw =
                new RawTag(meta, new FileMeta(tag + ".md", List.of(AUTHOR), event, event), "First line\n\nSecond line");
        RawRepository imported = mock(RawRepository.class);
        when(imported.tags()).thenReturn(List.of(raw));
        repository.tags().update(imported);
        return repository;
    }

    private static TagGuild using(Guild guild, Repository repository, String command, String tag) {
        TagGuild tagGuild = data().guilds().guild(guild);
        tagGuild.repositories().add(repository);
        tagGuild.commands().add(repository.tags().byTagId(tag).orElseThrow(), command);
        return tagGuild;
    }

    private static final CommandTarget TARGET = CommandTarget.of(TagCommand.class, TagCommand.METHOD);

    private static CommandSession session(JDACommands jdaCommands) {
        CommandRegistry registry = mock(CommandRegistryImpl.class);
        CommandSession session = mock(CommandSessionImpl.class);
        when(jdaCommands.commands()).thenReturn(registry);
        when(registry.session()).thenReturn(session);
        return session;
    }

    private static TagCommandService started(JDACommands jdaCommands, Guild... guilds) {
        ShardManager shardManager = mock(ShardManager.class);
        for (Guild guild : guilds)
            when(shardManager.getGuildById(guild.getIdLong())).thenReturn(guild);
        TagCommandService service = new TagCommandService(data().guilds(), configuration());
        service.start(jdaCommands, shardManager);
        return service;
    }

    @Test
    void syncRegistersTheStoredCommandsAndUpdatesTheGuild() throws ImportException, ParsingException {
        Guild guild = guild(30L);
        TagGuild tagGuild = using(guild, repository("service", "install"), "install", "install");
        JDACommands jdaCommands = mock(JDACommands.class);
        CommandSession session = session(jdaCommands);
        TagCommandService service = started(jdaCommands, guild);

        verify(session).register(Set.of(30L), new CommandSpec("install", "First line", TARGET));
        verify(session).close();

        tagGuild.commands().remove("install");
        service.sync(guild);

        verify(session).unregister(30L, "install");
        verify(session, times(2)).close();
    }

    @Test
    void commandsOfAGroupAreRegisteredTogether() throws ImportException, ParsingException {
        Repository repository = repository("grouped", "install");
        Guild guild = guild(36L);
        TagGuild tagGuild = using(guild, repository, "docs install", "install");
        tagGuild.commands().add(repository.tags().byTagId("install").orElseThrow(), "docs setup");
        JDACommands jdaCommands = mock(JDACommands.class);
        CommandSession session = session(jdaCommands);

        started(jdaCommands, guild);

        verify(session)
                .register(
                        Set.of(36L),
                        new CommandSpec("docs install", "First line", TARGET),
                        new CommandSpec("docs setup", "First line", TARGET));
    }

    @Test
    void refusedCommandsAreDeletedAndTheGuildIsStillUpdated() throws ImportException, ParsingException {
        Guild guild = guild(32L);
        TagGuild tagGuild = using(guild, repository("refused", "install"), "install", "install");
        JDACommands jdaCommands = mock(JDACommands.class);
        CommandSession session = session(jdaCommands);
        doThrow(new ConfigurationException("duplicate-commands"))
                .when(session)
                .register(anySet(), any(CommandSpec[].class));

        started(jdaCommands, guild);

        verify(session).close();
        assertTrue(tagGuild.commands().names().isEmpty());
    }

    @Test
    void addingACommandThatIsRefusedIsReportedAsRefused() throws ImportException, ParsingException {
        Repository repository = repository("rejected", "install");
        Guild guild = guild(35L);
        data().guilds().guild(guild).repositories().add(repository);
        JDACommands jdaCommands = mock(JDACommands.class);
        CommandSession session = session(jdaCommands);
        when(jdaCommands.property(JDACProperty.DEFINITIONS)).thenReturn(mock(InteractionRegistry.class));
        TagCommandService service = started(jdaCommands, guild);
        doThrow(new InvalidDeclarationException("jda-exception"))
                .when(session)
                .register(anySet(), any(CommandSpec[].class));

        Optional<String> refusal =
                service.add(guild, repository.tags().byTagId("install").orElseThrow(), "install");

        assertEquals(Optional.of("command-repository-commands-add-message-invalid"), refusal);
    }

    @Test
    void updatesSyncOnlyGuildsUsingTheRepository() throws ImportException, ParsingException {
        Repository updated = repository("updated", "install");
        Guild user = guild(33L);
        Guild other = guild(34L);
        using(user, updated, "install", "install");
        using(other, repository("untouched", "faq"), "faq", "faq");
        JDACommands jdaCommands = mock(JDACommands.class);
        CommandSession session = session(jdaCommands);
        TagCommandService service = started(jdaCommands, user, other);
        clearInvocations(session);

        service.repositoriesUpdated(List.of(updated.id(), updated.id()));

        verify(session, times(1)).register(eq(Set.of(33L)), any(CommandSpec[].class));
        verify(session, never()).register(eq(Set.of(34L)), any(CommandSpec[].class));
        verify(session, times(1)).close();
    }

    @Test
    void refusesNamesThatCannotBeUsed() {
        String invalid = "command-repository-commands-add-message-invalid";
        String taken = "command-repository-commands-add-message-taken";
        String limit = "command-repository-commands-add-message-limit";

        assertEquals(Optional.of(invalid), TagCommandService.refusal("Not valid", Set.of(), List.of(), 100));
        assertEquals(Optional.of(invalid), TagCommandService.refusal("a b c d", Set.of(), List.of(), 100));
        assertEquals(Optional.of(taken), TagCommandService.refusal("tag", Set.of("tag"), List.of(), 100));
        assertEquals(Optional.of(taken), TagCommandService.refusal("tag list", Set.of("tag"), List.of(), 100));
        assertEquals(Optional.of(taken), TagCommandService.refusal("install", Set.of(), List.of("install"), 100));
        assertEquals(Optional.of(limit), TagCommandService.refusal("install", Set.of(), List.of("faq"), 1));
        assertEquals(Optional.empty(), TagCommandService.refusal("install", Set.of("tag"), List.of("faq"), 2));
    }

    @Test
    void groupsTagCommandsByTheirFirstWords() {
        String taken = "command-repository-commands-add-message-taken";
        String groupLimit = "command-repository-commands-add-message-group-limit";
        List<String> stored = List.of("docs install", "docs setup linux", "faq");

        assertEquals(Optional.empty(), TagCommandService.refusal("docs faq", Set.of(), stored, 2));
        assertEquals(Optional.empty(), TagCommandService.refusal("docs setup windows", Set.of(), stored, 2));
        assertEquals(Optional.of(taken), TagCommandService.refusal("docs", Set.of(), stored, 100));
        assertEquals(Optional.of(taken), TagCommandService.refusal("faq general", Set.of(), stored, 100));
        assertEquals(Optional.of(taken), TagCommandService.refusal("docs install linux", Set.of(), stored, 100));

        List<String> full =
                IntStream.range(0, 25).mapToObj(i -> "docs page" + i).toList();
        assertEquals(Optional.of(groupLimit), TagCommandService.refusal("docs more", Set.of(), full, 100));
    }

    @Test
    void ownCommandsOnlyCountInTheGuildTheyAreRegisteredIn() {
        assertEquals(80, TagCommandService.limit(true, 20));
        assertEquals(100, TagCommandService.limit(false, 20));
    }

    @Test
    void descriptionIsTheFirstLineCutAtCodePoints() {
        assertEquals("First line", TagCommandService.description("First line\n\nSecond line", "install"));
        assertEquals("install", TagCommandService.description("\nText", "install"));
        String text = "a".repeat(99) + "😀😀";
        assertEquals("a".repeat(99) + "😀", TagCommandService.description(text, "install"));
    }
}
