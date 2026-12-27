/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import de.chojo.krile.data.dao.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.krile.configuration.elements.Repositories.GITHUB;
import static de.chojo.krile.configuration.elements.Repositories.GITLAB;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryLocationTest {
    @Test
    void acceptsUrlsWithAndWithoutGitSuffix() {
        for (String url : List.of(
                "https://github.com/rainbowdashlabs/krile.git",
                "https://github.com/rainbowdashlabs/krile",
                "https://github.com/rainbowdashlabs/krile/",
                " https://github.com/rainbowdashlabs/krile ",
                "git@github.com:rainbowdashlabs/krile.git",
                "git@github.com:rainbowdashlabs/krile")) {
            assertTrue(GITHUB.isUrl(url), url);
            assertEquals(Identifier.of("GitHub", "rainbowdashlabs", "krile"), GITHUB.extractIdentifier(url));
        }
    }

    @Test
    void keepsGroupsOfGitLab() {
        assertEquals(
                Identifier.of("GitLab", "group/subgroup", "tags"),
                GITLAB.extractIdentifier("https://gitlab.com/group/subgroup/tags"));
    }

    @Test
    void rejectsUrlsOfOtherLocations() {
        for (String url : List.of(
                "https://gitlab.com/rainbowdashlabs/krile",
                "https://github.com",
                "https://github.com/rainbowdashlabs",
                "https://example.com/rainbowdashlabs/krile.git",
                "git@gitlab.com:rainbowdashlabs/krile.git")) {
            assertFalse(GITHUB.isUrl(url), url);
        }
        assertThrows(IllegalArgumentException.class, () -> GITHUB.extractIdentifier("https://github.com"));
    }
}
