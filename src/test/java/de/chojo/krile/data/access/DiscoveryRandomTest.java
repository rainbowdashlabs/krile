/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.BrowseFixtures.TagFixture;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import org.junit.jupiter.api.Test;

import static de.chojo.krile.data.BrowseFixtures.hidden;
import static de.chojo.krile.data.BrowseFixtures.listed;
import static de.chojo.krile.data.BrowseFixtures.tags;
import static de.chojo.krile.data.BrowseFixtures.unlisted;
import static de.chojo.krile.data.BrowseFixtures.use;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscoveryRandomTest extends DatabaseTest {
    private static final int DRAWS = 30;

    @Test
    void aRandomRepositoryIsAlwaysAListedOne() {
        hidden("secret");
        unlisted("hidden");
        Repository docs = listed("docs", "Docs", "English");

        for (int i = 0; i < DRAWS; i++) {
            assertEquals(docs.id(), data().repositories().random().orElseThrow().id());
        }
    }

    @Test
    void noRepositoryIsPickedWhenNoneIsListed() {
        hidden("secret");

        assertTrue(data().repositories().random().isEmpty());
    }

    @Test
    void aRandomTagComesFromAListedRepositoryInUse() {
        Repository secret = hidden("secret");
        Repository hidden = unlisted("hidden");
        Repository idle = listed("idle", "Idle", "English");
        Repository docs = listed("docs", "Docs", "English");
        for (Repository repository : new Repository[] {secret, hidden, idle, docs}) {
            tags(repository, TagFixture.of("install", "Install"));
        }
        use(secret, 1L);
        use(hidden, 1L);
        use(docs, 1L);

        for (int i = 0; i < DRAWS; i++) {
            assertEquals(
                    docs.id(), data().tags().random().orElseThrow().repository().id());
        }
    }
}
