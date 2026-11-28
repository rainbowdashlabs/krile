/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.util;

/**
 * A repository offered by an autocompletion.
 *
 * @param id         id of the repository
 * @param identifier identifier shown to the user
 */
public record CompletedRepository(int id, String identifier) {}
