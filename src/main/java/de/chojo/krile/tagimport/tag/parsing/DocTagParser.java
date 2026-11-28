/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import de.chojo.krile.tagimport.exception.ImportException;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import tools.jackson.core.JacksonException;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the tag blocks of a documentation file, see {@link AnnotationParser}. The meta of a block is the same yaml as
 * the meta of a tag file; {@code tag} is required and {@code id} defaults to it.
 */
public class DocTagParser {
    private final FileHistory history;

    public DocTagParser(RawRepository repository, Path file) {
        this.history = new FileHistory(repository, file);
    }

    /**
     * Where the file lies, relative to the directory of the Krile repository.
     *
     * @return the relative path
     */
    public String location() {
        return history.location();
    }

    /**
     * Reads every block of the file.
     *
     * @return one tag per block, with the line of its start comment
     * @throws ParsingException when the blocks or their meta are invalid; the message gives file and line
     * @throws ImportException  when the file or its history cannot be read
     */
    public List<DocTag> tags() throws ParsingException, ImportException {
        List<AnnotationParser.Block> blocks;
        try {
            blocks = AnnotationParser.parse(history.content());
        } catch (ParsingException e) {
            throw new ParsingException("%s: %s".formatted(location(), e.getMessage()), e);
        }
        if (blocks.isEmpty()) return List.of();
        FileEvent created = history.created();
        FileEvent modified = history.modified();
        List<DocTag> tags = new ArrayList<>();
        for (AnnotationParser.Block block : blocks) {
            RawTagMeta meta = meta(block);
            FileMeta fileMeta =
                    new FileMeta(location(), history.authors(block.startLine(), block.endLine()), created, modified);
            tags.add(new DocTag(new RawTag(meta, fileMeta, block.content()), block.startLine()));
        }
        return tags;
    }

    private RawTagMeta meta(AnnotationParser.Block block) throws ParsingException {
        RawTagMeta meta;
        try {
            meta = TagParser.MAPPER.readValue(block.meta(), RawTagMeta.class);
        } catch (JacksonException e) {
            throw new ParsingException(
                    "%s:%d: invalid tag meta.%n%s".formatted(location(), block.startLine(), e.getOriginalMessage()), e);
        }
        if (meta == null || meta.tag() == null || meta.tag().isBlank()) {
            throw new ParsingException("%s:%d: the tag-start needs a tag".formatted(location(), block.startLine()));
        }
        return meta.inject(meta.tag(), meta.tag());
    }

    /**
     * A tag read from a documentation file.
     *
     * @param tag  the tag
     * @param line line of its start comment
     */
    public record DocTag(RawTag tag, int line) {}
}
