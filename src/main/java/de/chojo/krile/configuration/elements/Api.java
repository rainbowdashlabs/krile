/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import dev.chojo.ocular.override.Env;
import dev.chojo.ocular.override.Overwrite;
import dev.chojo.ocular.override.Prop;

/**
 * The web API: the backend of the web interface, and the endpoint that lets repositories ask for an update, for example
 * from a CI workflow after a push.
 * <p>
 * It is off by default, so a deployment opens no port until the API is enabled.
 */
@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "CanBeFinal"})
public class Api {
    private boolean enabled = false;
    private String host = "0.0.0.0";
    private int port = 8080;

    @Overwrite(env = @Env("KRILE_URL"), prop = @Prop("krile.url"), persist = false)
    private String url = "";

    private DiscordLogin discord = new DiscordLogin();
    private WebTheme theme = new WebTheme();

    public boolean enabled() {
        return enabled;
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    /**
     * The public address of the web interface, for example {@code https://krile.example.com}. The web interface passes
     * {@code /api} on to this API, so the refresh path below this address is shown with a new token; empty when
     * unknown.
     *
     * @return the base URL without a trailing slash, or an empty string
     */
    public String url() {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /**
     * The Discord application users log in to the web interface with.
     *
     * @return the login settings
     */
    public DiscordLogin discord() {
        return discord;
    }

    public WebTheme theme() {
        return theme;
    }
}
