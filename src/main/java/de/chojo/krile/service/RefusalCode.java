/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import java.util.Locale;

/**
 * Why a request was refused. The {@link #code() code} is stable: the web interface translates it, and the commands map
 * each one to their own message.
 * <p>
 * Everything a caller may not see is {@link #NOT_FOUND}, so the answer never reveals that it exists.
 */
public enum RefusalCode {
    BAD_REQUEST(400),
    UNAUTHORIZED(401),
    FORBIDDEN(403),
    NOT_FOUND(404),
    SOURCE_URL_INVALID(400),
    IDENTIFIER_INVALID(400),
    SOURCE_UNKNOWN(400),
    REPOSITORY_PARSING(422),
    REPOSITORY_IMPORT(502),
    REPOSITORY_NOT_ADDED(409),
    UPDATE_COOLDOWN(429),
    REPOSITORY_CURRENT(409),
    INVALID_FIELDS(400),
    TAG_CHANGED(409),
    RATE_LIMITED(429),
    PROPOSAL_LIMIT(429),
    PROPOSAL_CLOSED(409),
    REPORT_CHANNEL_PERMISSIONS(400),
    API_DISABLED(503),
    LOGIN_DISABLED(503),
    TOKEN_NONE(409),
    INTERNAL(500);

    private final int status;

    RefusalCode(int status) {
        this.status = status;
    }

    /**
     * The HTTP status the API answers with.
     *
     * @return the status code
     */
    public int status() {
        return status;
    }

    /**
     * The stable code, the constant name in kebab case, such as {@code update-cooldown}.
     *
     * @return the code
     */
    public String code() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
