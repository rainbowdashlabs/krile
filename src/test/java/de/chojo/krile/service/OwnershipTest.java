/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import de.chojo.krile.configuration.ConfigFile;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.BaseSettings;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Meta;
import de.chojo.krile.data.dao.repository.RepositoryOwners;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OwnershipTest {
    private static final long BOT_OWNER = 1L;
    private static final long REPOSITORY_OWNER = 2L;
    private static final long STRANGER = 3L;
    private Ownership ownership;
    private Repository repository;

    @BeforeEach
    void setUp() {
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        BaseSettings settings = mock(BaseSettings.class);
        when(settings.isOwner(BOT_OWNER)).thenReturn(true);
        ConfigFile file = mock(ConfigFile.class);
        when(file.baseSettings()).thenReturn(settings);
        when(configuration.main()).thenReturn(file);
        ownership = new Ownership(configuration);

        repository = mock(Repository.class);
        Meta meta = mock(Meta.class);
        RepositoryOwners owners = mock(RepositoryOwners.class);
        when(repository.meta()).thenReturn(meta);
        when(meta.owners()).thenReturn(owners);
        when(owners.contains(REPOSITORY_OWNER)).thenReturn(true);
    }

    @Test
    void repositoryOwnersMayManageTheirRepository() {
        assertTrue(ownership.mayManage(repository, REPOSITORY_OWNER));
    }

    @Test
    void botOwnersMayManageEveryRepository() {
        assertTrue(ownership.isBotOwner(BOT_OWNER));
        assertTrue(ownership.mayManage(repository, BOT_OWNER));
    }

    @Test
    void othersMayNot() {
        assertFalse(ownership.isBotOwner(STRANGER));
        assertFalse(ownership.mayManage(repository, STRANGER));
    }
}
