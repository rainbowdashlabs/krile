/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.pagination;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StepsTest {
    private static final Steps.State START =
            new Steps.State(Pages.of(3, (page, builder, texts) -> {}), 0, false, Optional.empty());

    @Test
    void stepsDoNotWrapAround() {
        assertEquals(0, START.back().current());
        assertEquals(2, START.next().next().next().current());
    }

    @Test
    void theFirstAndTheLastStepAreKnown() {
        assertTrue(START.first());
        assertFalse(START.last());
        Steps.State last = START.next().next();
        assertFalse(last.first());
        assertTrue(last.last());
    }

    @Test
    void finishingKeepsTheLastStep() {
        Steps.State done = START.next().next().finished();

        assertTrue(done.done());
        assertEquals(2, done.current());
        assertFalse(START.done());
    }
}
