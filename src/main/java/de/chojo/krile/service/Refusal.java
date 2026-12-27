/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * A request a service refuses, with the {@link RefusalCode} that holds the reason and, where one helps, a detail for the user
 * such as the parser error of a repository.
 */
public class Refusal extends RuntimeException {
    private final RefusalCode code;
    private final @Nullable String detail;

    public Refusal(RefusalCode code) {
        this(code, null, null);
    }

    /**
     * Creates a refusal.
     *
     * @param code   why the request is refused; {@link RefusalCode#UPDATE_COOLDOWN} only through {@link UpdateCooldown}
     * @param detail the detail for the user, or null
     * @param cause  the failure behind the refusal, or null
     */
    public Refusal(RefusalCode code, @Nullable String detail, @Nullable Throwable cause) {
        super(code.code(), cause, false, false);
        if (code == RefusalCode.UPDATE_COOLDOWN && !(this instanceof UpdateCooldown)) {
            throw new IllegalArgumentException("A cooldown is refused through UpdateCooldown");
        }
        this.code = code;
        this.detail = detail;
    }

    public RefusalCode code() {
        return code;
    }

    /**
     * The detail for the user.
     *
     * @return the detail, or empty when the code alone is the answer
     */
    public Optional<String> detail() {
        return Optional.ofNullable(detail);
    }
}
