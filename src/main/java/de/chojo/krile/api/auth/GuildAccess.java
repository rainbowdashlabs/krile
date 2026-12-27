/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import com.google.inject.Inject;
import com.google.inject.Provider;
import de.chojo.krile.data.dao.WebSession;
import dev.chojo.aether.discordoauth.pojo.DiscordGuild;
import dev.chojo.aether.discordoauth.service.DiscordClient;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * Which guilds a user manages: those of their Discord login where they are owner or have Administrator, the same
 * default as the {@code /repository} command, and where Krile is a member. Aether caches the guilds of a login for ten
 * minutes; a write request checks the member again through JDA, so a revoked permission takes effect at once.
 * <p>
 * When Discord refuses to list the guilds, for example because the user removed the app, the user manages none. Such
 * a login ends at the next token refresh, which fails for it.
 */
public class GuildAccess {
    private static final Logger log = getLogger(GuildAccess.class);
    private static final long ADMINISTRATOR = Permission.ADMINISTRATOR.getRawValue();

    private final Provider<ShardManager> shardManager;
    private final DiscordClient discord;

    @Inject
    public GuildAccess(Provider<ShardManager> shardManager, KrileLogin login) {
        this(shardManager, login.client());
    }

    /**
     * Creates the access check with its own Discord client.
     *
     * @param shardManager the bot's shards
     * @param discord      the client that reads the guilds of a login
     */
    GuildAccess(Provider<ShardManager> shardManager, DiscordClient discord) {
        this.shardManager = shardManager;
        this.discord = discord;
    }

    /**
     * The guilds the user of a session manages.
     *
     * @param session the session
     * @return the guilds, as Krile sees them
     */
    public List<Guild> managed(WebSession session) {
        return loginGuilds(session).stream()
                .filter(GuildAccess::administrates)
                .map(guild -> botGuild(guild.id()))
                .flatMap(Optional::stream)
                .toList();
    }

    /**
     * Every guild the user of a session administrates, whether Krile is in it or not, so the web interface can offer
     * to invite Krile to the others.
     *
     * @param session the session
     * @return the guilds, as Discord lists them for the login
     */
    public List<AdministratedGuild> administrated(WebSession session) {
        return loginGuilds(session).stream()
                .filter(GuildAccess::administrates)
                .map(guild -> new AdministratedGuild(
                        guild.id(),
                        guild.name(),
                        guild.icon(),
                        botGuild(guild.id()).isPresent()))
                .toList();
    }

    /**
     * Whether the user of a session manages a guild.
     *
     * @param session the session
     * @param guildId id of the guild
     * @param write   true for a request that changes something, which checks the member through JDA as well
     * @return true when the user may manage the guild
     */
    public boolean mayManage(WebSession session, long guildId, boolean write) {
        Optional<Guild> guild = botGuild(Long.toString(guildId));
        if (guild.isEmpty()) return false;
        boolean listed = loginGuilds(session).stream()
                .anyMatch(entry -> entry.id().equals(Long.toString(guildId)) && administrates(entry));
        if (!listed) return false;
        return !write || isAdministrator(guild.get(), session.userId());
    }

    private List<DiscordGuild> loginGuilds(WebSession session) {
        try {
            return discord.guilds(session);
        } catch (RuntimeException e) {
            log.warn("Could not read the guilds of user {} from Discord", session.userId(), e);
            return List.of();
        }
    }

    private Optional<Guild> botGuild(String id) {
        try {
            return Optional.ofNullable(shardManager.get().getGuildById(id));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static boolean isAdministrator(Guild guild, long userId) {
        try {
            Member member = guild.retrieveMemberById(userId).complete();
            return member.hasPermission(Permission.ADMINISTRATOR);
        } catch (ErrorResponseException e) {
            return false;
        }
    }

    private static boolean administrates(DiscordGuild guild) {
        if (guild.owner()) return true;
        String permissions = Objects.requireNonNullElse(guild.permissions(), "0");
        try {
            return (Long.parseLong(permissions) & ADMINISTRATOR) != 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * A guild the user administrates.
     *
     * @param id    id of the guild
     * @param name  name of the guild
     * @param icon  hash of its icon, null if it has none
     * @param krile whether Krile is in the guild
     */
    public record AdministratedGuild(
            String id, String name, @Nullable String icon, boolean krile) {}
}
