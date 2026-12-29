/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service;

import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Collects the broken rules of an input, one per field, and refuses the input with all of them at once.
 */
public final class FieldErrors {
    public static final String REQUIRED = "required";
    public static final String TOO_LONG = "too-long";
    public static final String TOO_MANY = "too-many";
    public static final String INVALID_FORMAT = "invalid-format";
    public static final String DUPLICATE = "duplicate";
    public static final String TAKEN = "taken";
    public static final String UNKNOWN_TAG = "unknown-tag";
    public static final String SELF = "self";
    public static final String NOT_HTTPS = "not-https";
    public static final String INVALID_EMBED = "invalid-embed";
    public static final String INVALID_COMPONENTS = "invalid-components";
    public static final String IMMUTABLE = "immutable";
    public static final String NEEDS_CARD = "needs-card";
    public static final String TEXT_ONLY = "text-only";
    public static final String NOT_WITH_IMAGE = "not-with-image";
    public static final String STEPS = "steps";
    public static final String VARIANTS = "variants";
    public static final String NOT_WITH_VARIANTS = "not-with-variants";
    public static final String UNKNOWN_VARIANT = "unknown-variant";

    private final Map<String, String> errors = new LinkedHashMap<>();

    /**
     * Records a broken rule, unless the field already has one.
     *
     * @param field the path of the field
     * @param code  the code of the rule
     */
    public void add(String field, String code) {
        errors.putIfAbsent(field, code);
    }

    /**
     * Checks a text that must be given.
     *
     * @param field the path of the field
     * @param value the text
     * @param max   the most characters it may have
     * @return the stripped text, or an empty one if it breaks a rule
     */
    public String required(String field, @Nullable String value, int max) {
        String text = optional(field, value, max);
        if (text == null) {
            add(field, REQUIRED);
            return "";
        }
        return text;
    }

    /**
     * Checks a text that may be left out.
     *
     * @param field the path of the field
     * @param value the text
     * @param max   the most characters it may have
     * @return the stripped text, or null if it is blank or breaks a rule
     */
    public @Nullable String optional(String field, @Nullable String value, int max) {
        if (value == null || value.isBlank()) return null;
        String text = value.strip();
        if (text.length() > max) {
            add(field, TOO_LONG);
            return null;
        }
        return text;
    }

    /**
     * Checks a text against a pattern.
     *
     * @param field   the path of the field
     * @param value   the text
     * @param pattern the pattern the whole text must match
     * @return the text, or an empty one if it breaks a rule
     */
    public String matching(String field, @Nullable String value, Pattern pattern) {
        if (value == null || value.isEmpty()) {
            add(field, REQUIRED);
            return "";
        }
        if (!pattern.matcher(value).matches()) {
            add(field, INVALID_FORMAT);
            return "";
        }
        return value;
    }

    /**
     * Checks a list of names, such as categories or aliases: each given, not too long and only once, ignoring case.
     *
     * @param field      the path of the list
     * @param values     the names
     * @param maxEntries the most names the list may hold
     * @param max        the most characters a name may have
     * @return the stripped names that keep the rules
     */
    public List<String> names(String field, List<String> values, int maxEntries, int max) {
        if (values.size() > maxEntries) add(field, TOO_MANY);
        Set<String> seen = new HashSet<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            String name = required(entry(field, i), values.get(i), max);
            if (name.isEmpty()) continue;
            if (!seen.add(name.toLowerCase(Locale.ROOT))) {
                add(entry(field, i), DUPLICATE);
                continue;
            }
            names.add(name);
        }
        return names;
    }

    /**
     * Checks an address that may be left out and must use {@code https}.
     *
     * @param field the path of the field
     * @param value the address
     * @param max   the most characters it may have
     * @return the address, or null if it is blank or breaks a rule
     */
    public @Nullable String httpsUrl(String field, @Nullable String value, int max) {
        String text = optional(field, value, max);
        if (text == null) return null;
        try {
            URI uri = new URI(text);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null) return text;
            add(field, NOT_HTTPS);
        } catch (URISyntaxException e) {
            add(field, INVALID_FORMAT);
        }
        return null;
    }

    /**
     * Checks the id of a Discord user or guild.
     *
     * @param field the path of the field
     * @param value the id as text
     * @return the id, or null if it is blank or breaks a rule
     */
    public @Nullable Long snowflake(String field, @Nullable String value) {
        if (value == null || value.isBlank()) return null;
        if (value.matches("[0-9]{17,20}")) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                add(field, INVALID_FORMAT);
                return null;
            }
        }
        add(field, INVALID_FORMAT);
        return null;
    }

    /**
     * The path of an entry of a list field.
     *
     * @param field the list field
     * @param index the index of the entry
     * @return the path, such as {@code aliases.2}
     */
    public static String entry(String field, int index) {
        return field + "." + index;
    }

    /**
     * Whether no rule is broken.
     *
     * @return true if the input is valid so far
     */
    public boolean isEmpty() {
        return errors.isEmpty();
    }

    /**
     * The broken rules so far.
     *
     * @return the code of the broken rule of each field
     */
    public Map<String, String> all() {
        return Map.copyOf(errors);
    }

    /**
     * Refuses the input if any rule is broken.
     *
     * @throws InvalidFields with every broken rule
     */
    public void throwIfAny() {
        if (!errors.isEmpty()) throw new InvalidFields(errors);
    }

    /**
     * Refuses an input with a single broken rule.
     *
     * @param field the path of the field
     * @param code  the code of the rule
     * @return the refusal to throw
     */
    public static InvalidFields single(String field, String code) {
        return new InvalidFields(Map.of(field, code));
    }
}
