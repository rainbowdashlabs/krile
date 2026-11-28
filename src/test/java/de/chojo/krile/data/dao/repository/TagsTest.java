/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.tags.RelatedTagWarning;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static de.chojo.krile.data.dao.repository.tags.RelatedTagWarning.Reason.UNKNOWN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TagsTest extends DatabaseTest {
    private static final RawAuthor AUTHOR = new RawAuthor("Krile", "krile@example.com");

    private static RawTag tag(String id, String... related) {
        RawTagMeta meta = new RawTagMeta(id, id, List.of(), List.of(), null, TagType.TEXT, true, List.of(related));
        FileEvent event = new FileEvent(Instant.now(), AUTHOR);
        return new RawTag(meta, new FileMeta(id + ".md", List.of(AUTHOR), event, event), "Text of " + id);
    }

    private static RawRepository imported(RawTag... tags) throws ImportException, ParsingException {
        RawRepository repository = mock(RawRepository.class);
        when(repository.tags()).thenReturn(List.of(tags));
        return repository;
    }

    private static List<String> related(Repository repository, String tagId) {
        Tag tag = repository.tags().byTagId(tagId).orElseThrow();
        return tag.meta().related().all().stream().map(RelatedTag::tag).toList();
    }

    @Test
    void storesRelatedTagsInOrderAcrossTheImport() throws ImportException, ParsingException {
        Repository repository =
                data().repositories().byId(insertRepository("tags")).orElseThrow();

        List<RelatedTagWarning> warnings =
                repository.tags().update(imported(tag("install", "setup", "faq"), tag("setup", "install"), tag("faq")));

        assertTrue(warnings.isEmpty());
        assertEquals(List.of("setup", "faq"), related(repository, "install"));
        assertEquals(List.of("install"), related(repository, "setup"));
        assertTrue(related(repository, "faq").isEmpty());
    }

    @Test
    void reportsUnresolvableIdsAndKeepsTheRest() throws ImportException, ParsingException {
        Repository repository =
                data().repositories().byId(insertRepository("tags")).orElseThrow();

        List<RelatedTagWarning> warnings =
                repository.tags().update(imported(tag("install", "missing", "setup"), tag("setup")));

        assertEquals(List.of(new RelatedTagWarning("install", "missing", UNKNOWN)), warnings);
        assertEquals(List.of("setup"), related(repository, "install"));
    }

    @Test
    void tagsOfOtherRepositoriesDoNotResolve() throws ImportException, ParsingException {
        Repository other = data().repositories().byId(insertRepository("other")).orElseThrow();
        other.tags().update(imported(tag("faq")));
        Repository repository =
                data().repositories().byId(insertRepository("tags")).orElseThrow();

        List<RelatedTagWarning> warnings = repository.tags().update(imported(tag("install", "faq")));

        assertEquals(List.of(new RelatedTagWarning("install", "faq", UNKNOWN)), warnings);
    }

    @Test
    void relationsFollowTheNextImport() throws ImportException, ParsingException {
        Repository repository =
                data().repositories().byId(insertRepository("tags")).orElseThrow();
        repository.tags().update(imported(tag("install", "setup", "faq"), tag("setup"), tag("faq")));

        repository.tags().update(imported(tag("install", "faq"), tag("faq")));

        assertEquals(List.of("faq"), related(repository, "install"));
    }
}
