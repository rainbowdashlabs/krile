/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TagLinkTest {
    @Test
    void encodesSegmentsAndKeepsSeparators() {
        assertEquals("docs/long%20tag.md", Tag.encodePath("docs/long tag.md"));
        assertEquals("tags/c%23/%C3%BCber.md", Tag.encodePath("tags/c#/über.md"));
    }
}
