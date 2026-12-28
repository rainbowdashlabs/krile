/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.demo;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The demo ids put into fixture files in place of {@code ${owners}}, {@code ${members}} and {@code ${guild}}.
 *
 * @param owners  the owners of the seeded repositories
 * @param members further people
 * @param guild   the server reports go to, or null without one
 */
public record Placeholders(
        List<Long> owners, List<Long> members, @Nullable Long guild) {
    public Placeholders {
        owners = List.copyOf(owners);
        members = List.copyOf(members);
    }

    /**
     * Replaces the placeholders in a text, the ids as YAML lists and the server as a number or {@code null}.
     *
     * @param text the text
     * @return the text with the ids
     */
    public String apply(String text) {
        return text.replace("${owners}", owners.toString())
                .replace("${members}", members.toString())
                .replace("${guild}", guild == null ? "null" : guild.toString());
    }
}
