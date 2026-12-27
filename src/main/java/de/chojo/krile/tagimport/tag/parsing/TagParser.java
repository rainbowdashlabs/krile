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
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Pattern;

public class TagParser {
    public static final ObjectMapper MAPPER = YAMLMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
            .build();
    private final RawRepository tagRepository;
    private final Path filePath;
    private final FileHistory history;

    /**
     * Initializes a new instance of the TagParser class.
     *
     * @param tagRepository The RawRepository to use for tag information.
     * @param filePath      The path of the file to parse.
     */
    private TagParser(RawRepository tagRepository, Path filePath) {
        this.tagRepository = tagRepository;
        this.filePath = filePath;
        this.history = new FileHistory(tagRepository, filePath);
    }

    /**
     * Parses the given file using the RawRepository for tag information.
     *
     * @param tagRepository The RawRepository to use for tag information.
     * @param path          The path of the file to parse.
     * @return A new instance of the TagParser class.
     */
    public static TagParser parse(RawRepository tagRepository, Path path) {
        return new TagParser(tagRepository, path);
    }

    /**
     * Retrieves the FileMeta object containing metadata about the file. The file name is the path relative to the
     * directory of the Krile repository.
     *
     * @return The FileMeta object containing metadata about the file.
     * @throws ImportException If an error occurs while retrieving the file metadata.
     */
    public FileMeta fileMeta() throws ImportException {
        return new FileMeta(history.location(), history.authors(), history.created(), history.modified());
    }

    /**
     * Retrieves the content of the file's tag.
     *
     * @return The content of the file's tag.
     * @throws ImportException If an error occurs while retrieving the tag content.
     */
    public String tagContent() throws ImportException {
        return tagFile().content();
    }

    /**
     * Retrieves the metadata of the file's tag.
     *
     * @return The metadata of the file's tag.
     * @throws ParsingException If an error occurs while parsing the metadata.
     * @throws ImportException  If an error occurs while retrieving the tag metadata.
     */
    public RawTagMeta tagMeta() throws ParsingException, ImportException {
        TagFile file = tagFile();
        String id = tagRepository.tagPath().relativize(filePath).toString().replace(".md", "");
        Path name = filePath.getFileName();
        if (name == null) throw new ParsingException("The tag file %s has no name.".formatted(filePath));
        String tag = name.toString().replace(".md", "");
        return RawTagMeta.parse(file, id, tag);
    }

    /**
     * Retrieves the complete information of the file's tag.
     *
     * @return A RawTag object containing the tag metadata, file metadata, and tag content.
     * @throws ParsingException If an error occurs while parsing the tag metadata or tag content.
     * @throws ImportException  If an error occurs while retrieving the tag metadata or file metadata.
     */
    public RawTag tag() throws ParsingException, ImportException {
        return new RawTag(tagMeta(), fileMeta(), tagContent());
    }

    private TagFile tagFile() throws ImportException {
        return parseTagFile(history.content());
    }

    public static TagFile parseTagFile(String fileContent) {
        if (fileContent.startsWith("---")) {
            var split = Pattern.compile("^---$", Pattern.MULTILINE).split(fileContent);
            return new TagFile(Optional.of(split[1]), split[2].trim());
        }
        return new TagFile(Optional.empty(), fileContent);
    }
}
