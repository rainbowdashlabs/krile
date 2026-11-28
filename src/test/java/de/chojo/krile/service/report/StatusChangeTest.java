/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.report;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatusChangeTest {
    @Test
    void startingToFailIsReported() {
        assertEquals(Optional.of(new StatusChange("broken")), StatusChange.of(null, "broken"));
    }

    @Test
    void failingDifferentlyIsReported() {
        assertEquals(Optional.of(new StatusChange("worse")), StatusChange.of("broken", "worse"));
    }

    @Test
    void updatingAgainIsReported() {
        Optional<StatusChange> change = StatusChange.of("broken", null);

        assertTrue(change.orElseThrow().recovered());
    }

    @Test
    void unchangedStatusIsNotReported() {
        assertTrue(StatusChange.of(null, null).isEmpty());
        assertTrue(StatusChange.of("broken", "broken").isEmpty());
    }
}
