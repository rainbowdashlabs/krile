/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VariantMenuTest {
    @Test
    void anOptionHoldsTheTagAndThePositionOfTheVariant() {
        assertEquals("12:3", VariantMenu.value(12, 3));
        assertEquals(Optional.of(new VariantMenu.Choice(12, 3)), VariantMenu.choice("12:3"));
    }

    @Test
    void anythingElseIsNoChoice() {
        assertEquals(Optional.empty(), VariantMenu.choice("12"));
        assertEquals(Optional.empty(), VariantMenu.choice("12:-1"));
        assertEquals(Optional.empty(), VariantMenu.choice("a:1"));
        assertEquals(Optional.empty(), VariantMenu.choice("1:2:3"));
    }
}
