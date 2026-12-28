/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.report;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.core.Bot;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.ProposalData.ProposalKind;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.tags.RelatedTagWarning;
import de.chojo.krile.util.Texts;
import dev.chojo.aether.common.util.Colors;
import dev.goldmensch.fluava.Bundle;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.slf4j.Logger;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import static io.github.kaktushose.jdac.message.placeholder.Entry.entry;
import static org.slf4j.LoggerFactory.getLogger;

/**
 * Posts changes of the update status of a repository into the report channel of its guild.
 * <p>
 * A report is only posted when both sides agree: the {@code krile.yml} of the repository sets the guild, and that
 * guild set a report channel. Without a connection to Discord, the guild, the channel or the permission to post, the
 * report is dropped.
 */
@Singleton
public class ReportService {
    private static final Logger log = getLogger(ReportService.class);
    private static final int MAX_FAILURE_LENGTH = 1000;
    private static final int MAX_WARNINGS_LENGTH = 3500;
    private final Bot bot;
    private final GuildData guilds;
    private final Bundle texts;

    @Inject
    public ReportService(Bot bot, GuildData guilds, Bundle texts) {
        this.bot = bot;
        this.guilds = guilds;
        this.texts = texts;
    }

    /**
     * Reports a status change of a repository.
     *
     * @param repository the repository
     * @param change     the change
     */
    public void report(Repository repository, StatusChange change) {
        post(repository, texts -> embed(repository, change, texts));
    }

    /**
     * Reports related tags that an import left out, so the authors can fix their meta. Without a report channel
     * the warnings are logged.
     *
     * @param repository the repository
     * @param warnings   the related tags left out
     */
    public void warn(Repository repository, List<RelatedTagWarning> warnings) {
        if (!post(repository, texts -> warnings(repository, warnings, texts))) {
            log.info("Left out related tags of {}: {}", repository.identifier(), warnings);
        }
    }

    /**
     * Posts a new proposal for one of the repository's tags, so its owners can review it.
     *
     * @param repository the repository
     * @param kind       what the proposal does
     * @param tagKey     the id of the tag
     * @param author     the name of the user who proposes it
     * @param review     the address of its review page
     */
    public void proposed(Repository repository, ProposalKind kind, String tagKey, String author, String review) {
        post(
                repository,
                texts -> new EmbedBuilder()
                        .setAuthor(repository.identifier().toString(), repository.link())
                        .setTitle(texts.get(
                                switch (kind) {
                                    case CREATE -> "embeds-report-proposal-create";
                                    case UPDATE -> "embeds-report-proposal-update";
                                    case DELETE -> "embeds-report-proposal-delete";
                                },
                                entry("tag", tagKey)))
                        .setDescription(texts.get("embeds-report-proposal-by", entry("author", author)))
                        .addField(texts.get("embeds-report-proposal-review"), review, false)
                        .setColor(Colors.Pastel.BLUE)
                        .build());
    }

    private boolean post(Repository repository, Function<Texts, MessageEmbed> embed) {
        Long guildId = repository.meta().get().guild();
        if (guildId == null) return false;
        Optional<Long> channelId = guilds.reportChannel(guildId);
        if (channelId.isEmpty()) return false;
        Optional<GuildMessageChannel> channel = channel(guildId, channelId.get());
        if (channel.isEmpty()) return false;
        Texts localized = Texts.of(texts, channel.get().getGuild().getLocale().toLocale());
        channel.get()
                .sendMessageEmbeds(embed.apply(localized))
                .queue(null, error -> log.debug("Could not post report for {}", repository.identifier(), error));
        return true;
    }

    private static MessageEmbed warnings(Repository repository, List<RelatedTagWarning> warnings, Texts texts) {
        StringBuilder lines = new StringBuilder();
        int shown = 0;
        for (RelatedTagWarning warning : warnings) {
            String line = "- "
                    + texts.get(
                            switch (warning.reason()) {
                                case UNKNOWN -> "embeds-report-related-unknown";
                                case SELF -> "embeds-report-related-self";
                            },
                            entry("tag", warning.tagId()),
                            entry("related", warning.related()))
                    + "\n";
            if (lines.length() + line.length() > MAX_WARNINGS_LENGTH) break;
            lines.append(line);
            shown++;
        }
        if (shown < warnings.size()) {
            lines.append(texts.get("embeds-report-related-more", entry("count", warnings.size() - shown)));
        }
        return new EmbedBuilder()
                .setAuthor(repository.identifier().toString(), repository.link())
                .setTitle(texts.get("embeds-report-related"))
                .setDescription(lines.toString().strip())
                .setColor(Colors.Pastel.ORANGE)
                .build();
    }

    private Optional<GuildMessageChannel> channel(long guildId, long channelId) {
        ShardManager shardManager = bot.shardManager();
        if (shardManager == null) {
            log.debug("Not connected to Discord, dropping report for guild {}", guildId);
            return Optional.empty();
        }
        Guild guild = shardManager.getGuildById(guildId);
        if (guild == null) {
            log.debug("Guild {} is unknown, dropping report", guildId);
            return Optional.empty();
        }
        GuildMessageChannel channel = guild.getChannelById(GuildMessageChannel.class, channelId);
        if (channel == null || !canPost(channel)) {
            log.debug("Cannot post into channel {} of guild {}, dropping report", channelId, guildId);
            return Optional.empty();
        }
        return Optional.of(channel);
    }

    /**
     * Whether Krile may post reports into a channel: send messages and embed links.
     *
     * @param channel the channel
     * @return true when reports can be posted
     */
    public static boolean canPost(GuildMessageChannel channel) {
        return channel.canTalk()
                && channel.getGuild().getSelfMember().hasPermission(channel, Permission.MESSAGE_EMBED_LINKS);
    }

    private static MessageEmbed embed(Repository repository, StatusChange change, Texts texts) {
        String identifier = repository.identifier().toString();
        EmbedBuilder builder = new EmbedBuilder().setAuthor(identifier, repository.link());
        if (change.recovered()) {
            return builder.setTitle(texts.get("embeds-report-recovered"))
                    .setColor(Colors.Pastel.GREEN)
                    .build();
        }
        String failure = Objects.requireNonNullElse(change.failure(), "");
        if (failure.length() > MAX_FAILURE_LENGTH) failure = failure.substring(0, MAX_FAILURE_LENGTH) + "…";
        return builder.setTitle(texts.get("embeds-report-failed"))
                .setDescription("```\n%s\n```".formatted(failure.replace("```", "'''")))
                .addField(
                        texts.get("embeds-report-last-commit"),
                        repository.data().get().commit().substring(0, 8),
                        true)
                .setColor(Colors.Pastel.RED)
                .build();
    }
}
