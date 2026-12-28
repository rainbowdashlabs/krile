/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import com.google.inject.Inject;
import de.chojo.krile.data.access.TagRevisionData.Head;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import org.jspecify.annotations.Nullable;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes a repository on Krile as the files a git repository of Krile holds, so it can move to git at any time: a
 * {@code krile.yml} with its settings and one markdown file per tag below {@code tags/}, with the meta of the tag in
 * front of its content. Deleted tags and the revisions of a tag are left out, as git keeps its own history; a tag
 * deleted while the export runs is left out too.
 * <p>
 * The import reads a tag file up to the first line that holds only {@code ---} after the meta, so a tag whose content
 * holds such a line loses the rest of it when it is imported from git.
 */
public class KrileExportService {
    /**
     * The directory of the tag files in the export.
     */
    public static final String DIRECTORY = "tags";

    private static final YAMLMapper YAML = YAMLMapper.builder()
            .disable(YAMLWriteFeature.WRITE_DOC_START_MARKER)
            .build();

    private final KrileTagService tags;

    @Inject
    public KrileExportService(KrileTagService tags) {
        this.tags = tags;
    }

    /**
     * The name of the file an export is downloaded as.
     *
     * @param repository the repository
     * @return the file name, such as {@code krile-docs.zip}
     */
    public static String fileName(Repository repository) {
        return "%s-%s.zip"
                .formatted(
                        repository.identifier().user(), repository.identifier().repo());
    }

    /**
     * Exports a repository on Krile.
     *
     * @param repository the repository
     * @return the zip archive
     * @throws Refusal {@link RefusalCode#NOT_FOUND} for a repository that does not live on Krile
     */
    public byte[] export(Repository repository) {
        KrileRepositoryService.requireKrile(repository);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            write(zip, "krile.yml", configuration(KrileRepositorySettings.of(repository)));
            for (Head head : tags.list(repository)) {
                if (head.deleted()) continue;
                Optional<KrileTagInput> tag = current(repository, head.tagKey());
                if (tag.isPresent()) write(zip, DIRECTORY + "/" + tag.get().id() + ".md", tagFile(tag.get()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private Optional<KrileTagInput> current(Repository repository, String tagKey) {
        try {
            return Optional.of(tags.get(repository, tagKey).tag());
        } catch (Refusal refusal) {
            if (refusal.code() == RefusalCode.NOT_FOUND) return Optional.empty();
            throw refusal;
        }
    }

    private static void write(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /**
     * The {@code krile.yml} of a repository's settings. The tags lie in {@link #DIRECTORY}; owners and the report server
     * are written as numbers, as the import reads them.
     *
     * @param settings the settings
     * @return the content of the file
     */
    static String configuration(KrileRepositorySettings settings) {
        Map<String, Object> config = new LinkedHashMap<>();
        putIfPresent(config, "name", settings.name());
        putIfPresent(config, "description", settings.description());
        if (!settings.categories().isEmpty()) config.put("category", settings.categories());
        config.put("visibility", settings.visibility().name().toLowerCase(Locale.ROOT));
        putIfPresent(config, "language", settings.language());
        config.put("directory", DIRECTORY);
        if (!settings.owners().isEmpty()) {
            config.put("owners", settings.owners().stream().map(Long::parseLong).toList());
        }
        if (settings.guild() != null) config.put("guild", Long.parseLong(settings.guild()));
        putIfPresent(config, "invite", settings.invite());
        return YAML.writeValueAsString(config);
    }

    /**
     * The markdown file of a tag: its meta between two lines of {@code ---}, then its content.
     *
     * @param tag the tag
     * @return the content of the file
     */
    static String tagFile(KrileTagInput tag) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("id", tag.id());
        meta.put("tag", tag.name());
        if (!tag.aliases().isEmpty()) meta.put("alias", tag.aliases());
        if (!tag.categories().isEmpty()) meta.put("category", tag.categories());
        putIfPresent(meta, "image", tag.image());
        meta.put("type", tag.type().name());
        if (Boolean.FALSE.equals(tag.enhanceMarkdown())) meta.put("enhanceMarkdown", false);
        if (!tag.related().isEmpty()) meta.put("related", tag.related());
        if (tag.layout() == TagLayout.CARD) meta.put("layout", "card");
        putIfPresent(meta, "accent", tag.accent());
        if (!tag.images().isEmpty())
            meta.put(
                    "images",
                    tag.images().stream().map(KrileExportService::image).toList());
        putIfPresent(meta, "thumbnail", tag.thumbnail());
        if (Boolean.TRUE.equals(tag.steps())) meta.put("steps", true);
        putIfPresent(meta, "default", tag.defaultVariant());
        return "---\n" + YAML.writeValueAsString(meta) + "---\n" + tag.content() + "\n";
    }

    private static Object image(GalleryImage image) {
        if (image.description() == null) return image.url();
        Map<String, Object> written = new LinkedHashMap<>();
        written.put("url", image.url());
        written.put("description", image.description());
        return written;
    }

    private static void putIfPresent(Map<String, Object> map, String key, @Nullable String value) {
        if (value != null && !value.isBlank()) map.put(key, value);
    }
}
