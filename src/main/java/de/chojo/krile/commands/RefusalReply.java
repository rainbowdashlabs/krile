/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands;

import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.UpdateCooldown;
import de.chojo.krile.tagimport.ImportStep;
import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;
import io.github.kaktushose.jdac.message.placeholder.Entry;
import net.dv8tion.jda.api.utils.TimeFormat;

import static io.github.kaktushose.jdac.message.placeholder.Entry.entry;

/**
 * The message a command replies with when a service refuses: the message key of the refusal and its placeholders.
 * {@link #progressKey(ImportStep)} holds the messages for the steps of adding a repository.
 *
 * @param key     the message key
 * @param entries the placeholders of the message
 */
public record RefusalReply(String key, Entry... entries) {
    /**
     * Runs an action of a command and replies to a refusal it raises.
     *
     * @param event  the command
     * @param action the action
     */
    public static void refusable(CommandEvent event, Runnable action) {
        try {
            action.run();
        } catch (Refusal refusal) {
            RefusalReply reply = of(refusal);
            event.reply(reply.key(), reply.entries());
        }
    }

    /**
     * The reply to a refusal.
     *
     * @param refusal the refusal
     * @return the reply
     */
    public static RefusalReply of(Refusal refusal) {
        String detail = refusal.detail().orElse("");
        return switch (refusal.code()) {
            case UPDATE_COOLDOWN -> cooldown((UpdateCooldown) refusal);
            case SOURCE_URL_INVALID -> new RefusalReply("error-url-invalidsource");
            case IDENTIFIER_INVALID -> new RefusalReply("error-identifier-invalid");
            case SOURCE_UNKNOWN -> new RefusalReply("error-source-invalid");
            case REPOSITORY_PARSING -> new RefusalReply("error-repository-parsing", entry("error", detail));
            case REPOSITORY_NOT_ADDED -> new RefusalReply("command-repository-remove-message-notsubscribed");
            case REPORT_CHANNEL_PERMISSIONS ->
                new RefusalReply("error-report-channel-permissions", entry("channel", detail));
            case API_DISABLED -> new RefusalReply("error-api-disabled");
            case TOKEN_NONE -> new RefusalReply("command-repo-owner-token-message-none", entry("identifier", detail));
            case NOT_FOUND -> new RefusalReply("error-repository-unknown");
            case REPOSITORY_CURRENT -> new RefusalReply("command-repository-update-message-current");
            case REPOSITORY_IMPORT -> new RefusalReply("error-repository-import");
            case BAD_REQUEST,
                    UNAUTHORIZED,
                    FORBIDDEN,
                    LOGIN_DISABLED,
                    INVALID_FIELDS,
                    TAG_CHANGED,
                    RATE_LIMITED,
                    PROPOSAL_LIMIT,
                    PROPOSAL_CLOSED,
                    INTERNAL -> new RefusalReply("error-internal");
        };
    }

    private static RefusalReply cooldown(UpdateCooldown cooldown) {
        return new RefusalReply(
                "command-repository-update-message-cooldown",
                entry("minutes", cooldown.minutes()),
                entry("relative", TimeFormat.RELATIVE.format(cooldown.checked())));
    }

    /**
     * The reply to each step of adding a repository.
     *
     * @param step the step
     * @return the message key of the step
     */
    public static String progressKey(ImportStep step) {
        return switch (step) {
            case RESOLVING -> "command-add-message-resolving";
            case CLONING -> "command-add-message-unknown";
            case PARSING -> "command-add-message-parsing";
            case ADDED -> "command-add-message-added";
        };
    }
}
