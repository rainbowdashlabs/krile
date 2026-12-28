/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.krile;

import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LookupBudgetTest {
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-01T10:00:00Z"));
    private final LookupBudget budget = new LookupBudget(new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    });

    private void spendAll(long user) {
        for (int i = 0; i < LookupBudget.LOOKUPS; i++) budget.spend(user);
    }

    @Test
    void refusesOnceTheBudgetIsSpent() {
        spendAll(1);

        Refusal refusal = assertThrows(Refusal.class, () -> budget.spend(1));
        assertEquals(RefusalCode.RATE_LIMITED, refusal.code());
    }

    @Test
    void eachUserHasABudgetOfTheirOwn() {
        spendAll(1);

        assertDoesNotThrow(() -> budget.spend(2));
    }

    @Test
    void theBudgetComesBackWithTheNextWindow() {
        spendAll(1);
        now.set(now.get().plus(LookupBudget.WINDOW));

        assertDoesNotThrow(() -> budget.spend(1));
    }
}
