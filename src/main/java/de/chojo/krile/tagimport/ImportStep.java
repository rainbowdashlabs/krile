/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport;

/**
 * The steps adding a repository goes through, in order. A repository Krile already knows skips the cloning and
 * parsing.
 */
public enum ImportStep {
    /** The identifier is being looked up. */
    RESOLVING,
    /** The repository is unknown and is being cloned. */
    CLONING,
    /** The clone is being parsed into tags. */
    PARSING,
    /** The repository is added to the server. */
    ADDED
}
