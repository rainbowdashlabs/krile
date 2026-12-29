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
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.service.FieldErrors;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.TagContent;
import de.chojo.krile.service.TagLook;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.entities.FileEvent;
import de.chojo.krile.tagimport.tag.entities.FileMeta;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import de.chojo.krile.tagimport.tag.parsing.VariantText;
import de.chojo.krile.util.Texts;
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
    public static final int MAX_IMAGE = TagLook.MAX_IMAGE;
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
     * @param texts      the texts in the reader's language, for the cards
     * @return the pages of a text tag and its cards; empty for an embed or components tag
     * @throws de.chojo.krile.service.InvalidFields if a field breaks a rule
     */
    public Preview preview(Repository repository, KrileTagInput input, Texts texts) {
        KrileTagInput checked = check(repository, input).input();
        if (checked.type() != TagType.TEXT) return new Preview(List.of(), TagContent.Cards.NONE);
        boolean enhanceMarkdown = !Boolean.FALSE.equals(checked.enhanceMarkdown());
        CardMeta look = look(checked);
        return new Preview(
                TagContent.pages(checked.content(), enhanceMarkdown, look),
                TagContent.cards(
                        checked.content(),
                        enhanceMarkdown,
                        look,
                        repository.identifier().toString(),
                        texts));
    }

    /**
     * A checked tag as Discord would show it.
     *
     * @param pages the pages of its text, empty for an embed or components tag
     * @param cards the cards of a text tag shown as a card, as Components V2 JSON
     */
    public record Preview(List<String> pages, TagContent.Cards cards) {}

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
        TagLook look = TagLook.check(
                input.type(),
                image,
                content,
                input.layout(),
                input.accent(),
                input.images(),
                input.thumbnail(),
                input.steps(),
                input.defaultVariant(),
                errors);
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
                look.layout(),
                look.accent(),
                look.images(),
                look.thumbnail(),
                look.steps(),
                look.defaultVariant());
        if (!content.isBlank()) checkContent(clean, errors);
        errors.throwIfAny();
        return new Checked(clean, related.stream().map(tags::get).toList());
    }

    /**
     * How a checked tag looks on Discord.
     */
    private static CardMeta look(KrileTagInput input) {
        return new TagLook(
                        input.layout(),
                        input.accent(),
                        input.images(),
                        input.thumbnail(),
                        Boolean.TRUE.equals(input.steps()),
                        input.defaultVariant())
                .card(input.type(), input.image(), input.content());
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
        TagLayout layout = input.layout();
        return RawTagMeta.of(
                input.id(),
                input.name(),
                input.aliases(),
                input.categories(),
                input.image(),
                input.type(),
                input.enhanceMarkdown(),
                input.related(),
                layout == null ? null : layout.name(),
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
