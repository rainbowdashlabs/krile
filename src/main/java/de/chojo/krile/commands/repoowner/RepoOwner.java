/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.repoowner;

import com.google.inject.Inject;
import de.chojo.krile.api.ApiService;
import de.chojo.krile.commands.repository.RepositoryCompletion;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.Api;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.service.Ownership;
import de.chojo.krile.service.TagCommandService;
import io.github.kaktushose.jdac.annotations.interactions.AutoComplete;
import io.github.kaktushose.jdac.annotations.interactions.Button;
import io.github.kaktushose.jdac.annotations.interactions.Command;
import io.github.kaktushose.jdac.annotations.interactions.CommandConfig;
import io.github.kaktushose.jdac.annotations.interactions.Interaction;
import io.github.kaktushose.jdac.annotations.interactions.Param;
import io.github.kaktushose.jdac.annotations.interactions.ReplyConfig;
import io.github.kaktushose.jdac.dispatching.events.interactions.AutoCompleteEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.ComponentEvent;
import io.github.kaktushose.jdac.dispatching.reply.Component;
import net.dv8tion.jda.api.components.buttons.ButtonStyle;
import net.dv8tion.jda.api.interactions.InteractionContextType;

import java.util.List;
import java.util.Optional;

import static io.github.kaktushose.jdac.message.placeholder.Entry.entry;

/**
 * Commands for the owners of a repository, as listed in its {@code krile.yml}, and for the owners of the bot. Every
 * reply is only shown to the user.
 */
@Interaction("repo-owner")
@CommandConfig(context = {InteractionContextType.GUILD, InteractionContextType.BOT_DM})
@ReplyConfig(ephemeral = true)
public class RepoOwner {
    private static final String DELETE = "delete-repository";
    private final RepositoryData repositories;
    private final Ownership ownership;
    private final Configuration configuration;
    private final GuildData guilds;
    private final TagCommandService tagCommands;

    @Inject
    public RepoOwner(
            RepositoryData repositories,
            Ownership ownership,
            Configuration configuration,
            GuildData guilds,
            TagCommandService tagCommands) {
        this.repositories = repositories;
        this.ownership = ownership;
        this.configuration = configuration;
        this.guilds = guilds;
        this.tagCommands = tagCommands;
    }

    @Command(value = "delete", desc = "Delete a repository you own")
    public void delete(
            CommandEvent event, @Param(name = "repository", value = "repository identifier") String repository) {
        Optional<Repository> managed = managed(event.getUser().getIdLong(), repository);
        if (managed.isEmpty()) {
            event.reply("error-repository-notowner");
            return;
        }
        event.keyValueStore().put(DELETE, managed.get().id());
        event.with()
                .components(Component.button("confirmDelete"))
                .reply(
                        "command-repo-owner-delete-message-confirm",
                        entry("identifier", managed.get().identifier().toString()),
                        entry("guilds", managed.get().guildCount()));
    }

    @Button(value = "command-repo-owner-delete-confirm", style = ButtonStyle.DANGER)
    public void confirmDelete(ComponentEvent event) {
        int id = event.keyValueStore().getOrThrow(DELETE, Integer.class);
        Optional<Repository> managed = repositories
                .byId(id)
                .filter(repository ->
                        ownership.mayManage(repository, event.getUser().getIdLong()));
        if (managed.isEmpty()) {
            event.with().keepComponents(false).reply("error-repository-notowner");
            return;
        }
        event.deferEdit();
        List<Long> users = guilds.guildsUsing(id);
        managed.get().delete();
        tagCommands.repositoryDeleted(users);
        event.with()
                .keepComponents(false)
                .reply(
                        "command-repo-owner-delete-message-deleted",
                        entry("identifier", managed.get().identifier().toString()));
    }

    @Command(value = "token create", desc = "Create a token to request updates of a repository you own")
    public void createToken(
            CommandEvent event, @Param(name = "repository", value = "repository identifier") String repository) {
        Api api = configuration.main().api();
        if (!api.enabled()) {
            event.reply("error-api-disabled");
            return;
        }
        Optional<Repository> managed = managed(event.getUser().getIdLong(), repository);
        if (managed.isEmpty()) {
            event.reply("error-repository-notowner");
            return;
        }
        String token = managed.get().token().create();
        String path = ApiService.REFRESH_PATH.replace(
                "{id}", String.valueOf(managed.get().id()));
        event.reply(
                "command-repo-owner-token-message-created",
                entry("identifier", managed.get().identifier().toString()),
                entry("token", token),
                entry("url", api.url() + path));
    }

    @Command(value = "token revoke", desc = "Delete the token of a repository you own")
    public void revokeToken(
            CommandEvent event, @Param(name = "repository", value = "repository identifier") String repository) {
        Optional<Repository> managed = managed(event.getUser().getIdLong(), repository);
        if (managed.isEmpty()) {
            event.reply("error-repository-notowner");
            return;
        }
        if (managed.get().token().revoke()) {
            event.reply(
                    "command-repo-owner-token-message-revoked",
                    entry("identifier", managed.get().identifier().toString()));
        } else {
            event.reply(
                    "command-repo-owner-token-message-none",
                    entry("identifier", managed.get().identifier().toString()));
        }
    }

    @AutoComplete(
            value = {"delete", "createToken", "revokeToken"},
            options = "repository")
    public void completeRepository(AutoCompleteEvent event) {
        long user = event.getUser().getIdLong();
        RepositoryCompletion.replyRepositories(
                event, repositories.completeManaged(user, ownership.isBotOwner(user), event.getValue()));
    }

    private Optional<Repository> managed(long userId, String value) {
        return RepositoryCompletion.id(value)
                .flatMap(repositories::byId)
                .filter(repository -> ownership.mayManage(repository, userId));
    }
}
