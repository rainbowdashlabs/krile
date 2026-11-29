/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.commands.tagcommand.TagCommand;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.BaseSettings;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.tagguild.TagCommands.GuildTagCommand;
import io.github.kaktushose.jdac.JDACommands;
import io.github.kaktushose.jdac.definitions.interactions.command.SlashCommandDefinition;
import io.github.kaktushose.jdac.exceptions.ConfigurationException;
import io.github.kaktushose.jdac.exceptions.InvalidDeclarationException;
import io.github.kaktushose.jdac.property.JDACProperty;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.slf4j.Logger;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * Keeps the tag commands of the guilds registered at JDA-Commands and Discord in line with the database.
 * <p>
 * A guild's tag commands are always registered as a whole: {@link #sync(Guild)} unregisters all of them, registers the
 * stored ones again with their current description and then updates the guild's commands at Discord. A stored command
 * that JDA-Commands refuses is deleted, so the stored commands always match the registered ones.
 */
@Singleton
public class TagCommandService {
    private static final Logger log = getLogger(TagCommandService.class);
    private final GuildData guilds;
    private final Configuration configuration;
    private final Map<Long, Set<String>> registered = new HashMap<>();
    private volatile JDACommands jdaCommands;
    private volatile ShardManager shardManager;

    @Inject
    public TagCommandService(GuildData guilds, Configuration configuration) {
        this.guilds = guilds;
        this.configuration = configuration;
    }

    /**
     * Registers the tag commands of all guilds. Called once JDA-Commands has started.
     *
     * @param jdaCommands  the started JDA-Commands instance
     * @param shardManager the shard manager to find the guilds with
     */
    public synchronized void start(JDACommands jdaCommands, ShardManager shardManager) {
        this.jdaCommands = jdaCommands;
        this.shardManager = shardManager;
        syncAll(guilds.tagCommandGuilds());
    }

    /**
     * Adds a tag command after checking its name and the limit of the guild, and registers it.
     *
     * @param guild the guild
     * @param tag   the tag the command shows
     * @param name  the name of the command
     * @return the key of the message shown when the command can't be added, or empty if it was added
     */
    public synchronized Optional<String> add(Guild guild, Tag tag, String name) {
        TagGuild tagGuild = guilds.guild(guild);
        Optional<String> refusal =
                refusal(name, ownCommands(), tagGuild.commands().names(), limit(guild));
        if (refusal.isPresent()) return refusal;
        tagGuild.commands().add(tag, name);
        sync(guild);
        if (!registered.getOrDefault(guild.getIdLong(), Set.of()).contains(name)) {
            return Optional.of("command-repository-commands-add-message-invalid");
        }
        return Optional.empty();
    }

    /**
     * Removes a tag command and updates the guild's commands.
     *
     * @param guild the guild
     * @param name  the name of the command
     * @return {@code false} if the guild has no tag command with this name
     */
    public synchronized boolean remove(Guild guild, String name) {
        if (!guilds.guild(guild).commands().remove(name)) return false;
        sync(guild);
        return true;
    }

    /**
     * Registers the stored tag commands of a guild again and updates its commands at Discord.
     *
     * @param guild the guild
     */
    public synchronized void sync(Guild guild) {
        if (jdaCommands == null) return;
        long id = guild.getIdLong();
        for (String name : registered.getOrDefault(id, Set.of())) {
            jdaCommands.unregister(id, name);
        }
        Set<String> names = new HashSet<>();
        try {
            TagGuild tagGuild = guilds.guild(guild);
            for (GuildTagCommand command : tagGuild.commands().list()) {
                if (register(guild, tagGuild, command)) names.add(command.name());
            }
        } finally {
            registered.put(id, names);
            jdaCommands.updateGuildCommands(List.of(guild));
        }
    }

    private boolean register(Guild guild, TagGuild tagGuild, GuildTagCommand command) {
        try {
            Optional<Tag> tag = tagGuild.tags().getById(command.tagId());
            if (tag.isEmpty()) return false;
            jdaCommands.register(
                    TagCommand.class,
                    command.name(),
                    description(tag.get().text(), tag.get().tag()),
                    Set.of(guild.getIdLong()));
            return true;
        } catch (InvalidDeclarationException | ConfigurationException e) {
            log.warn("Deleting tag command {} of guild {}, it can't be registered", command.name(), guild.getId(), e);
            tagGuild.commands().remove(command.name());
        } catch (RuntimeException e) {
            log.error("Could not register tag command {} of guild {}", command.name(), guild.getId(), e);
        }
        return false;
    }

