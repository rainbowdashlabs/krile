/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands;

import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.UpdateCooldown;
import de.chojo.krile.tagimport.ImportStep;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefusalReplyTest {
    private static final Path ENGLISH = Path.of("src/main/resources/locale/default/en.ftl");
    private static String messages;

    @BeforeAll
    static void readMessages() throws IOException {
        messages = Files.readString(ENGLISH);
    }

    private static void assertMessageExists(String key, Object source) {
        assertTrue(
                Pattern.compile("^" + Pattern.quote(key) + " =", Pattern.MULTILINE)
                        .matcher(messages)
                        .find(),
                source + " -> " + key);
    }

    private static Refusal refusalOf(RefusalCode code) {
        return code == RefusalCode.UPDATE_COOLDOWN ? new UpdateCooldown(Instant.now(), 5) : new Refusal(code);
    }

    @Test
    void everyRefusalRepliesWithAnExistingMessage() {
        for (RefusalCode code : RefusalCode.values()) {
            assertMessageExists(RefusalReply.of(refusalOf(code)).key(), code);
        }
    }

    @Test
    void everyImportStepRepliesWithItsOwnExistingMessage() {
        for (ImportStep step : ImportStep.values()) {
            assertMessageExists(RefusalReply.progressKey(step), step);
        }
        assertEquals(
                ImportStep.values().length,
                Arrays.stream(ImportStep.values())
                        .map(RefusalReply::progressKey)
                        .distinct()
                        .count());
    }

    @Test
    void cooldownCarriesItsMinutes() {
        RefusalReply reply = RefusalReply.of(new UpdateCooldown(Instant.now(), 5));

        assertEquals("command-repository-update-message-cooldown", reply.key());
        assertEquals(2, reply.entries().length);
    }

    @Test
    void aCooldownWithoutItsTimesCannotBeCreated() {
        assertThrows(IllegalArgumentException.class, () -> new Refusal(RefusalCode.UPDATE_COOLDOWN));
    }
}
