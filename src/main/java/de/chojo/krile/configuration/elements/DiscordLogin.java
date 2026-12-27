/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import dev.chojo.aether.discordoauth.access.OAuthScope;
import dev.chojo.aether.discordoauth.configuration.DiscordOAuth;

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
    private String clientSecret = "";
    private String redirectUri = "";

    public String clientId() {
        return clientId;
    }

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
     * Whether login is configured.
     *
     * @return true when the client id, secret and redirect URI are set
     */
    public boolean enabled() {
        return !clientId.isBlank() && !clientSecret.isBlank() && !redirectUri.isBlank();
    }

    /**
     * The login settings for aether, with the scopes {@code identify} and {@code guilds}.
     *
     * @return the OAuth configuration
     */
    public DiscordOAuth oauth() {
        return new DiscordOAuth(clientId, clientSecret, redirectUri, Set.of(OAuthScope.IDENTIFY, OAuthScope.GUILDS));
    }
}
