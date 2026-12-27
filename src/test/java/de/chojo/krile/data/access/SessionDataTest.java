/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.util.Tokens;
import dev.chojo.aether.discordoauth.access.OAuthScope;
import dev.chojo.aether.discordoauth.pojo.TokenResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionDataTest extends DatabaseTest {
    private static final Set<OAuthScope> SCOPES = Set.of(OAuthScope.IDENTIFY, OAuthScope.GUILDS);

    private SessionData sessions;

    @BeforeEach
    void setUp() {
        sessions = data().sessions();
        query("DELETE FROM web_session").single().delete();
    }

    private static TokenResponse tokens(String access, Duration validFor) {
        return new TokenResponse(access, access + "-refresh", Instant.now().plus(validFor), SCOPES);
    }

    private static void idleFor(String token, Duration idle) {
        query("""
                        UPDATE web_session
                        SET last_seen = (now() AT TIME ZONE 'UTC') - make_interval(secs => ?)
                        WHERE token_hash = ?""")
                .single(call().bind(idle.toSeconds()).bind(Tokens.hash(token)))
                .update();
    }

    @Test
    void aStoredSessionIsFoundByItsToken() {
        sessions.create("token", 42, tokens("access", Duration.ofDays(7)));

        WebSession session = sessions.use("token", Duration.ofDays(30)).orElseThrow();

        assertEquals(42, session.userId());
        assertEquals("access", session.accessToken());
        assertEquals("access-refresh", session.refreshToken());
        assertEquals(SCOPES, session.scopes());
        long expiresIn = Duration.between(Instant.now(), session.expiry()).toHours();
        assertTrue(expiresIn >= 167 && expiresIn <= 168, "expires in " + expiresIn + " hours");
    }

    @Test
    void anUnknownTokenHasNoSession() {
        sessions.create("token", 42, tokens("access", Duration.ofDays(7)));

        assertEquals(Optional.empty(), sessions.use("other", Duration.ofDays(30)));
    }

    @Test
    void anIdleSessionIsNoLongerUsable() {
        sessions.create("token", 42, tokens("access", Duration.ofDays(7)));
        idleFor("token", Duration.ofDays(31));

        assertEquals(Optional.empty(), sessions.use("token", Duration.ofDays(30)));
        assertEquals(0, sessions.countActive(Duration.ofDays(30)));
    }

    @Test
    void usingASessionKeepsItActive() {
        sessions.create("token", 42, tokens("access", Duration.ofDays(7)));
        idleFor("token", Duration.ofDays(29));

        assertTrue(sessions.use("token", Duration.ofDays(30)).isPresent());
        idleFor("token", Duration.ZERO);
        assertEquals(1, sessions.countActive(Duration.ofDays(30)));
    }

    @Test
    void sessionsExpiringSoonAreListedForRefresh() {
        sessions.create("soon", 1, tokens("soon", Duration.ofMinutes(30)));
        sessions.create("later", 2, tokens("later", Duration.ofDays(7)));

        var expiring = sessions.expiring(Instant.now().plus(Duration.ofHours(1)), Duration.ofDays(30));

        assertEquals(1, expiring.size());
        assertEquals("soon", expiring.getFirst().accessToken());
    }

    @Test
    void idleSessionsAreNotRefreshed() {
        sessions.create("idle", 1, tokens("idle", Duration.ofMinutes(30)));
        idleFor("idle", Duration.ofDays(31));

        assertTrue(sessions.expiring(Instant.now().plus(Duration.ofHours(1)), Duration.ofDays(30))
                .isEmpty());
    }

    @Test
    void aBurstOfRequestsRecordsTheUseOnce() {
        sessions.create("token", 42, tokens("access", Duration.ofDays(7)));
        idleFor("token", Duration.ofSeconds(30));

        sessions.use("token", Duration.ofDays(30)).orElseThrow();
        Duration unused =
                sessions.use("token", Duration.ofDays(30)).orElseThrow().unused();

        assertTrue(unused.toSeconds() >= 30, "unused for " + unused);
    }

    @Test
    void aSessionUnusedForMinutesRecordsItsUse() {
        sessions.create("token", 42, tokens("access", Duration.ofDays(7)));
        idleFor("token", Duration.ofHours(2));

        assertTrue(sessions.use("token", Duration.ofDays(30))
                        .orElseThrow()
                        .unused()
                        .toHours()
                >= 2);
        assertTrue(sessions.use("token", Duration.ofDays(30))
                        .orElseThrow()
                        .unused()
                        .toSeconds()
                < 5);
    }

    @Test
    void refreshedTokensReplaceTheOldOnes() {
        sessions.create("token", 42, tokens("old", Duration.ofMinutes(30)));
        WebSession session = sessions.use("token", Duration.ofDays(30)).orElseThrow();

        session.update(tokens("new", Duration.ofDays(7)));

        WebSession refreshed = sessions.use("token", Duration.ofDays(30)).orElseThrow();
        assertEquals("new", refreshed.accessToken());
        assertEquals("new-refresh", refreshed.refreshToken());
        assertTrue(sessions.expiring(Instant.now().plus(Duration.ofHours(1)), Duration.ofDays(30))
                .isEmpty());
    }

    @Test
    void deletingASessionEndsIt() {
        sessions.create("token", 42, tokens("access", Duration.ofDays(7)));
        sessions.use("token", Duration.ofDays(30)).orElseThrow().delete();

        assertEquals(Optional.empty(), sessions.use("token", Duration.ofDays(30)));
        assertFalse(sessions.delete("token"));
    }

    @Test
    void idleSessionsAreDeleted() {
        sessions.create("idle", 1, tokens("idle", Duration.ofDays(7)));
        sessions.create("active", 2, tokens("active", Duration.ofDays(7)));
        idleFor("idle", Duration.ofDays(31));

        sessions.deleteIdle(Duration.ofDays(30));

        assertFalse(sessions.delete("idle"));
        assertTrue(sessions.delete("active"));
    }
}
