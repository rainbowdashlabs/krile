/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.tagguild;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import net.dv8tion.jda.api.entities.Guild;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TagCompletionTest extends DatabaseTest {
    private static final RawAuthor AUTHOR = new RawAuthor("Krile", "krile@example.com");

    private static RawTag tag(String id, String... aliases) {
        RawTagMeta meta = new RawTagMeta(id, id, List.of(aliases), List.of(), null, TagType.TEXT, true, List.of());
        FileEvent event = new FileEvent(Instant.now(), AUTHOR);
        return new RawTag(meta, new FileMeta(id + ".md", List.of(AUTHOR), event, event), "Text of " + id);
    }

    @Test
    void completesEveryTagOnceByItsName() throws ImportException, ParsingException {
        Repository repository =
                data().repositories().byId(insertRepository("completion")).orElseThrow();
        RawRepository imported = mock(RawRepository.class);
        when(imported.tags()).thenReturn(List.of(tag("install", "setup", "setup-guide"), tag("faq"), tag("help")));
        repository.tags().update(imported);
        Guild guild = mock(Guild.class);
        when(guild.getIdLong()).thenReturn(40L);
        TagGuild tagGuild = data().guilds().guild(guild);
        tagGuild.repositories().add(repository);

        List<String> names = tagGuild.tags().complete("").stream()
                .map(Tags.CompletedTag::name)
                .sorted()
                .toList();

        assertEquals(List.of("faq", "help", "install"), names);
    }
}
