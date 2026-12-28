/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.publicapi;

import com.google.inject.Inject;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * The Discord names and avatars of repository owners, as the public pages show them.
 *
 * <p>The pages are open to anyone, and every user that is not in JDA's cache costs a REST call against the rate limit
 * the bot itself runs on. Each lookup is therefore kept for an hour, a user Discord does not know included. A lookup
 * that fails for another reason skips the owner instead of failing the page, and is not tried again for a minute.
 * At most a few thousand lookups are held: when that is reached, stale ones are dropped, and all of them when none is
 * stale.
 */
@Singleton
public class OwnerDirectory {
    private static final Logger log = getLogger(OwnerDirectory.class);
    private static final Duration KEEP = Duration.ofHours(1);
    private static final Duration RETRY = Duration.ofMinutes(1);
    private static final int MAX_ENTRIES = 5_000;

    private final Provider<ShardManager> shardManager;
    private final Clock clock;
    private final int maxEntries;
    private final Map<Long, Entry> entries = new ConcurrentHashMap<>();

    /**
     * Creates the directory.
     *
     * @param shardManager the bot's shards
     */
    @Inject
    public OwnerDirectory(Provider<ShardManager> shardManager) {
        this(shardManager, Clock.systemUTC());
    }

    /**
     * Creates the directory with a clock of its own.
     *
     * @param shardManager the bot's shards
     * @param clock        the clock that decides when a lookup is stale
     */
    public OwnerDirectory(Provider<ShardManager> shardManager, Clock clock) {
        this(shardManager, clock, MAX_ENTRIES);
    }

    /**
     * Creates the directory with a clock and a limit of its own.
     *
     * @param shardManager the bot's shards
     * @param clock        the clock that decides when a lookup is stale
     * @param maxEntries   how many lookups the directory holds at most
     */
    OwnerDirectory(Provider<ShardManager> shardManager, Clock clock, int maxEntries) {
        this.shardManager = shardManager;
        this.clock = clock;
        this.maxEntries = maxEntries;
    }

    /**
     * The owners with the given ids that Discord knows, in order.
     *
     * @param ids Discord ids of the owners
     * @return the owners found
     */
    public List<BrowseRoutes.Owner> owners(List<Long> ids) {
        return ids.stream().map(this::owner).flatMap(Optional::stream).toList();
    }

    private Optional<BrowseRoutes.Owner> owner(long id) {
        Instant now = clock.instant();
        Entry cached = entries.get(id);
        if (cached != null && cached.until().isAfter(now)) return Optional.ofNullable(cached.owner());
        try {
            Optional<BrowseRoutes.Owner> owner = lookUp(id);
            remember(id, new Entry(owner.orElse(null), now.plus(KEEP)), now);
            return owner;
        } catch (RuntimeException e) {
            log.debug("Could not look up repository owner {}", id, e);
            remember(id, new Entry(null, now.plus(RETRY)), now);
            return Optional.empty();
        }
    }

    private void remember(long id, Entry entry, Instant now) {
        if (entries.size() >= maxEntries) {
            entries.values().removeIf(stale -> !stale.until().isAfter(now));
            if (entries.size() >= maxEntries) entries.clear();
        }
        entries.put(id, entry);
    }

    /**
     * How many lookups the directory holds, stale ones included.
     *
     * @return the number of held lookups
     */
    int size() {
        return entries.size();
    }

    private Optional<BrowseRoutes.Owner> lookUp(long id) {
        ShardManager shards = shardManager.get();
        User cached = shards.getUserById(id);
        if (cached != null) return Optional.of(BrowseRoutes.Owner.of(cached));
        try {
            return Optional.of(BrowseRoutes.Owner.of(shards.retrieveUserById(id).complete()));
        } catch (ErrorResponseException e) {
            if (e.getErrorResponse() == ErrorResponse.UNKNOWN_USER) return Optional.empty();
            throw e;
        }
    }

    /**
     * A lookup and the time it goes stale.
     *
     * @param owner the owner, null when Discord does not know the user
     * @param until when the lookup goes stale
     */
    private record Entry(BrowseRoutes.@Nullable Owner owner, Instant until) {}
}
