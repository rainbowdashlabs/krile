/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag.meta;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CardMetaTest {
    @Test
    void readsColoursWithAndWithoutHash() {
        assertEquals(0x7f5af0, CardMeta.colour("#7f5af0"));
        assertEquals(0x7f5af0, CardMeta.colour("7F5AF0"));
    }

    @Test
    void refusesColoursThatAreNotSixHexDigits() {
        assertThrows(IllegalArgumentException.class, () -> CardMeta.colour("#7f5af"));
        assertThrows(IllegalArgumentException.class, () -> CardMeta.colour("#7f5afg"));
    }

    @Test
    void writesColoursAsLowercaseHex() {
        assertEquals("#00a0ff", CardMeta.hex(0x00a0ff));
    }
}
