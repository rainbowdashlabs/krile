/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.Meta;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import org.junit.jupiter.api.Test;

import java.util.List;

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
}
