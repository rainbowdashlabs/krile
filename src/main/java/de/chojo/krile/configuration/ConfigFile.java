/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration;

import de.chojo.krile.configuration.elements.Api;
import de.chojo.krile.configuration.elements.BaseSettings;
import de.chojo.krile.configuration.elements.Database;
import de.chojo.krile.configuration.elements.Demo;
import de.chojo.krile.configuration.elements.Repositories;

@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "CanBeFinal"})
public class ConfigFile {
    private BaseSettings baseSettings = new BaseSettings();
    private Database database = new Database();
    private Repositories repositories = new Repositories();
    private Links links = new Links();
    private Api api = new Api();
    private Demo demo = new Demo();

    public BaseSettings baseSettings() {
        return baseSettings;
    }

    public Database database() {
        return database;
    }

    /**
     * The repository settings, with the location of the fixture repositories added in demo mode.
     *
     * @return the settings
     */
    public Repositories repositories() {
        return demo.enabled() ? repositories.with(demo.location()) : repositories;
    }

    public Links links() {
        return links;
    }

    public Api api() {
        return api;
    }

    /**
     * Demo mode for local development.
     *
     * @return the demo settings
     */
    public Demo demo() {
        return demo;
    }
}
