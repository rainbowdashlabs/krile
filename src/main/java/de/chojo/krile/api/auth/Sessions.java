/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import com.google.inject.Inject;
import de.chojo.krile.data.access.SessionData;
import de.chojo.krile.data.dao.WebSession;
import io.javalin.http.Context;
import io.javalin.http.Cookie;
import io.javalin.http.SameSite;

import java.time.Duration;
import java.util.Optional;

/**
 * The login of a request, carried in the httpOnly {@value #COOKIE} cookie below {@code /api}. A session ends when it
 * was not used for {@link #IDLE}. The cookie lasts as long and is renewed whenever a request records the use of its
 * session, at most once per {@link SessionData#TOUCH_INTERVAL}, so it expires only after that much time without use.
 * Idle sessions are deleted when someone logs in and before the Discord tokens are refreshed.
 */
public class Sessions {
    /**
     * Name of the session cookie.
     */
    public static final String COOKIE = "krile_session";

    /**
     * How long a session lasts without being used.
     */
    public static final Duration IDLE = Duration.ofDays(30);

    private static final String PATH = "/api";
    private static final String ATTRIBUTE = "krile.session";

    private final SessionData sessions;

    @Inject
    public Sessions(SessionData sessions) {
        this.sessions = sessions;
    }

    /**
     * The session of the request, looked up once per request.
     *
     * @param ctx the request
     * @return the session, or empty when the request has no valid one
     */
    public Optional<WebSession> current(Context ctx) {
        Optional<WebSession> known = ctx.attribute(ATTRIBUTE);
        if (known != null) return known;
        String token = ctx.cookie(COOKIE);
        Optional<WebSession> session = token == null || token.isBlank() ? Optional.empty() : sessions.use(token, IDLE);
        ctx.attribute(ATTRIBUTE, session);
        session.filter(found -> found.unused().compareTo(SessionData.TOUCH_INTERVAL) > 0)
                .ifPresent(found -> open(ctx, token));
        return session;
    }

    /**
     * Starts a session for a token that was just stored.
     *
     * @param ctx   the request
     * @param token the session token
     */
    public void open(Context ctx, String token) {
        ctx.cookie(new Cookie(COOKIE, token, PATH, (int) IDLE.toSeconds(), true, true, null, SameSite.LAX));
    }

    /**
     * Starts a session for a new login and ends the session the request carried before, if any.
     *
     * @param ctx   the request
     * @param token the token of the new session
     */
    public void replace(Context ctx, String token) {
        String previous = ctx.cookie(COOKIE);
        if (previous != null && !previous.isBlank() && !previous.equals(token)) sessions.delete(previous);
        open(ctx, token);
    }

    /**
     * Ends the session of the request, if it has one, and removes its cookie.
     *
     * @param ctx the request
     */
    public void close(Context ctx) {
        String token = ctx.cookie(COOKIE);
        if (token != null && !token.isBlank()) sessions.delete(token);
        ctx.attribute(ATTRIBUTE, Optional.empty());
        ctx.removeCookie(COOKIE, PATH);
    }

    /**
     * The stored sessions, for the login that creates and refreshes them.
     *
     * @return the access to stored sessions
     */
    SessionData data() {
        return sessions;
    }
}
