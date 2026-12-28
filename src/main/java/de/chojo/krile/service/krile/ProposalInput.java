/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import de.chojo.krile.data.access.ProposalData.ProposalKind;
import org.jspecify.annotations.Nullable;

/**
 * A change to a tag that a user who does not own the repository proposes.
 *
 * @param kind         what the proposal does
 * @param tagId        the id of the tag to change or delete; a new tag takes its id from {@code tag}
 * @param baseRevision the revision of the tag the proposal starts from, for a change or a deletion
 * @param tag          the proposed tag, for a new tag or a change
 * @param message      what the author writes about it for the owners
 */
public record ProposalInput(
        @Nullable ProposalKind kind,
        @Nullable String tagId,
        @Nullable Integer baseRevision,
        @Nullable KrileTagInput tag,
        @Nullable String message) {}
