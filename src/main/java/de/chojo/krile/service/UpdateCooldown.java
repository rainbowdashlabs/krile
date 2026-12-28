/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import java.time.Instant;

/**
 * Refuses an update because the repository was checked too recently.
 */
public class UpdateCooldown extends Refusal {
    private final Instant checked;
    private final int minutes;

    /**
     * Creates the refusal.
     *
     * @param checked when the repository was last checked
     * @param minutes the minutes that have to pass between two checks
     */
    public UpdateCooldown(Instant checked, int minutes) {
        super(RefusalCode.UPDATE_COOLDOWN);
        this.checked = checked;
        this.minutes = minutes;
    }

    public Instant checked() {
        return checked;
    }

    public int minutes() {
        return minutes;
    }
}
