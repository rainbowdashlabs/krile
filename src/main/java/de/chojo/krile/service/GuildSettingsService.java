/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.service.report.ReportService;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;

import java.util.Optional;

/**
 * The settings of a guild, for the {@code /repository} command and the web interface alike.
 */
@Singleton
public class GuildSettingsService {
    private final GuildData guilds;

    @Inject
    public GuildSettingsService(GuildData guilds) {
        this.guilds = guilds;
    }

    /**
     * The channel update problems of the guild's repositories are posted to.
     *
     * @param guildId id of the guild
     * @return the channel id, or empty when reports are off
     */
    public Optional<Long> reportChannel(long guildId) {
        return guilds.reportChannel(guildId);
    }

    /**
     * Posts update problems of the guild's repositories into a channel from now on.
     *
     * @param channel the channel
     * @throws Refusal {@link RefusalCode#REPORT_CHANNEL_PERMISSIONS} with the channel mention when Krile cannot post
     *                 embeds there
     */
    public void reportChannel(GuildMessageChannel channel) {
        if (!ReportService.canPost(channel)) {
            throw new Refusal(RefusalCode.REPORT_CHANNEL_PERMISSIONS, channel.getAsMention(), null);
        }
        guilds.reportChannel(channel.getGuild().getIdLong(), channel.getIdLong());
    }

    /**
     * Stops posting update problems of the guild's repositories.
     *
     * @param guildId id of the guild
     */
    public void disableReports(long guildId) {
        guilds.disableReports(guildId);
    }
}
