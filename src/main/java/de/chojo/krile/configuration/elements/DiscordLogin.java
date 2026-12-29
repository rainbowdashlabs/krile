/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import dev.chojo.aether.discordoauth.access.OAuthScope;
import dev.chojo.aether.discordoauth.configuration.DiscordOAuth;
import dev.chojo.ocular.override.Env;
import dev.chojo.ocular.override.Overwrite;
import dev.chojo.ocular.override.Prop;

import java.util.Set;

/**
 * The Discord application the web interface logs users in with, through OAuth2 with the scopes {@code identify} and
 * {@code guilds}.
 * <p>
 * The client secret belongs into the deployed configuration only, never into a committed file. Login is off while the
 * client id, secret or redirect URI is empty, or while {@code api.url} is not an absolute web address.
 */
@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "CanBeFinal"})
public class DiscordLogin {
    private String clientId = "";

    @Overwrite(env = @Env("KRILE_OAUTH_SECRET"), prop = @Prop("krile.oauth.secret"), persist = false)
    private String clientSecret = "";

    @Overwrite(env = @Env("KRILE_REDIRECT_URI"), prop = @Prop("krile.oauth.redirect"), persist = false)
    private String redirectUri = "";

    /**
     * The client id: the configured one, else the bot's application id, which is the same for a bot's own
     * application.
     *
     * @param applicationId the application id of the running bot
     * @return the client id
     */
    public String clientId(String applicationId) {
        return clientId.isBlank() ? applicationId : clientId;
    }

    /**
     * The client secret. {@code KRILE_OAUTH_SECRET} in the environment or the {@code krile.oauth.secret} property
     * replaces the one in the file, so a local setup keeps it out of the file.
     *
     * @return the secret
     */
    public String clientSecret() {
        return clientSecret;
    }

    /**
     * The callback Discord sends users back to, as registered in the Discord application, for example
     * {@code https://krile.example.com/api/v1/auth/discord/callback}.
     *
     * @return the redirect URI
     */
    public String redirectUri() {
        return redirectUri;
    }

    /**
     * Whether login is set up: a client id, a client secret and a redirect address.
     *
     * @param applicationId the application id of the running bot, used when no client id is configured
     * @return true when users can log in
     */
    public boolean enabled(String applicationId) {
        return !clientId(applicationId).isBlank() && !clientSecret().isBlank() && !redirectUri.isBlank();
    }

    /**
     * The OAuth settings of the login, asking Discord only for the user and their servers.
     *
     * @param applicationId the application id of the running bot, used when no client id is configured
     * @return the OAuth settings
     */
    public DiscordOAuth oauth(String applicationId) {
        return new DiscordOAuth(
                clientId(applicationId), clientSecret(), redirectUri, Set.of(OAuthScope.IDENTIFY, OAuthScope.GUILDS));
    }
}
