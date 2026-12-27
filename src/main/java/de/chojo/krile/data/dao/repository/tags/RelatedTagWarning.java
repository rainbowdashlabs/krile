/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags;

/**
 * A related tag that was left out during an import.
 *
 * @param tagId   id of the tag that lists the related tag
 * @param related the listed id
 * @param reason  why it was left out
 */
public record RelatedTagWarning(String tagId, String related, Reason reason) {
    /**
     * Why a related tag was left out.
     */
    public enum Reason {
        /**
         * No tag of the repository has this id. Tags of other repositories are unknown as well.
         */
        UNKNOWN,
        /**
         * The tag lists itself.
         */
        SELF
    }
}
