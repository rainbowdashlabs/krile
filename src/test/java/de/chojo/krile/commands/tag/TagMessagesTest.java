/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import de.chojo.krile.data.base.BaseMeta;
import de.chojo.krile.data.base.BaseTag;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.Meta;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.tag.parsing.ComponentsContent.InvalidComponents;
import net.dv8tion.jda.api.components.MessageTopLevelComponent;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TagMessagesTest {
    private static Tag tag(List<RelatedTag> related) {
        Tag tag = mock(Tag.class);
        Meta meta = mock(Meta.class);
        TagRelated tagRelated = mock(TagRelated.class);
        when(tag.meta()).thenReturn(meta);
        when(meta.related()).thenReturn(tagRelated);
        when(tagRelated.all()).thenReturn(related);
        return tag;
    }

    @Test
    void tagsWithoutRelatedTagsGetNoMenu() {
        assertTrue(TagMessages.relatedMenu(tag(List.of())).isEmpty());
    }

    @Test
    void tagsWithRelatedTagsGetAMenu() {
        assertTrue(TagMessages.relatedMenu(tag(List.of(new RelatedTag(1, "setup", "setup"))))
                .isPresent());
    }

    private static BaseTag<BaseMeta> components(String json) {
        return new BaseTag<>("card", List.of(json), new BaseMeta(new TagMeta(null, TagType.COMPONENTS)));
    }

    @Test
    void aComponentsTagShowsItsComponentsUnchangedThenTheButtons() throws InvalidComponents {
        BaseTag<BaseMeta> tag =
                components("[{\"type\": 10, \"content\": \"Hello { name }, see error-tag-notfound :wave:\"}]");
        Button info = Button.secondary("tag_info:1", "?");

        List<MessageTopLevelComponent> plain = TagMessages.components(tag, List.of(), false);
        List<MessageTopLevelComponent> withButtons = TagMessages.components(tag, List.of(info), false);

        assertEquals(1, plain.size());
        assertEquals("Hello { name }, see error-tag-notfound :wave:", ((TextDisplay) plain.getFirst()).getContent());
        assertEquals(2, withButtons.size());
        assertEquals(List.of(info), ((ActionRow) withButtons.get(1)).getComponents());
    }

    @Test
    void theMenuOfRelatedTagsCountsAgainstTheLimitOfAComponentsTag() throws InvalidComponents {
        BaseTag<BaseMeta> tag = components(
                "[" + String.join(",", Collections.nCopies(36, "{\"type\": 10, \"content\": \"Hi\"}")) + "]");

        assertEquals(36, TagMessages.components(tag, List.of(), false).size());
        assertThrows(InvalidComponents.class, () -> TagMessages.components(tag, List.of(), true));
    }

    @Test
    void aComponentsTagThatCanNoLongerBeReadIsRefused() {
        assertThrows(InvalidComponents.class, () -> TagMessages.components(components("[]"), List.of(), false));
    }
}
