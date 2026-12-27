/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static de.chojo.krile.data.dao.repository.tags.RelatedTagWarning.Reason.SELF;
import static de.chojo.krile.data.dao.repository.tags.RelatedTagWarning.Reason.UNKNOWN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelatedResolutionTest {
    private static final Map<String, Integer> TAGS = Map.of("install", 1, "setup", 2, "docs/faq", 3);

    @Test
    void keepsTheListedOrder() {
        RelatedResolution resolution = RelatedResolution.resolve("install", List.of("docs/faq", "setup"), TAGS);

        assertEquals(List.of(3, 2), resolution.ids());
        assertTrue(resolution.warnings().isEmpty());
    }

    @Test
    void dropsDuplicates() {
        RelatedResolution resolution = RelatedResolution.resolve("install", List.of("setup", "setup"), TAGS);

        assertEquals(List.of(2), resolution.ids());
    }

    @Test
    void leavesOutUnknownAndSelfReferences() {
        RelatedResolution resolution =
                RelatedResolution.resolve("install", List.of("missing", "install", "setup"), TAGS);

        assertEquals(List.of(2), resolution.ids());
        assertEquals(
                List.of(
                        new RelatedTagWarning("install", "missing", UNKNOWN),
                        new RelatedTagWarning("install", "install", SELF)),
                resolution.warnings());
    }
}
