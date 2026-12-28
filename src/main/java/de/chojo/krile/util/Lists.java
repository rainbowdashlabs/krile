/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.util;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Copies of lists read from request bodies.
 */
public final class Lists {
    private Lists() {}

    /**
     * An unmodifiable copy of a list that keeps null entries, so the rules checking the entries can name them, where
     * {@link List#copyOf} would throw. A missing list becomes an empty one.
     *
     * @param list the list, or null
     * @param <T>  the type of the entries
     * @return the copy
     */
    public static <T> List<@Nullable T> copyKeepingNulls(@Nullable List<@Nullable T> list) {
        return list == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(list));
    }
}
