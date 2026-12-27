/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import de.chojo.krile.tagimport.exception.ParsingException;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds tag blocks in a Markdown document.
 * <p>
 * A block starts with an HTML comment whose body is the tag meta and ends with a closing comment:
 *
 * <pre>
 * &lt;!-- tag-start
 * tag: install
 * --&gt;
 * Text of the tag
 * &lt;!-- tag-end --&gt;
 * </pre>
 * <p>
 * The start comment may also close with {@code --->}. Blocks cannot be nested.
 */
public final class AnnotationParser {
    private static final Pattern START = Pattern.compile("^\\s*<!--\\s*tag-start\\b(.*)$");
    private static final Pattern END = Pattern.compile("^\\s*<!--\\s*tag-end\\s*-{2,}>\\s*$");
    private static final Pattern CLOSE = Pattern.compile("-{2,}>");

    private AnnotationParser() {}

    /**
     * Finds all blocks of a document.
     *
     * @param text the document
     * @return the blocks in order
     * @throws ParsingException when the markers do not form complete, non-nested blocks; the message contains the line
     */
    public static List<Block> parse(String text) throws ParsingException {
        List<String> lines = lines(text);
        List<Block> blocks = new ArrayList<>();
        int start = 0;
        StringBuilder meta = null;
        int contentStart = 0;
        for (int index = 0; index < lines.size(); index++) {
            int number = index + 1;
            String line = lines.get(index);
            if (meta != null && contentStart == 0) {
                if (START.matcher(line).matches() || END.matcher(line).matches()) {
                    throw new ParsingException(
                            "Line %d: the tag-start of line %d is not closed with -->".formatted(number, start));
                }
                Matcher close = CLOSE.matcher(line);
                if (close.find()) {
                    requireNothingAfter(line, close, number);
                    meta.append(line, 0, close.start());
                    contentStart = number + 1;
                    continue;
                }
                meta.append(line).append('\n');
                continue;
            }
            Matcher startMatcher = START.matcher(line);
            if (startMatcher.matches()) {
                if (meta != null) {
                    throw new ParsingException("Line %d: tag-start inside the block of line %d, blocks cannot be nested"
                            .formatted(number, start));
                }
                start = number;
                meta = new StringBuilder();
                String rest = startMatcher.group(1);
                Matcher close = CLOSE.matcher(rest);
                if (close.find()) {
                    requireNothingAfter(rest, close, number);
                    meta.append(rest, 0, close.start());
                    contentStart = number + 1;
                } else {
                    if (!rest.isBlank()) meta.append(rest).append('\n');
                    contentStart = 0;
                }
                continue;
            }
            if (END.matcher(line).matches()) {
                if (meta == null) throw new ParsingException("Line %d: tag-end without tag-start".formatted(number));
                blocks.add(new Block(
                        meta.toString(), content(lines, contentStart, number - 1), start, contentStart, number));
                meta = null;
                contentStart = 0;
            }
        }
        if (meta != null) {
            throw new ParsingException("Line %d: tag-start without tag-end".formatted(start));
        }
        return blocks;
    }

    private static void requireNothingAfter(String text, Matcher close, int number) throws ParsingException {
        if (!text.substring(close.end()).isBlank()) {
            throw new ParsingException("Line %d: text after the tag-start comment, the tag text starts on the next line"
                    .formatted(number));
        }
    }

    /**
     * Splits on line feeds only, as git does when it counts lines for blame, so line numbers match the blame.
     *
     * @param text the document
     * @return the lines without line endings
     */
    private static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\n", -1))
            lines.add(line.endsWith("\r") ? line.substring(0, line.length() - 1) : line);
        if (!lines.isEmpty() && lines.getLast().isEmpty()) lines.removeLast();
        return lines;
    }

    private static String content(List<String> lines, int first, int last) {
        if (first > last) return "";
        return String.join("\n", lines.subList(first - 1, last)).strip();
    }

    /**
     * A tag block.
     *
     * @param meta         yaml of the start comment
     * @param content      text between the comments, without surrounding blank lines
     * @param startLine    line of the start comment, starting at 1
     * @param contentLine  first line after the start comment
     * @param endLine      line of the end comment
     */
    public record Block(String meta, String content, int startLine, int contentLine, int endLine) {}
}
