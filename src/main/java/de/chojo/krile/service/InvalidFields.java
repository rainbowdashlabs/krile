/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A refusal of input whose fields break their rules. Each entry maps the path of a field, such as {@code name} or
 * {@code aliases.2}, to the stable code of the rule it breaks, which the web interface translates next to the field.
 */
public class InvalidFields extends Refusal {
    private final Map<String, String> fields;

    public InvalidFields(Map<String, String> fields) {
        super(RefusalCode.INVALID_FIELDS);
        this.fields = Map.copyOf(fields);
    }

    public Map<String, String> fields() {
        return fields;
    }

    /**
     * The same broken rules for fields that sit below another one, such as the tag inside a proposal.
     *
     * @param prefix the path of the outer field, with its separator
     * @return the refusal with every path prefixed
     */
    public InvalidFields below(String prefix) {
        Map<String, String> prefixed = new LinkedHashMap<>();
        fields.forEach((field, code) -> prefixed.put(prefix + field, code));
        return new InvalidFields(prefixed);
    }
}
