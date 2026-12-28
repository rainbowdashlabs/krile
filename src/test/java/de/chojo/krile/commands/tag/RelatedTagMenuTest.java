/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.TagData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import de.chojo.krile.data.dao.tagguild.GuildRepository;
import de.chojo.krile.data.dao.tagguild.Repositories;
import de.chojo.krile.data.dao.tagguild.Tags;
import io.github.kaktushose.jdac.dispatching.events.interactions.ComponentEvent;
import io.github.kaktushose.jdac.dispatching.reply.EditableConfigurableReply;
import io.github.kaktushose.jdac.dispatching.reply.dynamic.menu.StringSelectComponent;
import net.dv8tion.jda.api.components.selections.SelectOption;
import net.dv8tion.jda.api.entities.Guild;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RelatedTagMenuTest {
    private static final int REPOSITORY = 5;
    private ComponentEvent event;
    private EditableConfigurableReply reply;
    private Guild guild;
    private Repositories guildRepositories;
    private Tags guildTags;
    private Tag tag;
    private RelatedTagMenu menu;
    private MockedStatic<TagMessages> messages;

    @BeforeEach
    void setUp() {
        event = mock(ComponentEvent.class);
        reply = mock(EditableConfigurableReply.class, RETURNS_SELF);
        when(event.with()).thenReturn(reply);
        guild = mock(Guild.class);
        when(event.getGuild()).thenReturn(guild);

        TagData tags = mock(TagData.class);
        tag = mock(Tag.class);
        Repository repository = mock(Repository.class);
        when(repository.id()).thenReturn(REPOSITORY);
        when(tag.repository()).thenReturn(repository);
        when(tags.byId(anyInt())).thenReturn(Optional.empty());
        when(tags.byId(7)).thenReturn(Optional.of(tag));

        GuildData guilds = mock(GuildData.class);
        TagGuild tagGuild = mock(TagGuild.class);
        guildRepositories = mock(Repositories.class);
        guildTags = mock(Tags.class);
        when(guilds.guild(guild)).thenReturn(tagGuild);
        when(tagGuild.repositories()).thenReturn(guildRepositories);
        when(tagGuild.tags()).thenReturn(guildTags);
        when(guildRepositories.byId(REPOSITORY)).thenReturn(Optional.of(mock(GuildRepository.class)));

        menu = new RelatedTagMenu(tags, guilds);
        messages = mockStatic(TagMessages.class);
    }

    @AfterEach
    void tearDown() {
        messages.close();
    }

    @Test
    void offersEachRelatedTagByNameWithItsId() {
        StringSelectComponent component =
                RelatedTagMenu.menu(List.of(new RelatedTag(7, "setup", "setup"), new RelatedTag(3, "faq", "faq")));

        assertEquals(
                List.of("setup", "faq"),
                component.getOptions().stream().map(SelectOption::getLabel).toList());
        assertEquals(
                List.of("7", "3"),
                component.getOptions().stream().map(SelectOption::getValue).toList());
    }

    @Test
    void cutsLongNamesToTheLabelLimit() {
        StringSelectComponent component = RelatedTagMenu.menu(List.of(new RelatedTag(7, "long", "x".repeat(150))));

        String label = component.getOptions().getFirst().getLabel();
        assertEquals(SelectOption.LABEL_MAX_LENGTH, label.length());
        assertEquals('…', label.charAt(label.length() - 1));
    }

    @Test
    void showsTheChosenTagPrivatelyAndCountsTheUse() {
        menu.onRelated(event, List.of("7"));

        verify(guildTags).used(tag);
        messages.verify(() -> TagMessages.showPrivately(event, tag));
    }

    @Test
    void doesNotCountTagsOfRepositoriesTheGuildDoesNotUse() {
        when(guildRepositories.byId(REPOSITORY)).thenReturn(Optional.empty());

        menu.onRelated(event, List.of("7"));

        verify(guildTags, never()).used(any());
        messages.verify(() -> TagMessages.showPrivately(event, tag));
    }

    @Test
    void doesNotCountInDirectMessages() {
        when(event.getGuild()).thenReturn(null);

        menu.onRelated(event, List.of("7"));

        verify(guildTags, never()).used(any());
        messages.verify(() -> TagMessages.showPrivately(event, tag));
    }

    @Test
    void unknownAndInvalidValuesAnswerNotFound() {
        menu.onRelated(event, List.of("8"));
        menu.onRelated(event, List.of("abc"));

        verify(reply, times(2)).reply("error-tag-notfound");
        verify(guildTags, never()).used(any());
        messages.verify(() -> TagMessages.showPrivately(any(), any()), never());
    }
}
