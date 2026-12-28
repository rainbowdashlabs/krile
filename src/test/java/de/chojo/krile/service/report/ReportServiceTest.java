/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.report;

import de.chojo.krile.core.Bot;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Data;
import de.chojo.krile.data.dao.repository.Meta;
import de.chojo.krile.data.dao.repository.RepositoryMeta;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.data.dao.repository.tags.RelatedTagWarning;
import dev.goldmensch.fluava.Bundle;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.SelfMember;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.interactions.DiscordLocale;
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportServiceTest {
    private static final long GUILD = 10L;
    private static final long CHANNEL = 20L;
    private Bot bot;
    private ShardManager shards;
    private Guild guild;
    private GuildMessageChannel channel;
    private SelfMember self;
    private GuildData guilds;
    private Repository repository;
    private ReportService service;
    private Bundle texts;

    @BeforeEach
    void setUp() {
        bot = mock(Bot.class);
        shards = mock(ShardManager.class);
        guild = mock(Guild.class);
        channel = mock(GuildMessageChannel.class);
        self = mock(SelfMember.class);
        guilds = mock(GuildData.class);
        when(bot.shardManager()).thenReturn(shards);
        when(shards.getGuildById(GUILD)).thenReturn(guild);
        when(guild.getChannelById(GuildMessageChannel.class, CHANNEL)).thenReturn(channel);
        when(guild.getSelfMember()).thenReturn(self);
        when(guild.getLocale()).thenReturn(DiscordLocale.ENGLISH_US);
        when(channel.getGuild()).thenReturn(guild);
        when(channel.canTalk()).thenReturn(true);
        when(self.hasPermission(channel, Permission.MESSAGE_EMBED_LINKS)).thenReturn(true);
        when(channel.sendMessageEmbeds(any(MessageEmbed.class), any(MessageEmbed[].class)))
                .thenReturn(mock(MessageCreateAction.class));
        when(guilds.reportChannel(GUILD)).thenReturn(Optional.of(CHANNEL));

        texts = mock(Bundle.class);
        when(texts.apply(any(), anyString(), anyMap())).thenAnswer(call -> call.getArgument(1));

        repository = mock(Repository.class);
        Meta meta = mock(Meta.class);
        Data data = mock(Data.class);
        when(repository.identifier()).thenReturn(Identifier.of("GitHub", "krile", "tags"));
        when(repository.link()).thenReturn("https://github.com/krile/tags");
        when(repository.meta()).thenReturn(meta);
        when(repository.data()).thenReturn(data);
        when(meta.get()).thenReturn(new RepositoryMeta("Tags", null, Visibility.UNLISTED, false, null, GUILD, null));
        when(data.get()).thenReturn(new Data.RepositoryData(Instant.now(), Instant.now(), "0123456789abcdef", "main"));

        service = new ReportService(bot, guilds, texts);
    }

    private MessageEmbed posted() {
        ArgumentCaptor<MessageEmbed> embed = ArgumentCaptor.forClass(MessageEmbed.class);
        verify(channel).sendMessageEmbeds(embed.capture(), any(MessageEmbed[].class));
        return embed.getValue();
    }

    @Test
    void postsFailureWithMessageAndCommit() {
        service.report(repository, new StatusChange("krile.yml is broken"));

        MessageEmbed embed = posted();
        assertEquals("embeds-report-failed", embed.getTitle());
        assertEquals("embeds-report-last-commit", embed.getFields().getFirst().getName());
        assertTrue(embed.getDescription().contains("krile.yml is broken"));
        assertEquals("01234567", embed.getFields().getFirst().getValue());
    }

    @Test
    void postsRecovery() {
        service.report(repository, new StatusChange(null));

        assertEquals("embeds-report-recovered", posted().getTitle());
    }

    @Test
    void cutsLongFailures() {
        service.report(repository, new StatusChange("x".repeat(5000)));

        String description = posted().getDescription();
        assertTrue(description.length() < 1100);
        assertTrue(description.endsWith("…\n```"), description);
    }

    @Test
    void neutralisesCodeFences() {
        service.report(repository, new StatusChange("before ``` after"));

        String description = posted().getDescription();
        assertTrue(description.contains("before ''' after"), description);
        assertEquals(2, description.split("```", -1).length - 1);
    }

    @Test
    void skipsUnknownGuilds() {
        when(shards.getGuildById(GUILD)).thenReturn(null);

        service.report(repository, new StatusChange("broken"));

        verify(channel, never()).sendMessageEmbeds(any(MessageEmbed.class), any(MessageEmbed[].class));
    }

    @Test
    void skipsChannelsWithoutEmbedPermission() {
        when(self.hasPermission(channel, Permission.MESSAGE_EMBED_LINKS)).thenReturn(false);

        service.report(repository, new StatusChange("broken"));

        verify(channel, never()).sendMessageEmbeds(any(MessageEmbed.class), any(MessageEmbed[].class));
    }

    @Test
    void postsLeftOutRelatedTags() {
        service.warn(
                repository,
                List.of(
                        new RelatedTagWarning("install", "missing", RelatedTagWarning.Reason.UNKNOWN),
                        new RelatedTagWarning("setup", "setup", RelatedTagWarning.Reason.SELF)));

        MessageEmbed embed = posted();
        assertEquals("embeds-report-related", embed.getTitle());
        assertEquals("- embeds-report-related-unknown\n- embeds-report-related-self", embed.getDescription());
    }

    @Test
    void cutsLongWarningLists() {
        List<RelatedTagWarning> warnings = IntStream.range(0, 200)
                .mapToObj(i -> new RelatedTagWarning("tag" + i, "x".repeat(50), RelatedTagWarning.Reason.UNKNOWN))
                .toList();
        when(texts.apply(any(), eq("embeds-report-related-unknown"), anyMap())).thenReturn("y".repeat(60));

        service.warn(repository, warnings);

        String description = posted().getDescription();
        assertTrue(description.length() <= 4096);
        assertTrue(description.endsWith("embeds-report-related-more"), description);
    }

    @Test
    void warningsWithoutReportChannelAreNotPosted() {
        when(guilds.reportChannel(GUILD)).thenReturn(Optional.empty());

        service.warn(repository, List.of(new RelatedTagWarning("a", "b", RelatedTagWarning.Reason.UNKNOWN)));

        verify(channel, never()).sendMessageEmbeds(any(MessageEmbed.class), any(MessageEmbed[].class));
    }

    @Test
    void skipsRepositoriesWithoutGuild() {
        when(repository.meta().get())
                .thenReturn(new RepositoryMeta("Tags", null, Visibility.UNLISTED, false, null, null, null));

        service.report(repository, new StatusChange("broken"));

        verify(guilds, never()).reportChannel(GUILD);
        verify(channel, never()).sendMessageEmbeds(any(MessageEmbed.class), any(MessageEmbed[].class));
    }

    @Test
    void skipsGuildsWithoutReportChannel() {
        when(guilds.reportChannel(GUILD)).thenReturn(Optional.empty());

        service.report(repository, new StatusChange("broken"));

        verify(channel, never()).sendMessageEmbeds(any(MessageEmbed.class), any(MessageEmbed[].class));
    }

    @Test
    void skipsWhenNotConnected() {
        when(bot.shardManager()).thenReturn(null);

        service.report(repository, new StatusChange("broken"));

        verify(channel, never()).sendMessageEmbeds(any(MessageEmbed.class), any(MessageEmbed[].class));
    }

    @Test
    void skipsChannelsTheBotCannotPostIn() {
        when(channel.canTalk()).thenReturn(false);

        service.report(repository, new StatusChange("broken"));

        verify(channel, never()).sendMessageEmbeds(any(MessageEmbed.class), any(MessageEmbed[].class));
    }
}
