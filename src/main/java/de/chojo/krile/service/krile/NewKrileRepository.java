/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

/**
 * A repository to create on Krile.
 *
 * @param namespace the namespace, lowercase letters, digits and dashes, 3 to 32 characters
 * @param name      the name within the namespace, lowercase letters, digits and dashes, 1 to 64 characters
 * @param settings  its settings; the creator becomes an owner
 */
public record NewKrileRepository(String namespace, String name, KrileRepositorySettings settings) {}
