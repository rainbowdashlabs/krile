/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.repository;

import com.google.inject.Inject;
import de.chojo.krile.commands.RefusalReply;
import de.chojo.krile.commands.tag.TagCompletion;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.tagguild.GuildRepository;
import de.chojo.krile.service.GuildSettingsService;
import de.chojo.krile.service.RepositoryService;
import de.chojo.krile.service.TagCommandService;
import io.github.kaktushose.jdac.annotations.interactions.AutoComplete;
import io.github.kaktushose.jdac.annotations.interactions.Command;
import io.github.kaktushose.jdac.annotations.interactions.CommandConfig;
import io.github.kaktushose.jdac.annotations.interactions.Interaction;
import io.github.kaktushose.jdac.annotations.interactions.Param;
import io.github.kaktushose.jdac.annotations.interactions.ReplyConfig;
import io.github.kaktushose.jdac.dispatching.events.interactions.AutoCompleteEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.interactions.InteractionContextType;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static de.chojo.krile.commands.RefusalReply.refusable;
import static io.github.kaktushose.jdac.message.placeholder.Entry.entry;

/**
 * Manages the repositories of a guild. Only administrators see the command unless the guild grants it to others.
 */
@Interaction("repository")
@CommandConfig(enabledFor = Permission.ADMINISTRATOR, context = InteractionContextType.GUILD)
@ReplyConfig(ephemeral = true)
public class Repository {
    private final RepositoryData repositoryData;
    private final GuildData guilds;
    private final Configuration configuration;
    private final RepositoryService repositories;
    private final GuildSettingsService settings;
    private final TagCommandService tagCommands;

    @Inject
    public Repository(
            RepositoryData repositoryData,
            GuildData guilds,
            Configuration configuration,
            RepositoryService repositories,
            GuildSettingsService settings,
            TagCommandService tagCommands) {
        this.repositoryData = repositoryData;
        this.guilds = guilds;
        this.configuration = configuration;
        this.repositories = repositories;
        this.settings = settings;
        this.tagCommands = tagCommands;
    }

    @Command(value = "add url", desc = "Use a URL to add a new repository")
    public void addUrl(CommandEvent event, @Param(name = "url", value = "repository URL") String url) {
        add(event, () -> repositories.identifierOfUrl(url));
    }

    @Command(value = "add identifier", desc = "Use an identifier to add a new repository")
    public void addIdentifier(
            CommandEvent event, @Param(name = "identifier", value = "repository identifier") String identifier) {
        add(event, () -> repositories.identifier(identifier));
    }

    @AutoComplete(value = "addIdentifier", options = "identifier")
    public void completeIdentifier(AutoCompleteEvent event) {
        RepositoryCompletion.completeStrings(event, repositoryData.completeIdentifier(event.getValue()));
    }

    @Command(value = "add name", desc = "Use a name to add a new repository")
    public void addName(
            CommandEvent event,
            @Param(name = "platform", value = "platform name") String platform,
            @Param(name = "user", value = "user name") String user,
            @Param(name = "repository", value = "repository name") String repository,
            @Param(name = "path", value = "repository path", optional = true) String path) {
        add(event, () -> repositories.known(Identifier.of(platform, user, repository, path)));
    }

    @AutoComplete(value = "addName", options = "platform")
    public void completePlatform(AutoCompleteEvent event) {
        RepositoryCompletion.completePlatform(event, configuration);
    }

    @AutoComplete(value = "addName", options = "user")
    public void completeUser(AutoCompleteEvent event) {
        RepositoryCompletion.completeStrings(event, repositoryData.completeUser(event.getValue()));
    }

    @AutoComplete(value = "addName", options = "repository")
    public void completeRepositoryName(AutoCompleteEvent event) {
        RepositoryCompletion.completeStrings(event, repositoryData.completeRepository(event.getValue()));
    }

    @AutoComplete(value = "addName", options = "path")
    public void completePath(AutoCompleteEvent event) {
        RepositoryCompletion.completeStrings(event, repositoryData.completePath(event.getValue()));
    }

    @Command(value = "remove", desc = "Remove a repository")
    public void remove(
            CommandEvent event, @Param(name = "repository", value = "repository identifier") String repository) {
        Optional<GuildRepository> resolved = RepositoryCompletion.resolve(guilds.guild(event.getGuild()), repository);
        if (resolved.isEmpty()) {
            event.reply("error-repository-unknown");
            return;
        }
        event.deferReply(true);
        refusable(event, () -> {
            repositories.remove(event.getGuild(), resolved.get());
            event.reply(
                    "command-repository-remove-message-removed",
                    entry("identifier", resolved.get().identifier().toString()));
        });
    }