    /**
     * Registers the tag commands of the guilds using the given repositories again, after their tags changed.
     *
     * @param repositoryIds ids of the updated repositories
     */
    public synchronized void repositoriesUpdated(Collection<Integer> repositoryIds) {
        Set<Long> using = repositoryIds.stream()
                .flatMap(id -> guilds.guildsUsing(id).stream())
                .collect(Collectors.toSet());
        Set<Long> withCommands = Set.copyOf(guilds.tagCommandGuilds());
        syncAll(using.stream()
                .filter(id -> registered.containsKey(id) || withCommands.contains(id))
                .toList());
    }

    /**
     * Updates the commands of the guilds that used a deleted repository, whose tag commands are gone with it.
     *
     * @param guildIds ids of the guilds that used the repository
     */
    public synchronized void repositoryDeleted(Collection<Long> guildIds) {
        syncAll(guildIds.stream().filter(registered::containsKey).toList());
    }

    private void syncAll(Collection<Long> guildIds) {
        if (shardManager == null) return;
        for (long id : guildIds) {
            Guild guild = shardManager.getGuildById(id);
            if (guild == null) continue;
            try {
                sync(guild);
            } catch (RuntimeException e) {
                log.error("Could not sync the tag commands of guild {}", id, e);
            }
        }
    }

    /**
     * The number of tag commands a guild can have.
     *
     * @param guild the guild
     * @return the limit
     */
    public synchronized int limit(Guild guild) {
        BaseSettings settings = configuration.main().baseSettings();
        return limit(
                settings.testMode() && settings.botGuild() == guild.getIdLong(),
                ownCommands().size());
    }

    private Set<String> ownCommands() {
        return jdaCommands.property(JDACProperty.DEFINITIONS).find(SlashCommandDefinition.class).stream()
                .map(it -> it.name().split(" ")[0])
                .collect(Collectors.toSet());
    }

    /**
     * The number of tag commands a guild can have. Discord allows 100 slash commands per guild, Krile's own commands
     * only count in the guild they are registered in, which is the bot guild in test mode.
     *
     * @param ownCommandsCount whether Krile's own commands are registered in the guild
     * @param ownCommands      the number of Krile's own slash commands
     * @return the limit
     */
    static int limit(boolean ownCommandsCount, int ownCommands) {
        return ownCommandsCount ? Commands.MAX_SLASH_COMMANDS - ownCommands : Commands.MAX_SLASH_COMMANDS;
    }

    /**
     * Checks whether a name can be used for a new tag command.
     *
     * @param name        the name of the command
     * @param ownCommands the names of Krile's own slash commands
     * @param stored      the names of the guild's tag commands
     * @param limit       the number of tag commands the guild can have
     * @return the key of the message shown when the name can't be used, or empty if it can be used
     */
    static Optional<String> refusal(String name, Set<String> ownCommands, Collection<String> stored, int limit) {
        try {
            Commands.slash(name, "description");
        } catch (IllegalArgumentException e) {
            return Optional.of("command-repository-commands-add-message-invalid");
        }
        if (ownCommands.contains(name) || stored.contains(name)) {
            return Optional.of("command-repository-commands-add-message-taken");
        }
        if (stored.size() >= limit) {
            return Optional.of("command-repository-commands-add-message-limit");
        }
        return Optional.empty();
    }

    /**
     * The description of a tag command: the first line of the tag text, cut to the length Discord allows, or the tag
     * name if the text starts with an empty line.
     *
     * @param text the text of the tag
     * @param tag  the name of the tag
     * @return the description
     */
    static String description(String text, String tag) {
        String line = text.lines().findFirst().orElse("").strip();
        if (line.isEmpty()) return tag;
        if (line.codePointCount(0, line.length()) <= CommandData.MAX_DESCRIPTION_LENGTH) return line;
        return line.substring(0, line.offsetByCodePoints(0, CommandData.MAX_DESCRIPTION_LENGTH));
    }
}
