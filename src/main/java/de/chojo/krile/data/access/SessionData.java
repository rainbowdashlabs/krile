/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.util.Tokens;
import de.chojo.sadu.mapper.wrapper.Row;
import dev.chojo.aether.discordoauth.access.OAuthScope;
import dev.chojo.aether.discordoauth.pojo.TokenResponse;
import org.intellij.lang.annotations.Language;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * Access to the logins of the web interface. Times are stored in UTC and compared in the database, so the time zone
 * of the JVM never matters; expiry times are passed as seconds from now.
 */
public class SessionData {
    private static final String COLUMNS = """
            token_hash, user_id, access_token, refresh_token, scopes,
            EXTRACT(EPOCH FROM expires)::BIGINT AS expires_epoch,
            EXTRACT(EPOCH FROM (now() AT TIME ZONE 'UTC') - last_seen)::BIGINT AS unused_seconds""";

    /**
     * How long a session may go unused before a request records its use again.
     */
    public static final Duration TOUCH_INTERVAL = Duration.ofMinutes(1);

    /**
     * Stores a new session.
     *
     * @param token  the session token, of which only the hash is stored
     * @param userId id of the Discord user
     * @param tokens the Discord tokens of the login
     */
    public void create(String token, long userId, TokenResponse tokens) {
        @Language("postgresql")
        var insert = """
                INSERT INTO web_session(token_hash, user_id, access_token, refresh_token, scopes, expires)
                VALUES (?, ?, ?, ?, ?, (now() AT TIME ZONE 'UTC') + make_interval(secs => ?))""";
        query(insert)
                .single(call().bind(Tokens.hash(token))
                        .bind(userId)
                        .bind(tokens.accessToken())
                        .bind(tokens.refreshToken())
                        .bind(scopes(tokens.scopes()))
                        .bind(secondsUntil(tokens.expiry())))
                .insert();
    }

    /**
     * The session of a token that was used within the idle time. Its use is recorded when it was not used for longer
     * than {@link #TOUCH_INTERVAL}, so a burst of requests writes once.
     *
     * @param token the session token
     * @param idle  how long a session lasts without being used
     * @return the session, or empty when it does not exist or was idle too long
     */
    public Optional<WebSession> use(String token, Duration idle) {
        @Language("postgresql")
        var select = """
                SELECT %s FROM web_session
                WHERE token_hash = ?
                  AND last_seen > (now() AT TIME ZONE 'UTC') - make_interval(secs => ?)""".formatted(COLUMNS);
        Optional<WebSession> session = query(select)
                .single(call().bind(Tokens.hash(token)).bind(idle.toSeconds()))
                .map(this::session)
                .first();
        session.filter(found -> found.unused().compareTo(TOUCH_INTERVAL) > 0)
                .ifPresent(found -> query(
                                "UPDATE web_session SET last_seen = now() AT TIME ZONE 'UTC' WHERE token_hash = ?")
                        .single(call().bind(Tokens.hash(token)))
                        .update());
        return session;
    }

    /**
     * The sessions in use whose Discord access token expires before the given time.
     *
     * @param before the time the tokens have to stay valid until
     * @param idle   how long a session lasts without being used; idle sessions are not refreshed
     * @return the sessions to refresh
     */
    public List<WebSession> expiring(Instant before, Duration idle) {
        @Language("postgresql")
        var select = """
                SELECT %s FROM web_session
                WHERE expires < (now() AT TIME ZONE 'UTC') + make_interval(secs => ?)
                  AND last_seen > (now() AT TIME ZONE 'UTC') - make_interval(secs => ?)""".formatted(COLUMNS);
        return query(select)
                .single(call().bind(secondsUntil(before)).bind(idle.toSeconds()))
                .map(this::session)
                .all();
    }

    /**
     * Replaces the Discord tokens of a session after they were refreshed.
     *
     * @param tokenHash hash of the session token
     * @param tokens    the new Discord tokens
     */
    public void refreshed(byte[] tokenHash, TokenResponse tokens) {
        @Language("postgresql")
        var update = """
                UPDATE web_session
                SET access_token  = ?,
                    refresh_token = ?,
                    scopes        = ?,
                    expires       = (now() AT TIME ZONE 'UTC') + make_interval(secs => ?)
                WHERE token_hash = ?""";
        query(update)
                .single(call().bind(tokens.accessToken())
                        .bind(tokens.refreshToken())
                        .bind(scopes(tokens.scopes()))
                        .bind(secondsUntil(tokens.expiry()))
                        .bind(tokenHash))
                .update();
    }

    /**
     * Ends the session of a token.
     *
     * @param token the session token
     * @return true when the session existed
     */
    public boolean delete(String token) {
        return delete(Tokens.hash(token));
    }

    /**
     * Ends the session with a token hash.
     *
     * @param tokenHash hash of the session token
     * @return true when the session existed
     */
    public boolean delete(byte[] tokenHash) {
        return query("DELETE FROM web_session WHERE token_hash = ?")
                .single(call().bind(tokenHash))
                .delete()
                .changed();
    }

    /**
     * Deletes every session that was not used within the idle time.
     *
     * @param idle how long a session lasts without being used
     */
    public void deleteIdle(Duration idle) {
        query("DELETE FROM web_session WHERE last_seen <= (now() AT TIME ZONE 'UTC') - make_interval(secs => ?)")
                .single(call().bind(idle.toSeconds()))
                .delete();
    }

    /**
     * Counts the sessions used within the idle time.
     *
     * @param idle how long a session lasts without being used
     * @return the number of active sessions
     */
    public int countActive(Duration idle) {
        return query("""
                        SELECT count(*) AS count FROM web_session
                        WHERE last_seen > (now() AT TIME ZONE 'UTC') - make_interval(secs => ?)""")
                .single(call().bind(idle.toSeconds()))
                .map(row -> row.getInt("count"))
                .first()
                .orElse(0);
    }

    private WebSession session(Row row) throws SQLException {
        return new WebSession(
                this,
                row.getBytes("token_hash"),
                row.getLong("user_id"),
                row.getString("access_token"),
                row.getString("refresh_token"),
                scopes(row.getString("scopes")),
                Instant.ofEpochSecond(row.getLong("expires_epoch")),
                Duration.ofSeconds(row.getLong("unused_seconds")));
    }

    private static long secondsUntil(Instant instant) {
        return Duration.between(Instant.now(), instant).toSeconds();
    }

    private static String scopes(Set<OAuthScope> scopes) {
        return scopes.stream().map(Enum::name).sorted().collect(Collectors.joining(" "));
    }

    private static Set<OAuthScope> scopes(String scopes) {
        return Arrays.stream(scopes.split(" "))
                .filter(scope -> !scope.isBlank())
                .map(OAuthScope::valueOf)
                .collect(Collectors.toUnmodifiableSet());
    }
}
