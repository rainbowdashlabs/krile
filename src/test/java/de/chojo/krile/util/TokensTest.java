/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.util;

import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokensTest {
    @Test
    void tokensAreRandom32ByteValues() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 100; i++) tokens.add(Tokens.generate());

        assertEquals(100, tokens.size());
        assertEquals(32, Base64.getUrlDecoder().decode(tokens.iterator().next()).length);
    }

    @Test
    void hashMatchesOnlyItsToken() {
        String token = Tokens.generate();
        byte[] hash = Tokens.hash(token);

        assertEquals(32, hash.length);
        assertTrue(Tokens.matches(token, hash));
        assertFalse(Tokens.matches(Tokens.generate(), hash));
        assertFalse(Tokens.matches(token + "x", hash));
    }
}
