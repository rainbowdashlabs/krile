/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao;

import de.chojo.krile.data.access.SessionData;
import dev.chojo.aether.discordoauth.access.IOAuthToken;
import dev.chojo.aether.discordoauth.access.OAuthScope;
import dev.chojo.aether.discordoauth.pojo.TokenResponse;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * A login to the web interface together with the Discord tokens it acts with. The session token itself is never
 * stored, only its hash, which identifies the session when its Discord tokens are refreshed or it ends.
 */
public final class WebSession implements IOAuthToken {
    private final SessionData sessions;
    private final byte[] tokenHash;
    private final long userId;
    private final String accessToken;
    private final String refreshToken;
    private final Set<OAuthScope> scopes;
    private final Instant expiry;
    private final Duration unused;

    /**
     * Creates a session as it was read from the database.
     *
     * @param sessions     the access that refreshes and deletes it
     * @param tokenHash    hash of the session token
     * @param userId       id of the Discord user
     * @param accessToken  the Discord access token
     * @param refreshToken the Discord refresh token
     * @param scopes       the scopes the user granted
     * @param expiry       when the access token expires
     * @param unused       how long the session was not used before it was read
     */
    public WebSession(
            SessionData sessions,
            byte[] tokenHash,
            long userId,
            String accessToken,
            String refreshToken,
            Set<OAuthScope> scopes,
            Instant expiry,
            Duration unused) {
        this.sessions = sessions;
        this.tokenHash = tokenHash.clone();
        this.userId = userId;
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.scopes = Set.copyOf(scopes);
        this.expiry = expiry;
        this.unused = unused;
    }

    @Override
    public long userId() {
        return userId;
    }

    @Override
    public String accessToken() {
        return accessToken;
    }

    @Override
    public String refreshToken() {
        return refreshToken;
    }

    @Override
    public Set<OAuthScope> scopes() {
        return scopes;
    }

    @Override
    public Instant expiry() {
        return expiry;
    }

    /**
     * How long the session was not used before it was read.
     *
     * @return the time since its last use
     */
    public Duration unused() {
        return unused;
    }

    /**
     * Stores the Discord tokens that replaced the ones of this session.
     *
     * @param response the refreshed tokens
     */
    @Override
    public void update(TokenResponse response) {
        sessions.refreshed(tokenHash, response);
    }

    /**
     * Ends the session, for example when its Discord tokens could not be refreshed.
     */
    @Override
    public void delete() {
        sessions.delete(tokenHash);
    }
}
