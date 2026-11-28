/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

/**
 * The HTTP API that lets repositories ask for an update, for example from a CI workflow after a push.
 * <p>
 * It is off by default, so a deployment opens no port until the API is enabled.
 */
@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "CanBeFinal"})
public class Api {
    private boolean enabled = false;
    private String host = "0.0.0.0";
    private int port = 8080;
    private String url = "";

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
     * The public base URL of the API, for example {@code https://krile.example.com}. It is shown in the message with
     * a new token; empty when unknown.
     *
     * @return the base URL without a trailing slash, or an empty string
     */
    public String url() {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
