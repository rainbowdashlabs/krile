/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import dev.chojo.ocular.override.Env;
import dev.chojo.ocular.override.Overwrite;
import dev.chojo.ocular.override.Prop;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "CanBeFinal", "MismatchedQueryAndUpdateOfCollection"})
public class BaseSettings {
    @Overwrite(env = @Env("KRILE_TOKEN"), prop = @Prop("krile.token"), persist = false)
    private String token = "";

    private List<Long> botOwner = new ArrayList<>();
    private long botGuild = 0L;
    private boolean testMode = false;

    /**
     * The bot token. {@code KRILE_TOKEN} in the environment or the {@code krile.token} property replaces the one in
     * the file, so a local setup keeps it out of the file.
     *
     * @return the token
     */
    public String token() {
        return token;
    }

    /**
     * The application id of the bot, read from its token, whose first part is the bot's user id in Base64; for a bot
     * that id is also the id of its application. Known before the bot connects.
     *
     * @return the id, or an empty string for a token that holds none
     */
    public String applicationId() {
        String first = token().split("\\.", 2)[0];
        try {
            String id = new String(Base64.getDecoder().decode(padded(first)), StandardCharsets.UTF_8);
            return id.chars().allMatch(Character::isDigit) && !id.isEmpty() ? id : "";
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static String padded(String base64) {
        return base64 + "=".repeat((4 - base64.length() % 4) % 4);
    }

    /**
     * The bot owners.
     *
     * @return the user ids
     */
    public List<Long> botOwners() {
        return List.copyOf(botOwner);
    }

    public boolean isOwner(long id) {
        return botOwner.contains(id);
    }

    public long botGuild() {
        return botGuild;
    }

    /**
     * Whether commands are registered in the bot guild only, so changes show up immediately while developing.
     *
     * @return true in test mode
     */
    public boolean testMode() {
        return testMode;
    }
}
