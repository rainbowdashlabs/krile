/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import net.dv8tion.jda.api.components.selections.SelectOption;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of a tag with variants: an introduction shown above every variant, then the variants, each between a
 * {@code <variant name="…">} line and a {@code </variant>} line.
 *
 * <p>The markers stand on lines of their own. Text above the first variant is the introduction; below a variant only
 * blank lines or further variants may follow, so no text is lost between them.
 *
 * @param intro    the introduction, possibly blank
 * @param variants the variants in the order they are written
 */
public record VariantText(String intro, List<Variant> variants) {
    /**
     * Most variants a tag may have, the number of options a Discord select menu holds.
     */
    public static final int MAX_VARIANTS = 25;

    /**
     * Longest name of a variant, the longest label of a select menu option.
     */
    public static final int MAX_NAME = SelectOption.LABEL_MAX_LENGTH;

    private static final Pattern MARKER = Pattern.compile("^\\s*</?variant\\b.*$");
    private static final Pattern OPEN = Pattern.compile("^\\s*<variant\\s+name\\s*=\\s*\"([^\"]*)\"\\s*>\\s*$");
    private static final Pattern CLOSE = Pattern.compile("^\\s*</variant>\\s*$");
    private static final Pattern FENCE = Pattern.compile("^\\s*```[^`]*$");

    /**
     * One variant of a tag.
     *
     * @param name    the name the select menu shows
     * @param content the text of the variant
     */
    public record Variant(String name, String content) {}

    /**
     * Whether a text marks variants, which makes it a tag with variants even when a marker is malformed. Lines inside
     * code blocks are no markers, so a tag can show the markers in a code block.
     *
     * @param text the text of the tag
     * @return true when a line starts with a variant marker
     */
    public static boolean has(String text) {
        boolean code = false;
        for (String line : text.lines().toList()) {
            if (FENCE.matcher(line).matches()) code = !code;
            else if (!code && MARKER.matcher(line).matches()) return true;
        }
        return false;
    }

    /**
     * Reads the introduction and the variants of a text.
     *
     * @param text the text of the tag
     * @return the introduction and the variants
     * @throws IllegalArgumentException with the line of the text that breaks a rule: a marker that is malformed,
     *                                  unclosed or nested, a variant without a name, with a name used twice or too
     *                                  long, an empty variant, text after a variant, or more than {@value #MAX_VARIANTS}
     *                                  variants
     */
    public static VariantText parse(String text) {
        List<String> intro = new ArrayList<>();
        List<Variant> variants = new ArrayList<>();
        Set<String> names = new HashSet<>();
        List<String> lines = text.lines().toList();
        String open = null;
        int openLine = 0;
        List<String> content = new ArrayList<>();
        boolean code = false;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            int number = index + 1;
            boolean fence = FENCE.matcher(line).matches();
            if (fence) code = !code;
            boolean markers = !code && !fence;
            if (markers && CLOSE.matcher(line).matches()) {
                if (open == null) throw error(number, "</variant> closes no variant");
                String body = String.join("\n", content).strip();
                if (body.isEmpty()) throw error(openLine, "the variant \"%s\" is empty".formatted(open));
                variants.add(new Variant(open, body));
                open = null;
                content.clear();
                continue;
            }
            if (markers && MARKER.matcher(line).matches()) {
                if (line.strip().startsWith("</"))
                    throw error(number, "a variant ends with </variant> on a line of its own");
                if (open != null) throw error(number, "variants can not be nested");
                Matcher marker = OPEN.matcher(line);
                if (!marker.matches()) throw error(number, "a variant starts with <variant name=\"…\">");
                String name = marker.group(1).strip();
                if (name.isEmpty()) throw error(number, "a variant needs a name");
                if (name.length() > MAX_NAME) {
                    throw error(number, "the name of a variant may be at most %d characters long".formatted(MAX_NAME));
                }
                if (!names.add(name.toLowerCase(Locale.ROOT))) {
                    throw error(number, "the variant \"%s\" is named twice".formatted(name));
                }
                open = name;
                openLine = number;
                continue;
            }
            if (open != null) {
                content.add(line);
            } else if (variants.isEmpty()) {
                intro.add(line);
            } else if (!line.isBlank()) {
                throw error(number, "text after a variant belongs into a variant or above the first one");
            }
        }
        if (open != null) throw error(openLine, "the variant \"%s\" is never closed".formatted(open));
        if (variants.isEmpty()) throw error(1, "a tag with variants needs at least one variant");
        if (variants.size() > MAX_VARIANTS) {
            throw new IllegalArgumentException("a tag may have at most %d variants".formatted(MAX_VARIANTS));
        }
        return new VariantText(String.join("\n", intro).strip(), List.copyOf(variants));
    }

    /**
     * The position of a variant by its name, ignoring case.
     *
     * @param name the name
     * @return the position, or -1 when no variant has that name
     */
    public int indexOf(String name) {
        return indexOf(variants.stream().map(Variant::name).toList(), name);
    }

    /**
     * The position of a name among the names of variants, ignoring case.
     *
     * @param names the names of the variants in their order
     * @param name  the name looked for
     * @return the position, or -1 when no variant has that name
     */
    public static int indexOf(List<String> names, String name) {
        for (int index = 0; index < names.size(); index++) {
            if (names.get(index).equalsIgnoreCase(name.strip())) return index;
        }
        return -1;
    }

    private static IllegalArgumentException error(int line, String message) {
        return new IllegalArgumentException("line %d of the content: %s".formatted(line, message));
    }
}
