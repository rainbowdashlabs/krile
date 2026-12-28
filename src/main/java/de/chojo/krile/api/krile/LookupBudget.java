/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.krile;

import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How many Discord users each web user may look up. A lookup of a user the bot does not hold costs a call against the
 * rate limit the bot itself runs on, and every logged-in user can own a repository on Krile; without a budget one user
 * could spend that limit by asking for id after id. Looking up an owner the repository already has costs nothing, so
 * opening a repository with many owners leaves the budget for adding new ones.
 */
@Singleton
public class LookupBudget {
    static final int LOOKUPS = 20;
    static final Duration WINDOW = Duration.ofMinutes(1);
    private static final int MAX_USERS = 10_000;

    private final Clock clock;
    private final Map<Long, Window> windows = new ConcurrentHashMap<>();

    /**
     * Creates the budget.
     */
    @Inject
    public LookupBudget() {
        this(Clock.systemUTC());
    }

    /**
     * Creates the budget with a clock of its own.
     *
     * @param clock the clock that decides when a window is over
     */
    public LookupBudget(Clock clock) {
        this.clock = clock;
    }

    /**
     * Counts one lookup of the user.
     *
     * @param userId the Discord id of the web user
     * @throws Refusal {@link RefusalCode#RATE_LIMITED} once the user has spent the budget of the current window
     */
    public void spend(long userId) {
        Instant now = clock.instant();
        if (windows.size() >= MAX_USERS)
            windows.values().removeIf(window -> !window.end().isAfter(now));
        Window window = windows.compute(
                userId,
                (id, current) -> current == null || !current.end().isAfter(now)
                        ? new Window(now.plus(WINDOW), 1)
                        : new Window(current.end(), current.used() + 1));
        if (window.used() > LOOKUPS) throw new Refusal(RefusalCode.RATE_LIMITED);
    }

    /**
     * The lookups of one user in one window.
     *
     * @param end  when the window is over
     * @param used how many lookups the user asked for in it
     */
    private record Window(Instant end, int used) {}
}
