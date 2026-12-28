/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import java.util.ArrayList;
import java.util.List;

/**
 * The themes the web interface offers. Users choose within them; their choice stays in their browser.
 */
@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "CanBeFinal"})
public class WebTheme {
    private String defaultTheme = "ember";
    private List<String> enabledThemes = new ArrayList<>();
    private boolean allowUserTheme = true;

    /**
     * The theme shown until a user chooses another.
     *
     * @return the key of the theme
     */
    public String defaultTheme() {
        return defaultTheme;
    }

    /**
     * The themes users may choose from.
     *
     * @return the keys of the themes, empty for every theme of the kit
     */
    public List<String> enabledThemes() {
        return List.copyOf(enabledThemes);
    }

    /**
     * Whether users may choose a theme at all.
     *
     * @return true when users choose their own theme
     */
    public boolean allowUserTheme() {
        return allowUserTheme;
    }
}
