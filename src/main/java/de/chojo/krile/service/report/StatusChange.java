/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.report;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

/**
 * A change of the update status of a repository that is worth a report.
 *
 * @param failure the new failure message, or null when the repository updates again
 */
public record StatusChange(@Nullable String failure) {
    /**
     * Decides whether the status changed in a way worth a report. A repository that starts failing, fails with a
     * different message, or updates again after failing is reported. Repeating the same status is not.
     *
     * @param before failure message before the update, or null when it succeeded
     * @param after  failure message after the update, or null when it succeeded
     * @return the change, or empty when nothing is to be reported
     */
    public static Optional<StatusChange> of(@Nullable String before, @Nullable String after) {
        if (Objects.equals(before, after)) return Optional.empty();
        return Optional.of(new StatusChange(after));
    }

    /**
     * Whether the repository updates again after failing.
     *
     * @return true when the repository recovered
     */
    public boolean recovered() {
        return failure == null;
    }
}
