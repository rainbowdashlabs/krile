/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import com.google.inject.Inject;
import de.chojo.krile.data.Transactions;
import de.chojo.krile.data.access.AuthorData;
import de.chojo.krile.data.access.TagRevisionData;
import de.chojo.krile.data.access.TagRevisionData.Head;
import de.chojo.krile.data.access.TagRevisionData.Revision;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.service.FieldErrors;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.TagContent;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import de.chojo.krile.tagimport.tag.parsing.VariantText;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Creates, changes, deletes and restores the tags of repositories that live on Krile.
 *
 * <p>
 * Every save is a revision. A save writes the revision, the tag in the tables the git import fills and the time of the
 * change of the repository in one transaction, so guilds see the change at once, and then updates the tag commands of
 * the guilds using the repository. Its input keeps the rules of the git import, which this service checks per field:
 * at most 25 aliases, categories and related tags, related tags of the same repository, text that splits into at most
 * {@value #MAX_PAGES} pages and embed messages Discord accepts.
 */
public class KrileTagService {
    public static final Pattern TAG_ID = Pattern.compile("[a-z0-9_-]{1,64}");
    public static final int MAX_NAME = 100;
    public static final int MAX_ENTRIES = 25;
    public static final int MAX_IMAGE = GalleryImage.MAX_URL;
    public static final int MAX_PAGES = 25;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final TagRevisionData revisions;
    private final AuthorData authors;
    private final TagCommandService tagCommands;

    @Inject
    public KrileTagService(TagRevisionData revisions, AuthorData authors, TagCommandService tagCommands) {
        this.revisions = revisions;
        this.authors = authors;
        this.tagCommands = tagCommands;
    }

    /**
     * The latest revision of every tag the repository ever had, deleted ones included, so they can be restored.
     *
     * @param repository the repository
     * @return the latest revisions
     */
    public List<Head> list(Repository repository) {
        return revisions.heads(repository.id());
    }

    /**
     * A tag as it is now: its latest revision, with the related tags it has now, which lack those deleted since.
     *
     * @param repository the repository
     * @param tagKey     the id of the tag
     * @return the tag
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the repository has no such tag
     */
    public KrileTagState get(Repository repository, String tagKey) {
        Revision latest = revisions
                .latest(repository.id(), tagKey)
                .filter(revision -> !revision.deleted())
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
        KrileTagInput stored = snapshot(repository, tagKey, latest.revision());
        List<String> related = repository.tags().byTagId(tagKey).stream()
                .flatMap(tag -> tag.meta().related().all().stream())
                .map(RelatedTag::tagId)
                .toList();
        return new KrileTagState(latest.revision(), stored.withRelated(related));
    }

    /**
     * Every revision of a tag, the latest first, including those of a deleted tag.
     *
     * @param repository the repository
     * @param tagKey     the id of the tag
     * @return the revisions
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the tag never had one
     */
    public List<Revision> revisions(Repository repository, String tagKey) {
        List<Revision> all = revisions.all(repository.id(), tagKey);
        if (all.isEmpty()) throw new Refusal(RefusalCode.NOT_FOUND);
        return all;
    }

    /**
     * A tag as one of its revisions stored it.
     *
     * @param repository the repository
     * @param tagKey     the id of the tag
     * @param revision   the number of the revision
     * @return the tag at that revision
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the tag has no such revision
     */
    public KrileTagState revision(Repository repository, String tagKey, int revision) {
        return new KrileTagState(revision, snapshot(repository, tagKey, revision));
    }

    /**
     * Creates a tag. An id whose tag was deleted may be used again and continues its revisions.
     *
     * @param repository the repository
     * @param editor     the user who saves it
     * @param input      the tag
     * @return the tag at its new revision
     * @throws de.chojo.krile.service.InvalidFields if a field breaks its rules, an id already in use included
     */
    public KrileTagState create(Repository repository, Editor editor, KrileTagInput input) {
        return save(repository, editor, input.id(), () -> input, Expected.NEW);
    }

    /**
     * Changes a tag.
     *
     * @param repository   the repository
     * @param editor       the user who saves it
     * @param tagKey       the id of the tag; the id in the input must be the same
     * @param baseRevision the revision the change starts from, which must still be the latest
     * @param input        the tag
     * @return the tag at its new revision
     * @throws de.chojo.krile.service.InvalidFields if a field breaks its rules
     * @throws Refusal                              {@link RefusalCode#NOT_FOUND} if the repository has no such tag,
     *                                              {@link RefusalCode#TAG_CHANGED} if it was saved since the base
     *                                              revision
     */
    public KrileTagState update(
            Repository repository, Editor editor, String tagKey, int baseRevision, KrileTagInput input) {
        if (!tagKey.equals(input.id())) throw FieldErrors.single("id", FieldErrors.IMMUTABLE);
        return save(repository, editor, tagKey, () -> input, Expected.at(baseRevision));
    }

    /**
     * Saves a revision again as the latest one, which also brings back a deleted tag. Related tags that no longer
     * exist are left out, as the stored tag lost them when they were deleted.
     *
     * @param repository the repository
     * @param editor     the user who restores it
     * @param tagKey     the id of the tag
     * @param revision   the number of the revision
     * @return the tag at its new revision
     * @throws de.chojo.krile.service.InvalidFields if the revision no longer keeps the rules of now
     * @throws Refusal                              {@link RefusalCode#NOT_FOUND} if the tag has no such revision
     */
    public KrileTagState restore(Repository repository, Editor editor, String tagKey, int revision) {
        return save(
                repository,
                editor,
                tagKey,
                () -> restorable(repository, snapshot(repository, tagKey, revision)),
                Expected.ANY);
    }

    /**
     * Deletes a tag and keeps its revisions, with a last one that marks the deletion.
     *
     * @param repository the repository
     * @param editor     the user who deletes it
     * @param tagKey     the id of the tag
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the repository has no such tag
     */
    public void delete(Repository repository, Editor editor, String tagKey) {
        delete(repository, editor, tagKey, null);
    }

    /**
     * Deletes a tag at the revision it was last seen at, and keeps its revisions, with a last one that marks the
     * deletion.
     *
     * @param repository   the repository
     * @param editor       the user who deletes it
     * @param tagKey       the id of the tag
     * @param seenRevision the revision the deletion was decided on, which must still be the latest; null for any
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the repository has no such tag, {@link RefusalCode#TAG_CHANGED}
     *                 if it was saved since the seen revision
     */
    public void delete(Repository repository, Editor editor, String tagKey, @Nullable Integer seenRevision) {
        Transactions.inTransaction(() -> {
            revisions.lock(repository.id(), tagKey);
            Tag tag = repository.tags().byTagId(tagKey).orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
            Revision latest = revisions
                    .latest(repository.id(), tagKey)
                    .filter(revision -> !revision.deleted())
                    .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
            if (seenRevision != null && latest.revision() != seenRevision) throw new Refusal(RefusalCode.TAG_CHANGED);
            String snapshot = revisions
                    .snapshot(repository.id(), tagKey, latest.revision())
                    .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
            authors.getOrCreate(RawAuthor.user(editor.userId(), editor.name()));
            revisions.add(repository.id(), null, tagKey, latest.revision() + 1, snapshot, editor.userId(), true);
            tag.delete();
            repository.data().changed();
            return null;
        });
        tagCommands.repositoriesUpdated(List.of(repository.id()));
    }

    private KrileTagState save(
            Repository repository, Editor editor, String tagKey, Supplier<KrileTagInput> input, Expected expected) {
        KrileTagState state = Transactions.inTransaction(() -> {
            revisions.lock(repository.id(), tagKey);
            Revision latest = revisions.latest(repository.id(), tagKey).orElse(null);
            expected.check(latest);
            Checked checked = check(repository, input.get());
            String snapshot = JSON.writeValueAsString(checked.input());
            List<Revision> history = revisions.all(repository.id(), tagKey);
            RawTag raw = checked.raw(fileMeta(history, editor));
            Tag tag = repository.tags().create(raw).orElseThrow(() -> new Refusal(RefusalCode.INTERNAL));
            tag.update(raw);
            tag.meta().related().replace(checked.related());
            int number = latest == null ? 1 : latest.revision() + 1;
            revisions.add(repository.id(), tag.id(), tagKey, number, snapshot, editor.userId(), false);
            repository.data().changed();
            return new KrileTagState(number, checked.input());
        });
        tagCommands.repositoriesUpdated(List.of(repository.id()));
        return state;
    }

    private static FileMeta fileMeta(List<Revision> history, Editor editor) {
        Instant now = Instant.now();
        RawAuthor self = RawAuthor.user(editor.userId(), editor.name());
        Map<Long, RawAuthor> authors = new LinkedHashMap<>();
        for (Revision revision : history.reversed()) {
            String name = revision.authorName() == null ? String.valueOf(revision.authorId()) : revision.authorName();
            authors.putIfAbsent(revision.authorId(), RawAuthor.user(revision.authorId(), name));
        }
        authors.put(editor.userId(), self);
        FileEvent created = history.isEmpty()
                ? new FileEvent(now, self)
                : new FileEvent(
                        history.getLast().created(),
                        authors.get(history.getLast().authorId()));
        return new FileMeta("", List.copyOf(authors.values()), created, new FileEvent(now, self));
    }

    private KrileTagInput snapshot(Repository repository, String tagKey, int revision) {
        String json = revisions
                .snapshot(repository.id(), tagKey, revision)
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
        return JSON.readValue(json, KrileTagInput.class);
    }

    /**
     * Checks a tag as a save would, without saving it, and splits its text into the pages Discord shows.
     *
     * @param repository the repository
     * @param input      the tag
     * @return the pages of a text tag; empty for an embed or components tag
     * @throws de.chojo.krile.service.InvalidFields if a field breaks a rule
     */
    public List<String> preview(Repository repository, KrileTagInput input) {
        KrileTagInput checked = check(repository, input).input();
        if (checked.type() != TagType.TEXT) return List.of();
        return TagContent.pages(checked.content(), !Boolean.FALSE.equals(checked.enhanceMarkdown()), look(checked));
    }

    /**
     * Checks a tag as a save would, without saving it.
     *
     * @param repository the repository
     * @param input      the tag
     * @return the tag with its fields cleaned as a save stores them
     * @throws de.chojo.krile.service.InvalidFields if a field breaks a rule
     */
    public KrileTagInput validate(Repository repository, KrileTagInput input) {
        return check(repository, input).input();
    }

    /**
     * A tag without the related tags its repository no longer has, as they are dropped when a tag is deleted.
     *
     * @param repository the repository
     * @param input      the tag
     * @return the tag with only the related tags that still exist
     */
    public KrileTagInput withExistingRelated(Repository repository, KrileTagInput input) {
        return restorable(repository, input);
    }

    private static KrileTagInput restorable(Repository repository, KrileTagInput stored) {
        Map<String, Integer> tags = repository.tags().ids();
        return stored.withRelated(
                stored.related().stream().filter(tags::containsKey).toList());
    }

    private static Checked check(Repository repository, KrileTagInput input) {
        FieldErrors errors = new FieldErrors();
        String id = errors.matching("id", input.id(), TAG_ID);
        String name = errors.required("name", input.name(), MAX_NAME);
        List<String> aliases = errors.names("aliases", input.aliases(), MAX_ENTRIES, MAX_NAME);
        for (int i = 0; i < aliases.size(); i++) {
            if (aliases.get(i).equalsIgnoreCase(name))
                errors.add(FieldErrors.entry("aliases", i), FieldErrors.DUPLICATE);
        }
        List<String> categories = errors.names("categories", input.categories(), MAX_ENTRIES, MAX_NAME);
        String image = errors.httpsUrl("image", input.image(), MAX_IMAGE);
        Map<String, Integer> tags = repository.tags().ids();
        List<String> related = related(input.related(), id, tags, errors);
        String content = input.content() == null ? "" : input.content();
        if (content.isBlank()) errors.add("content", FieldErrors.REQUIRED);
        String accent = accent(input.accent(), errors);
        List<GalleryImage> images = images(input.images(), errors);
        String thumbnail = errors.httpsUrl("thumbnail", input.thumbnail(), MAX_IMAGE);
        boolean steps = Boolean.TRUE.equals(input.steps());
        boolean variants = input.type() == TagType.TEXT && VariantText.has(content);
        TagLayout layout = layout(input, accent, images, thumbnail, steps, variants, errors);
        if (steps && variants) errors.add("steps", FieldErrors.NOT_WITH_VARIANTS);
        String defaultVariant = defaultVariant(input.defaultVariant(), content, variants, errors);
        if (layout == TagLayout.CARD && image != null && !images.isEmpty()) {
            errors.add("images", FieldErrors.NOT_WITH_IMAGE);
        }
        KrileTagInput clean = new KrileTagInput(
                id,
                name,
                aliases,
                categories,
                input.type(),
                image,
                input.enhanceMarkdown(),
                related,
                content,
                layout,
                accent,
                images,
                thumbnail,
                layout == TagLayout.CARD && steps,
                defaultVariant);
        if (!content.isBlank()) checkContent(clean, errors);
        errors.throwIfAny();
        return new Checked(clean, related.stream().map(tags::get).toList());
    }

    /**
     * The variant a tag shows first, which must be one the content marks.
     */
    private static @Nullable String defaultVariant(
            @Nullable String written, String content, boolean variants, FieldErrors errors) {
        String name = errors.optional("defaultVariant", written, VariantText.MAX_NAME);
        if (name == null) return null;
        if (!variants || !marksVariant(content, name)) errors.add("defaultVariant", FieldErrors.UNKNOWN_VARIANT);
        return name;
    }

    private static boolean marksVariant(String content, String name) {
        try {
            return VariantText.parse(content).indexOf(name) >= 0;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private static @Nullable String accent(@Nullable String accent, FieldErrors errors) {
        if (accent == null || accent.isBlank()) return null;
        try {
            return CardMeta.hex(CardMeta.colour(accent));
        } catch (IllegalArgumentException e) {
            errors.add("accent", FieldErrors.INVALID_FORMAT);
            return null;
        }
    }

    private static List<GalleryImage> images(List<GalleryImage> images, FieldErrors errors) {
        if (images.size() > GalleryImage.MAX_IMAGES) errors.add("images", FieldErrors.TOO_MANY);
        List<GalleryImage> checked = new ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            String field = FieldErrors.entry("images", i);
            GalleryImage image = images.get(i);
            if (image == null) {
                errors.add(field, FieldErrors.REQUIRED);
                continue;
            }
            String url = errors.httpsUrl(field + ".url", image.url(), MAX_IMAGE);
            if (url == null && (image.url() == null || image.url().isBlank())) {
                errors.add(field + ".url", FieldErrors.REQUIRED);
            }
            String description =
                    errors.optional(field + ".description", image.description(), GalleryImage.MAX_DESCRIPTION);
            if (url != null) checked.add(new GalleryImage(url, description));
        }
        return List.copyOf(checked);
    }

    /**
     * The layout a tag is stored with: a card when it asks for one or sets an accent colour, a gallery, a thumbnail or steps,
     * otherwise none, so a plain tag is stored as before. A card is only possible for a text tag, and each of these
     * needs one.
     */
    private static @Nullable TagLayout layout(
            KrileTagInput input,
            @Nullable String accent,
            List<GalleryImage> images,
            @Nullable String thumbnail,
            boolean steps,
            boolean variants,
            FieldErrors errors) {
        List<String> features = new ArrayList<>();
        if (accent != null) features.add("accent");
        if (!images.isEmpty()) features.add("images");
        if (thumbnail != null) features.add("thumbnail");
        if (steps) features.add("steps");
        if (variants) features.add("content");
        if (input.layout() == TagLayout.PLAIN) {
            features.forEach(field -> errors.add(field, FieldErrors.NEEDS_CARD));
            return null;
        }
        boolean card = input.layout() == TagLayout.CARD || !features.isEmpty();
        if (!card) return null;
        if (input.type() != TagType.TEXT) {
            if (input.layout() == TagLayout.CARD) errors.add("layout", FieldErrors.TEXT_ONLY);
            features.forEach(field -> errors.add(field, FieldErrors.TEXT_ONLY));
            return null;
        }
        return TagLayout.CARD;
    }

    private static @Nullable String layoutName(@Nullable TagLayout layout) {
        return layout == null ? null : layout.name();
    }

    /**
     * How a tag looks, resolved as the import resolves a tag file. A tag whose look breaks a rule has the field errors
     * for it already, so it is checked as a card without images, or as plain text.
     */
    private static CardMeta look(KrileTagInput input) {
        try {
            return CardMeta.resolve(
                    input.type(),
                    layoutName(input.layout()),
                    input.accent(),
                    input.image(),
                    input.images(),
                    input.thumbnail(),
                    Boolean.TRUE.equals(input.steps()),
                    input.type() == TagType.TEXT && VariantText.has(input.content()),
                    input.defaultVariant());
        } catch (IllegalArgumentException e) {
            return input.layout() == TagLayout.CARD ? new CardMeta(TagLayout.CARD, null) : CardMeta.PLAIN;
        }
    }

    private static List<String> related(
            List<String> related, String id, Map<String, Integer> tags, FieldErrors errors) {
        if (related.size() > RawTagMeta.MAX_RELATED) errors.add("related", FieldErrors.TOO_MANY);
        Set<String> seen = new HashSet<>();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < related.size(); i++) {
            String field = FieldErrors.entry("related", i);
            String relatedId = related.get(i);
            if (relatedId == null || relatedId.isBlank()) {
                errors.add(field, FieldErrors.REQUIRED);
            } else if (relatedId.equals(id)) {
                errors.add(field, FieldErrors.SELF);
            } else if (!tags.containsKey(relatedId)) {
                errors.add(field, FieldErrors.UNKNOWN_TAG);
            } else if (!seen.add(relatedId.toLowerCase(Locale.ROOT))) {
                errors.add(field, FieldErrors.DUPLICATE);
            } else {
                ids.add(relatedId);
            }
        }
        return ids;
    }

    private static void checkContent(KrileTagInput input, FieldErrors errors) {
        TagContent.Checked checked = TagContent.check(
                input.type(),
                input.content(),
                !Boolean.FALSE.equals(input.enhanceMarkdown()),
                !input.related().isEmpty(),
                look(input));
        checked.errors().forEach(errors::add);
        if (input.type() == TagType.TEXT && checked.pages().size() > MAX_PAGES) {
            errors.add("content", FieldErrors.TOO_LONG);
        }
    }

    private static RawTagMeta meta(KrileTagInput input) {
        return RawTagMeta.of(
                input.id(),
                input.name(),
                input.aliases(),
                input.categories(),
                input.image(),
                input.type(),
                input.enhanceMarkdown(),
                input.related(),
                layoutName(input.layout()),
                input.accent(),
                input.images(),
                input.thumbnail(),
                Boolean.TRUE.equals(input.steps()),
                input.type() == TagType.TEXT && VariantText.has(input.content()),
                input.defaultVariant());
    }

    /**
     * The user who saves a change.
     *
     * @param userId the id of the user
     * @param name   the name of the user now
     */
    public record Editor(long userId, String name) {}

    private record Checked(KrileTagInput input, List<Integer> related) {
        RawTag raw(FileMeta fileMeta) {
            return new RawTag(meta(input), fileMeta, input.content());
        }
    }

    private record Expected(@Nullable Integer revision, boolean fresh) {
        static final Expected NEW = new Expected(null, true);
        static final Expected ANY = new Expected(null, false);

        static Expected at(int revision) {
            return new Expected(revision, false);
        }

        void check(@Nullable Revision latest) {
            if (fresh) {
                if (latest != null && !latest.deleted()) throw FieldErrors.single("id", FieldErrors.TAKEN);
                return;
            }
            if (revision == null) return;
            if (latest == null || latest.deleted()) throw new Refusal(RefusalCode.NOT_FOUND);
            if (latest.revision() != revision) throw new Refusal(RefusalCode.TAG_CHANGED);
        }
    }
}
