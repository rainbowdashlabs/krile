/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Category;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.service.InvalidFields;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KrileRepositoryServiceTest extends DatabaseTest {
    private static final long CREATOR = 111111111111111111L;
    private static final long OTHER = 222222222222222222L;
    private KrileRepositoryService service;

    @BeforeEach
    void setUp() {
        service = new KrileRepositoryService(configuration(), data().repositories());
    }

    private static KrileRepositorySettings settings(String... owners) {
        return new KrileRepositorySettings(
                "Docs", "Krile docs", Visibility.PUBLIC, "English", null, null, List.of("Help"), List.of(owners));
    }

    private Repository create(long creator, String namespace, String name) {
        return service.create(creator, new NewKrileRepository(namespace, name, settings()));
    }

    private static Map<String, String> fields(Runnable action) {
        return assertThrows(InvalidFields.class, action::run).fields();
    }

    @Test
    void createsARepositoryWithItsSettingsAndTheCreatorAsOwner() {
        Repository repository = create(CREATOR, "krile", "docs");

        Repository stored = data().repositories().byId(repository.id()).orElseThrow();
        assertEquals(Source.KRILE, stored.source());
        assertEquals("krile:krile/docs", stored.identifier().toString());
        assertEquals("https://krile.example/repositories/krile/krile/docs", stored.url());
        assertEquals("Docs", stored.meta().get().name());
        assertEquals(Visibility.PUBLIC, stored.meta().get().visibility());
        assertTrue(stored.meta().get().visible());
        assertEquals(List.of(CREATOR), stored.meta().owners().all());
        assertEquals(
                List.of("help"),
                stored.meta().categories().all().stream().map(Category::name).toList());
        assertEquals("", stored.data().get().commit());
        assertEquals(List.of(stored), data().repositories().byUrl(stored.url()));
    }

    @Test
    void aNamespaceBelongsToTheOwnersOfItsRepositories() {
        Repository first = create(CREATOR, "krile", "docs");

        assertEquals(Map.of("namespace", "taken"), fields(() -> create(OTHER, "krile", "faq")));
        create(CREATOR, "krile", "faq");

        first.meta().owners().replace(List.of(CREATOR, OTHER));
        create(OTHER, "krile", "guides");
        assertEquals(
                3,
                query("SELECT count(*) AS count FROM repository WHERE name = 'krile'")
                        .single()
                        .map(row -> row.getInt("count"))
                        .first()
                        .orElseThrow());
    }

    @Test
    void aNameIsUsedOncePerNamespace() {
        create(CREATOR, "krile", "docs");

        assertEquals(Map.of("name", "taken"), fields(() -> create(CREATOR, "krile", "docs")));
        create(OTHER, "other", "docs");
    }

    @Test
    void refusesEveryBrokenFieldAtOnce() {
        KrileRepositorySettings settings = new KrileRepositorySettings(
                "x".repeat(101),
                null,
                null,
                null,
                "not-an-id",
                "http://discord.gg/krile",
                List.of("Help", "help", " "),
                List.of("12"));

        Map<String, String> fields =
                fields(() -> service.create(CREATOR, new NewKrileRepository("Kr", "docs!", settings)));

        assertEquals(
                Map.of(
                        "namespace", "invalid-format",
                        "name", "invalid-format",
                        "settings.name", "too-long",
                        "settings.visibility", "required",
                        "settings.guild", "invalid-format",
                        "settings.invite", "not-https",
                        "settings.categories.1", "duplicate",
                        "settings.categories.2", "required",
                        "settings.owners.0", "invalid-format"),
                fields);
        assertTrue(data().repositories()
                .byUrl("https://krile.example/repositories/krile/Kr/docs!")
                .isEmpty());
    }

    @Test
    void refusesMoreThan25Owners() {
        String[] owners = IntStream.range(0, 25)
                .mapToObj(i -> String.valueOf(300000000000000000L + i))
                .toArray(String[]::new);

        assertEquals(
                Map.of("settings.owners", "too-many"),
                fields(() -> service.create(CREATOR, new NewKrileRepository("krile", "docs", settings(owners)))));
    }

    @Test
    void aMissingSettingsObjectIsRefusedAsAField() {
        assertEquals(
                Map.of("settings", "required"),
                fields(() -> service.create(CREATOR, new NewKrileRepository("krile", "docs", null))));
    }

    @Test
    void replacesTheSettingsAndKeepsAtLeastOneOwner() {
        Repository repository = create(CREATOR, "krile", "docs");

        service.update(
                repository,
                new KrileRepositorySettings(
                        "Guides",
                        "",
                        Visibility.PRIVATE,
                        "German",
                        "333333333333333333",
                        "https://discord.gg/krile",
                        List.of(),
                        List.of(String.valueOf(OTHER))));

        Repository stored = data().repositories().byId(repository.id()).orElseThrow();
        assertEquals("Guides", stored.meta().get().name());
        assertEquals(Visibility.PRIVATE, stored.meta().get().visibility());
        assertFalse(stored.meta().get().visible());
        assertEquals(333333333333333333L, stored.meta().get().guild());
        assertEquals("https://discord.gg/krile", stored.meta().get().invite());
        assertEquals(List.of(OTHER), stored.meta().owners().all());
        assertTrue(stored.meta().categories().all().isEmpty());

        assertEquals(Map.of("owners", "required"), fields(() -> service.update(repository, settings())));
    }

    @Test
    void showsTheSettingsWithIdsAsText() {
        Repository repository = create(CREATOR, "krile", "docs");
        query("UPDATE repository_meta SET guild_id = ? WHERE repository_id = ?")
                .single(call().bind(333333333333333333L).bind(repository.id()))
                .update();

        KrileRepositorySettings settings = KrileRepositorySettings.of(repository);

        assertEquals("333333333333333333", settings.guild());
        assertEquals(List.of(String.valueOf(CREATOR)), settings.owners());
        assertEquals(List.of("help"), settings.categories());
    }

    @Test
    void aGitRepositoryHasNoSettingsHere() {
        Repository git = data().repositories().byId(insertRepository("docs")).orElseThrow();

        Refusal refusal = assertThrows(Refusal.class, () -> KrileRepositoryService.requireKrile(git));
        assertEquals(RefusalCode.NOT_FOUND, refusal.code());
    }
}
