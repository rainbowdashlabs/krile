/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.chojo.krile.service.InvalidFields;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * The body of every error the web API answers with.
 *
 * @param code    the stable {@link RefusalCode#code() code} the web interface translates
 * @param message a detail for the user, such as the parser error of a repository, or null
 * @param fields  for {@link RefusalCode#INVALID_FIELDS}, the code of the broken rule of each field, by its path
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        String code, @Nullable String message, @Nullable Map<String, String> fields) {
    /**
     * The body of an error without a detail.
     *
     * @param code the code
     * @return the body
     */
    public static ApiError of(RefusalCode code) {
        return new ApiError(code.code(), null, null);
    }

    /**
     * The body of a refusal, with its detail.
     *
     * @param refusal the refusal
     * @return the body
     */
    public static ApiError of(Refusal refusal) {
        Map<String, String> fields = refusal instanceof InvalidFields invalid ? invalid.fields() : null;
        return new ApiError(refusal.code().code(), refusal.detail().orElse(null), fields);
    }
}
