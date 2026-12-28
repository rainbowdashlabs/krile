/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.Api;
import de.chojo.krile.util.Tokens;
import dev.chojo.aether.discordoauth.access.IOAuthToken;
import dev.chojo.aether.discordoauth.pojo.DiscordUser;
import dev.chojo.aether.discordoauth.pojo.TokenResponse;
import dev.chojo.aether.discordoauth.service.ADiscordOAuthService;
import dev.chojo.aether.discordoauth.service.DiscordClient;
import io.javalin.http.Context;

import java.net.URI;
import java.time.Instant;
import java.util.List;

/**
 * The Discord login of the web interface. Aether runs the OAuth flow and refreshes the Discord tokens of stored
 * sessions; a finished login is handed to the browser as the session cookie of {@link Sessions}, and a failed one
 * returns to the start page with {@code ?login=failed}.
 * <p>
 * Login is only possible with a Discord application configured and an absolute {@code http} or {@code https} public
 * address in {@code api.url}, so the redirect after a login always stays on the web interface.
 */
@Singleton
public class KrileLogin extends ADiscordOAuthService {
    /**
     * Frontend path a failed login returns to.
     */
    public static final String FAILED_PATH = "/?login=failed";

    private final Sessions sessions;
    private final boolean enabled;

    @Inject
    public KrileLogin(Configuration configuration, Sessions sessions) {
        this(
                configuration.main().api(),
                sessions,
                configuration.main().baseSettings().applicationId());
    }

    private KrileLogin(Api api, Sessions sessions, String applicationId) {
        this(new DiscordClient(api.discord().oauth(applicationId)), api, sessions, applicationId);
    }

    /**
     * Creates the login with its own Discord client, for example one that connects to a stand-in.
     *
     * @param client   the Discord client
     * @param api      the API settings with the public address and the login settings
     * @param sessions the sessions logins are stored in
     */
    KrileLogin(DiscordClient client, Api api, Sessions sessions) {
        this(client, api, sessions, "");
    }

    private KrileLogin(DiscordClient client, Api api, Sessions sessions, String applicationId) {
        super(client, api.url());
        this.sessions = sessions;
        this.enabled = api.discord().enabled(applicationId) && isAbsoluteWebAddress(api.url());
    }

    /**
     * Whether a Discord application is configured, so users can log in.
     *
     * @return true when login is possible
     */
    public boolean enabled() {
        return enabled;
    }

    @Override
    protected List<? extends IOAuthToken> getExpiringTokens(Instant instant) {
        sessions.data().deleteIdle(Sessions.IDLE);
        return sessions.data().expiring(instant, Sessions.IDLE);
    }

    @Override
    public String storeToken(DiscordUser user, TokenResponse token) {
        sessions.data().deleteIdle(Sessions.IDLE);
        String session = Tokens.generate();
        sessions.data().create(session, user.id(), token);
        return session;
    }

    @Override
    protected void completeLogin(Context ctx, String sessionToken, String nextPath) {
        sessions.replace(ctx, sessionToken);
        ctx.redirect(frontendUrl(isPlainPath(nextPath) ? nextPath : "/"));
    }

    private static boolean isPlainPath(String path) {
        return path.chars().noneMatch(character -> character <= 0x20 || character == 0x7f);
    }

    private static boolean isAbsoluteWebAddress(String url) {
        try {
            URI address = URI.create(url);
            return ("http".equals(address.getScheme()) || "https".equals(address.getScheme()))
                    && address.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    protected void failLogin(Context ctx, String error, String message) {
        ctx.redirect(frontendUrl(FAILED_PATH));
    }
}
