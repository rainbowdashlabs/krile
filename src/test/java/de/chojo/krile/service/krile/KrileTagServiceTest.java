/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.TagRevisionData;
import de.chojo.krile.data.access.TagRevisionData.Head;
import de.chojo.krile.data.access.TagRevisionData.Revision;
import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.Author;
import de.chojo.krile.data.dao.Category;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.service.InvalidFields;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.krile.KrileTagService.Editor;
import de.chojo.krile.tagimport.tag.entities.RawTagMeta;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static de.chojo.sadu.queries.converter.StandardValueConverter.INSTANT_TIMESTAMP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class KrileTagServiceTest extends DatabaseTest {
    private static final Editor ALICE = new Editor(111111111111111111L, "Alice");
    private static final Editor BOB = new Editor(222222222222222222L, "Bob");
    private final TagRevisionData revisions = new TagRevisionData();
    private TagCommandService tagCommands;
    private KrileTagService service;
    private Repository repository;

    @BeforeEach
    void setUp() {
        tagCommands = mock(TagCommandService.class);
        service = new KrileTagService(revisions, data().authors(), tagCommands);
        repository = data().repositories()
                .byId(insertKrileRepository("krile", "docs"))
                .orElseThrow();
    }

    private static KrileTagInput tag(String id, String content, String... related) {
        return new KrileTagInput(
                id, "Name " + id, List.of(), List.of(), TagType.TEXT, null, true, List.of(related), content);
    }

    private Tag stored(String id) {
        return repository.tags().byTagId(id).orElseThrow();
    }

    private static Map<String, String> fields(Runnable action) {
        return assertThrows(InvalidFields.class, action::run).fields();
    }

    private static RefusalCode refused(Runnable action) {
        return assertThrows(Refusal.class, action::run).code();
    }

    @Test
    void createsATagWithItsFirstRevision() {
        query("UPDATE repository_data SET updated = ? WHERE repository_id = ?")
                .single(call().bind(Instant.EPOCH, INSTANT_TIMESTAMP).bind(repository.id()))
                .update();
        KrileTagInput input = new KrileTagInput(
                "install",
                "Install",
                List.of("setup"),
                List.of("Help"),
                TagType.TEXT,
                "https://krile.example/install.png",
                true,
                List.of(),
                "Run **it**.");

        KrileTagState state = service.create(repository, ALICE, input);

        assertEquals(1, state.revision());
        assertEquals(input, state.tag());
        Tag tag = stored("install");
        assertEquals("Install", tag.tag());
        assertEquals(List.of("setup"), tag.meta().aliases().all());
        assertEquals(
                List.of("help"),
                tag.meta().categories().all().stream().map(Category::name).toList());
        assertEquals("https://krile.example/install.png", tag.meta().tagMeta().image());
        assertEquals("Run **it**.", tag.paged().getFirst());
        Author author = tag.meta().fileMeta().created().who();
        assertEquals(ALICE.userId(), author.userId());
        assertEquals("Alice", author.name());
        assertNull(author.mail());
        assertEquals(state, service.get(repository, "install"));
        assertTrue(repository.data().get().updated().isAfter(Instant.EPOCH));
        verify(tagCommands).repositoriesUpdated(List.of(repository.id()));
    }

    @Test
    void aChangeStartsFromTheLatestRevision() {
        service.create(repository, ALICE, tag("install", "First"));

        KrileTagState changed = service.update(repository, BOB, "install", 1, tag("install", "Second"));

        assertEquals(2, changed.revision());
        Tag tag = stored("install");
        assertEquals("Second", tag.paged().getFirst());
        assertEquals(ALICE.userId(), tag.meta().fileMeta().created().who().userId());
        assertEquals(BOB.userId(), tag.meta().fileMeta().modified().who().userId());
        assertEquals(
                List.of(ALICE.userId(), BOB.userId()),
                tag.meta().tagAuthors().all().stream()
                        .map(Author::userId)
                        .sorted()
                        .toList());
        assertEquals(
                RefusalCode.TAG_CHANGED,
                refused(() -> service.update(repository, ALICE, "install", 1, tag("install", "Third"))));
        assertEquals("Second", stored("install").paged().getFirst());
        assertEquals(
                List.of(2, 1),
                service.revisions(repository, "install").stream()
                        .map(Revision::revision)
                        .toList());
        assertEquals("First", service.revision(repository, "install", 1).tag().content());
    }

    @Test
    void anIdIsTakenWhileItsTagExistsAndNeverChanges() {
        service.create(repository, ALICE, tag("install", "First"));

        assertEquals(Map.of("id", "taken"), fields(() -> service.create(repository, ALICE, tag("install", "Again"))));
        assertEquals(
                Map.of("id", "immutable"),
                fields(() -> service.update(repository, ALICE, "install", 1, tag("setup", "Moved"))));
        assertEquals(
                RefusalCode.NOT_FOUND,
                refused(() -> service.update(repository, ALICE, "missing", 1, tag("missing", "None"))));
    }

    @Test
    void relatedTagsResolveWithinTheRepository() {
        service.create(repository, ALICE, tag("install", "Install"));
        service.create(repository, ALICE, tag("faq", "FAQ", "install"));

        assertEquals(
                List.of("install"),
                stored("faq").meta().related().all().stream()
                        .map(RelatedTag::tagId)
                        .toList());
        assertEquals(
                Map.of("related.0", "self", "related.1", "unknown-tag", "related.3", "duplicate"),
                fields(() -> service.create(
                        repository, ALICE, tag("guide", "Guide", "guide", "gone", "install", "install"))));
        assertTrue(repository.tags().byTagId("guide").isEmpty());
    }

    @Test
    void checksTheFieldsAsTheImportDoes() {
        KrileTagInput input = new KrileTagInput(
                "Not An Id",
                " ",
                Collections.nCopies(26, "alias"),
                List.of(),
                TagType.TEXT,
                "http://krile.example/image.png",
                true,
                Collections.nCopies(26, "install"),
                "");

        Map<String, String> fields = fields(() -> service.create(repository, ALICE, input));

        assertEquals("invalid-format", fields.get("id"));
        assertEquals("required", fields.get("name"));
        assertEquals("too-many", fields.get("aliases"));
        assertEquals("duplicate", fields.get("aliases.1"));
        assertEquals("not-https", fields.get("image"));
        assertEquals("too-many", fields.get("related"));
        assertEquals("required", fields.get("content"));
    }

    @Test
    void anAliasMustDifferFromTheName() {
        KrileTagInput input = new KrileTagInput(
                "install", "Install", List.of("install"), List.of(), TagType.TEXT, null, true, List.of(), "Text");

        assertEquals(Map.of("aliases.0", "duplicate"), fields(() -> service.create(repository, ALICE, input)));
    }

    @Test
    void textSplitsIntoAtMost25Pages() {
        String pages = String.join(
                "<new_page>", IntStream.range(0, 26).mapToObj(i -> "Page " + i).toList());

        assertEquals(
                Map.of("content", "too-long"), fields(() -> service.create(repository, ALICE, tag("long", pages))));
        service.create(repository, ALICE, tag("short", pages.substring(0, pages.lastIndexOf("<new_page>"))));
        assertEquals(25, stored("short").paged().size());
    }

    @Test
    void anEmbedMustBeAMessageDiscordAccepts() {
        assertEquals(
                Map.of("content", "invalid-embed"), fields(() -> service.create(repository, ALICE, embed("not json"))));
        assertEquals(Map.of("content", "invalid-embed"), fields(() -> service.create(repository, ALICE, embed("{}"))));
        String eleven = "{\"embeds\": [" + String.join(",", Collections.nCopies(11, "{\"title\": \"T\"}")) + "]}";
        assertEquals(Map.of("content", "too-many"), fields(() -> service.create(repository, ALICE, embed(eleven))));

        service.create(repository, ALICE, embed("{\"content\": \"Hi\", \"embeds\": [{\"title\": \"Install\"}]}"));
        Tag tag = stored("card");
        assertEquals("Hi", tag.text());
        assertEquals("Install", tag.embeds().getFirst().getTitle());
    }

    @Test
    void componentsMustBeOnesKrileCanShow() {
        String button =
                "[{\"type\": 1, \"components\": [{\"type\": 2, \"style\": 1, \"label\": \"A\", \"custom_id\": \"a\"}]}]";
        String many = "[" + String.join(",", Collections.nCopies(38, "{\"type\": 10, \"content\": \"Hi\"}")) + "]";
        assertEquals(
                Map.of("content", "invalid-components"),
                fields(() -> service.create(repository, ALICE, components(button))));
        assertEquals(Map.of("content", "too-many"), fields(() -> service.create(repository, ALICE, components(many))));

        service.create(repository, ALICE, components("[{\"type\": 10, \"content\": \"Hello\"}]"));
        assertEquals("Hello", stored("card").text());
    }

    private static KrileTagInput components(String json) {
        return new KrileTagInput("card", "Card", List.of(), List.of(), TagType.COMPONENTS, null, true, List.of(), json);
    }

    private static KrileTagInput embed(String json) {
        return new KrileTagInput("card", "Card", List.of(), List.of(), TagType.EMBED, null, true, List.of(), json);
    }

    @Test
    void aDeletedTagKeepsItsRevisionsAndCanBeRestored() {
        service.create(repository, ALICE, tag("install", "First"));
        service.update(repository, ALICE, "install", 1, tag("install", "Second"));

        service.delete(repository, BOB, "install");

        assertTrue(repository.tags().byTagId("install").isEmpty());
        assertEquals(RefusalCode.NOT_FOUND, refused(() -> service.get(repository, "install")));
        assertEquals(RefusalCode.NOT_FOUND, refused(() -> service.delete(repository, BOB, "install")));
        Revision deletion = service.revisions(repository, "install").getFirst();
        assertEquals(3, deletion.revision());
        assertTrue(deletion.deleted());
        assertEquals("Bob", deletion.authorName());
        assertEquals(
                List.of(true),
                service.list(repository).stream().map(Head::deleted).toList());

        KrileTagState restored = service.restore(repository, ALICE, "install", 1);

        assertEquals(4, restored.revision());
        assertEquals("First", stored("install").paged().getFirst());
        assertEquals(
                List.of(false),
                service.list(repository).stream().map(Head::deleted).toList());
        verify(tagCommands, times(4)).repositoriesUpdated(List.of(repository.id()));
    }

    @Test
    void aRestoreLeavesOutRelatedTagsThatAreGone() {
        service.create(repository, ALICE, tag("install", "Install"));
        service.create(repository, ALICE, tag("setup", "Setup"));
        service.create(repository, ALICE, tag("faq", "FAQ", "install", "setup"));
        service.delete(repository, ALICE, "install");

        KrileTagState restored = service.restore(repository, ALICE, "faq", 1);

        assertEquals(List.of("setup"), restored.tag().related());
        assertEquals(List.of("setup"), service.get(repository, "faq").tag().related());
        assertEquals(RefusalCode.NOT_FOUND, refused(() -> service.restore(repository, ALICE, "faq", 9)));
    }

    @Test
    void aTagShowsTheRelatedTagsItHasNow() {
        service.create(repository, ALICE, tag("install", "Install"));
        service.create(repository, ALICE, tag("faq", "FAQ", "install"));

        service.delete(repository, ALICE, "install");
        assertEquals(List.of(), service.get(repository, "faq").tag().related());
        service.update(
                repository, ALICE, "faq", 1, service.get(repository, "faq").tag());

        service.restore(repository, ALICE, "install", 1);
        assertEquals(List.of(), service.get(repository, "faq").tag().related());
        assertEquals(
                List.of("install"), service.revision(repository, "faq", 1).tag().related());
    }

    @Test
    void tooManyRelatedTagsAreAFieldError() {
        String[] related = new String[RawTagMeta.MAX_RELATED + 1];
        for (int i = 0; i < related.length; i++) {
            related[i] = "tag-" + i;
            service.create(repository, ALICE, tag(related[i], "Text " + i));
        }

        Map<String, String> fields = fields(() -> service.create(repository, ALICE, tag("faq", "FAQ", related)));

        assertEquals(Map.of("related", "too-many"), fields);
    }

    @Test
    void aMissingEnhanceMarkdownIsTrueAsInTheImport() {
        KrileTagInput input = new KrileTagInput("install", "Install", null, null, null, null, null, null, "Install it");

        assertTrue(input.enhanceMarkdown());
        assertEquals(List.of(), input.aliases());
    }

    @Test
    void listsEveryTagAtItsLatestRevision() {
        service.create(repository, ALICE, tag("install", "Install"));
        service.create(repository, ALICE, tag("faq", "FAQ"));
        service.update(repository, ALICE, "faq", 1, tag("faq", "More"));

        List<Head> heads = service.list(repository);

        assertEquals(List.of("faq", "install"), heads.stream().map(Head::tagKey).toList());
        assertEquals(List.of(2, 1), heads.stream().map(Head::revision).toList());
        assertEquals("Name faq", heads.getFirst().name());
        assertEquals("TEXT", heads.getFirst().type());
        assertFalse(heads.getFirst().deleted());
    }

    private static KrileTagInput card(TagType type, @Nullable TagLayout layout, @Nullable String accent) {
        return new KrileTagInput(
                "card", "Card", List.of(), List.of(), type, null, true, List.of(), "Hello", layout, accent);
    }

    @Test
    void aCardIsStoredWithItsAccentColour() {
        service.create(repository, ALICE, card(TagType.TEXT, TagLayout.CARD, "#7F5AF0"));

        CardMeta stored = stored("card").meta().tagMeta().card();
        assertEquals(new CardMeta(TagLayout.CARD, 0x7f5af0), stored);
        assertEquals("#7f5af0", service.get(repository, "card").tag().accent());
    }

    @Test
    void anAccentColourAloneAsksForACard() {
        service.create(repository, ALICE, card(TagType.TEXT, null, "#7f5af0"));

        assertTrue(stored("card").meta().tagMeta().card().isCard());
    }

    @Test
    void aCardNeedsAValidColourAndATextTag() {
        assertEquals(
                Map.of("accent", "invalid-format"),
                fields(() -> service.create(repository, ALICE, card(TagType.TEXT, TagLayout.CARD, "purple"))));
        assertEquals(
                Map.of("accent", "needs-card"),
                fields(() -> service.create(repository, ALICE, card(TagType.TEXT, TagLayout.PLAIN, "#7f5af0"))));
        assertEquals(
                "text-only",
                fields(() -> service.create(repository, ALICE, card(TagType.EMBED, TagLayout.CARD, null)))
                        .get("layout"));
    }

    @Test
    void aPlainTagStaysWithoutLayout() {
        service.create(repository, ALICE, card(TagType.TEXT, TagLayout.PLAIN, null));

        assertEquals(CardMeta.PLAIN, stored("card").meta().tagMeta().card());
        assertNull(service.get(repository, "card").tag().layout());
    }

    @Test
    void aCardPageThatDoesNotFitIsTooLong() {
        KrileTagInput card = new KrileTagInput(
                "card",
                "Card",
                List.of(),
                List.of(),
                TagType.TEXT,
                null,
                false,
                List.of(),
                "x".repeat(4000),
                TagLayout.CARD,
                null);

        assertEquals(Map.of("content", "too-long"), fields(() -> service.create(repository, ALICE, card)));
    }

    private static KrileTagInput gallery(
            TagType type, @Nullable TagLayout layout, @Nullable String image, List<GalleryImage> images) {
        return new KrileTagInput(
                "card",
                "Card",
                List.of(),
                List.of(),
                type,
                image,
                true,
                List.of(),
                "Hello",
                layout,
                null,
                images,
                "https://example.com/logo.png");
    }

    private static final List<GalleryImage> IMAGES = List.of(
            new GalleryImage("https://example.com/one.png", null),
            new GalleryImage("https://example.com/two.png", "Two"));

    @Test
    void aGalleryAndAThumbnailAreStoredOnACard() {
        service.create(repository, ALICE, gallery(TagType.TEXT, null, null, IMAGES));

        assertEquals(
                new CardMeta(TagLayout.CARD, null, IMAGES, "https://example.com/logo.png"),
                stored("card").meta().tagMeta().card());
        assertEquals(TagLayout.CARD, service.get(repository, "card").tag().layout());
    }

    @Test
    void theSingleImageOfACardIsShownAsAGalleryOfOne() {
        service.create(
                repository, ALICE, gallery(TagType.TEXT, TagLayout.CARD, "https://example.com/one.png", List.of()));

        assertEquals(
                List.of(new GalleryImage("https://example.com/one.png", null)),
                stored("card").meta().tagMeta().card().images());
        assertNull(stored("card").meta().tagMeta().image());
        assertEquals(
                "https://example.com/one.png",
                service.get(repository, "card").tag().image());
    }

    @Test
    void aGalleryNeedsACardOnATextTagWithoutASingleImage() {
        assertEquals(
                Map.of("images", "needs-card", "thumbnail", "needs-card"),
                fields(() -> service.create(repository, ALICE, gallery(TagType.TEXT, TagLayout.PLAIN, null, IMAGES))));
        Map<String, String> embed =
                fields(() -> service.create(repository, ALICE, gallery(TagType.EMBED, null, null, IMAGES)));
        assertEquals("text-only", embed.get("images"));
        assertEquals("text-only", embed.get("thumbnail"));
        assertEquals(
                Map.of("images", "not-with-image"),
                fields(() -> service.create(
                        repository, ALICE, gallery(TagType.TEXT, null, "https://example.com/a.png", IMAGES))));
    }

    @Test
    void eachImageOfAGalleryIsChecked() {
        List<GalleryImage> images = new ArrayList<>(
                Collections.nCopies(GalleryImage.MAX_IMAGES, new GalleryImage("https://example.com/one.png", null)));
        images.set(0, new GalleryImage("http://example.com/one.png", null));
        images.set(1, new GalleryImage(" ", null));
        images.set(2, new GalleryImage("https://example.com/one.png", "x".repeat(GalleryImage.MAX_DESCRIPTION + 1)));
        images.add(new GalleryImage("https://example.com/one.png", null));

        assertEquals(
                Map.of(
                        "images", "too-many",
                        "images.0.url", "not-https",
                        "images.1.url", "required",
                        "images.2.description", "too-long"),
                fields(() -> service.create(repository, ALICE, gallery(TagType.TEXT, null, null, images))));
    }

    private static KrileTagInput steps(TagType type, @Nullable TagLayout layout, String content) {
        return new KrileTagInput(
                "steps", "Steps", List.of(), List.of(), type, null, true, List.of(), content, layout, null, List.of(),
                null, true, null);
    }

    @Test
    void stepsAreStoredOnACard() {
        service.create(repository, ALICE, steps(TagType.TEXT, null, "## One\nFirst\n<new_page>\n## Two\nSecond"));

        assertEquals(
                new CardMeta(TagLayout.CARD, null, List.of(), null, true),
                stored("steps").meta().tagMeta().card());
        assertEquals(Boolean.TRUE, service.get(repository, "steps").tag().steps());
        assertEquals(TagLayout.CARD, service.get(repository, "steps").tag().layout());
    }

    @Test
    void stepsNeedACardOnATextTagAndAtLeastTwoPages() {
        assertEquals(
                Map.of("content", "steps"),
                fields(() -> service.create(repository, ALICE, steps(TagType.TEXT, null, "Only one page"))));
        assertEquals(
                Map.of("steps", "needs-card"),
                fields(() ->
                        service.create(repository, ALICE, steps(TagType.TEXT, TagLayout.PLAIN, "One<new_page>Two"))));
        assertEquals(
                "text-only",
                fields(() -> service.create(repository, ALICE, steps(TagType.EMBED, null, "One<new_page>Two")))
                        .get("steps"));
    }

    private static final String OS =
            "Pick yours.\n<variant name=\"Windows\">\nRun the installer.\n</variant>\n<variant name=\"Linux\">\nRun the script.\n</variant>";

    private static KrileTagInput variants(@Nullable TagLayout layout, boolean steps, @Nullable String shownFirst) {
        return new KrileTagInput(
                "os",
                "OS",
                List.of(),
                List.of(),
                TagType.TEXT,
                null,
                true,
                List.of(),
                OS,
                layout,
                null,
                List.of(),
                null,
                steps,
                shownFirst);
    }

    @Test
    void variantsAreStoredOnACard() {
        service.create(repository, ALICE, variants(null, false, "Linux"));

        Tag tag = stored("os");
        assertEquals(List.of("Pick yours."), tag.paged());
        assertEquals(
                List.of(new TagVariant("Windows", "Run the installer."), new TagVariant("Linux", "Run the script.")),
                tag.variants());
        assertEquals("Linux", tag.meta().tagMeta().card().defaultVariant());
        assertEquals(OS, service.get(repository, "os").tag().content());
        assertEquals("Linux", service.get(repository, "os").tag().defaultVariant());
    }

    @Test
    void variantsNeedACardAndNameTheirDefault() {
        assertEquals(
                Map.of("defaultVariant", "unknown-variant"),
                fields(() -> service.create(repository, ALICE, variants(null, false, "macOS"))));
        assertEquals(
                Map.of("content", "needs-card"),
                fields(() -> service.create(repository, ALICE, variants(TagLayout.PLAIN, false, null))));
        assertEquals(
                "not-with-variants",
                fields(() -> service.create(repository, ALICE, variants(null, true, null)))
                        .get("steps"));
        assertEquals(
                Map.of("content", "variants"),
                fields(() -> service.create(
                        repository,
                        ALICE,
                        new KrileTagInput(
                                "open",
                                "Open",
                                List.of(),
                                List.of(),
                                TagType.TEXT,
                                null,
                                true,
                                List.of(),
                                "<variant name=\"A\">\nOpen",
                                null,
                                null,
                                List.of(),
                                null,
                                false,
                                null))));
    }
}
