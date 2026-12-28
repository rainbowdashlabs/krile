/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

/**
 * A tag on Krile at one of its revisions.
 *
 * @param revision the number of the revision, which a change of the tag starts from
 * @param tag      the tag
 */
public record KrileTagState(int revision, KrileTagInput tag) {}
