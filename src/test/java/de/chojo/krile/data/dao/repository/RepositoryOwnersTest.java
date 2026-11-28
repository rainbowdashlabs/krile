/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.Repository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryOwnersTest extends DatabaseTest {
    private RepositoryOwners owners(String repo) {
        int id = insertRepository(repo);
        Repository repository = data().repositories().byId(id).orElseThrow();
        return repository.meta().owners();
    }

    @Test
    void replaceStoresTheOwners() {
        RepositoryOwners owners = owners("tags");

        owners.replace(List.of(3L, 1L, 2L));

        assertEquals(List.of(1L, 2L, 3L), owners.all());
        assertTrue(owners.contains(2L));
        assertFalse(owners.contains(4L));
    }

    @Test
    void replaceDropsOwnersNoLongerListed() {
        RepositoryOwners owners = owners("tags");
        owners.replace(List.of(1L, 2L));

        owners.replace(List.of(2L, 5L));

        assertEquals(List.of(2L, 5L), owners.all());
    }

    @Test
    void replaceWithNoOwnersClearsThem() {
        RepositoryOwners owners = owners("tags");
        owners.replace(List.of(1L));

        owners.replace(List.of());

        assertTrue(owners.all().isEmpty());
    }

    @Test
    void ownersBelongToTheirRepository() {
        RepositoryOwners first = owners("first");
        RepositoryOwners second = owners("second");

        first.replace(List.of(1L));
        second.replace(List.of(2L));

        assertEquals(List.of(1L), first.all());
        assertFalse(first.contains(2L));
    }

    @Test
    void deletingTheRepositoryRemovesItsOwners() {
        int id = insertRepository("tags");
        data().repositories().byId(id).orElseThrow().meta().owners().replace(List.of(1L));

        query("DELETE FROM krile.repository WHERE id = ?")
                .single(call().bind(id))
                .delete();

        int left = query("SELECT count(1) AS count FROM krile.repository_owner WHERE repository_id = ?")
                .single(call().bind(id))
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
        assertEquals(0, left);
    }
}