    @Command(value = "commands add", desc = "Turn a tag into its own command")
    public void addCommand(
            CommandEvent event,
            @Param(name = "tag", value = "tag the command shows") String tag,
            @Param(
                            name = "name",
                            value = "name of the command, several words put it into a group, the tag name if omitted",
                            optional = true)
                    Optional<String> name) {
        TagGuild guild = guilds.guild(event.getGuild());
        Optional<Tag> resolved = guild.tags().resolveTag(tag);
        if (resolved.isEmpty()) {
            event.reply("error-tag-notfound");
            return;
        }
        String command = name.orElse(resolved.get().tag()).strip();
        event.deferReply(true);
        Optional<String> refusal = tagCommands.add(event.getGuild(), resolved.get(), command);
        if (refusal.isPresent()) {
            event.reply(refusal.get(), entry("name", command), entry("limit", tagCommands.limit(event.getGuild())));
            return;
        }
        event.reply(
                "command-repository-commands-add-message-added",
                entry("name", command),
                entry("tag", resolved.get().tag()));
    }

    @Command(value = "commands remove", desc = "Remove a tag command")
    public void removeCommand(
            CommandEvent event, @Param(name = "command", value = "name of the tag command") String command) {
        event.deferReply(true);
        if (!tagCommands.remove(event.getGuild(), command)) {
            event.reply("command-repository-commands-remove-message-unknown", entry("name", command));
            return;
        }
        event.reply("command-repository-commands-remove-message-removed", entry("name", command));
    }

    @Command(value = "commands list", desc = "List the tag commands of this server")
    public void listCommands(CommandEvent event) {
        List<String> lines = guilds.guild(event.getGuild()).commands().list().stream()
                .map(command -> "/%s → %s".formatted(command.name(), command.tag()))
                .toList();
        if (lines.isEmpty()) {
            event.reply("command-repository-commands-list-message-empty");
            return;
        }
        event.reply("command-repository-commands-list-message-list", entry("commands", String.join("\n", lines)));
    }

    @AutoComplete(value = "addCommand", options = "tag")
    public void completeTag(AutoCompleteEvent event) {
        TagCompletion.complete(event, guilds.guild(event.getGuild()));
    }

    @AutoComplete(value = "removeCommand", options = "command")
    public void completeCommand(AutoCompleteEvent event) {
        RepositoryCompletion.completeStrings(
                event,
                guilds.guild(event.getGuild()).commands().names().stream()
                        .filter(name -> name.contains(event.getValue()))
                        .toList());
    }

    @Command(value = "update", desc = "Manually update a repository")
    public void update(
            CommandEvent event, @Param(name = "repository", value = "repository identifier") String repository) {
        Optional<GuildRepository> resolved = RepositoryCompletion.resolve(guilds.guild(event.getGuild()), repository);
        if (resolved.isEmpty()) {
            event.reply("error-repository-unknown");
            return;
        }
        refusable(event, () -> {
            repositories.requestUpdate(resolved.get());
            event.reply("command-repository-update-message-scheduled");
        });
    }

    @AutoComplete(
            value = {"remove", "update"},
            options = "repository")
    public void completeGuildRepository(AutoCompleteEvent event) {
        RepositoryCompletion.complete(event, guilds.guild(event.getGuild()));
    }

    @Command(
            value = "reports channel",
            desc = "Post update problems of repositories that belong to this server into a channel")
    public void reportsChannel(
            CommandEvent event,
            @Param(name = "channel", value = "channel for the reports") GuildMessageChannel channel) {
        refusable(event, () -> {
            settings.reportChannel(channel);
            event.reply("command-repository-reports-message-set", entry("channel", channel.getAsMention()));
        });
    }

    @Command(value = "reports disable", desc = "Stop posting update problems of repositories")
    public void reportsDisable(CommandEvent event) {
        Guild guild = event.getGuild();
        if (guild == null) return;
        settings.disableReports(guild.getIdLong());
        event.reply("command-repository-reports-message-disabled");
    }

    private void add(CommandEvent event, Supplier<Identifier> identifier) {
        refusable(
                event,
                () -> repositories.add(
                        guilds.guild(event.getGuild()),
                        identifier.get(),
                        step -> event.reply(RefusalReply.progressKey(step))));
    }
}
