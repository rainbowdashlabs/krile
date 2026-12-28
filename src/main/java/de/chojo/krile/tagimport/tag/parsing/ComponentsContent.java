/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.tagimport.tag.parsing;

import de.chojo.krile.tagimport.exception.ParsingException;
import net.dv8tion.jda.api.components.Component;
import net.dv8tion.jda.api.components.MessageTopLevelComponentUnion;
import net.dv8tion.jda.api.components.mediagallery.MediaGallery;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.components.tree.MessageComponentTree;
import net.dv8tion.jda.api.components.utils.ComponentDeserializer;
import net.dv8tion.jda.api.components.utils.ComponentIterator;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.utils.data.DataArray;
import net.dv8tion.jda.api.utils.data.DataObject;
import net.dv8tion.jda.api.utils.data.DataType;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The content of a {@code COMPONENTS} tag: Discord's Components V2 as JSON, either an array of top-level components or
 * an object holding them under {@code components}, as message generators write it.
 * <p>
 * Krile allows the components it can show without handling clicks: containers, sections, text displays, thumbnails,
 * media galleries, separators and action rows of link buttons. Interactive buttons and select menus are refused, as
 * Krile cannot answer them, and files, as Krile hosts none. A message holds {@value #MAX_COMPONENTS} components and
 * {@value #MAX_TEXT} characters of text; Krile's own row of info and delete buttons takes {@value #OWN_ROW} of the
 * components, and the menu of related tags another {@value #RELATED_ROW}. A section holds at most three texts, an
 * action row five buttons and a media gallery ten items, as Discord takes no more.
 */
public final class ComponentsContent {
    /**
     * Most components in a message.
     */
    public static final int MAX_COMPONENTS = Message.MAX_COMPONENT_COUNT_IN_COMPONENT_TREE;
    /**
     * Most characters of text in a message.
     */
    public static final int MAX_TEXT = Message.MAX_CONTENT_LENGTH_COMPONENT_V2;
    /**
     * Components of Krile's row of info and delete buttons below a tag.
     */
    public static final int OWN_ROW = 3;
    /**
     * Components of the row with the menu of related tags.
     */
    public static final int RELATED_ROW = 2;

    private static final int LINK_STYLE = 5;
    private static final int ROW_BUTTONS = 5;
    private static final Map<Integer, String> ALLOWED = Map.of(
            Component.Type.ACTION_ROW.getKey(), "action row",
            Component.Type.BUTTON.getKey(), "button",
            Component.Type.SECTION.getKey(), "section",
            Component.Type.TEXT_DISPLAY.getKey(), "text display",
            Component.Type.THUMBNAIL.getKey(), "thumbnail",
            Component.Type.MEDIA_GALLERY.getKey(), "media gallery",
            Component.Type.SEPARATOR.getKey(), "separator",
            Component.Type.CONTAINER.getKey(), "container");

    private ComponentsContent() {}

    /**
     * How a content breaks the rules.
     */
    public enum Problem {
        /**
         * Not valid JSON, not Components V2, or a component Krile does not allow.
         */
        INVALID,
        /**
         * More components than a message holds next to Krile's own.
         */
        TOO_MANY,
        /**
         * More text than a message holds.
         */
        TOO_LONG
    }

    /**
     * A content that breaks the rules.
     */
    public static final class InvalidComponents extends ParsingException {
        private final Problem problem;

        InvalidComponents(Problem problem, String message) {
            super(message);
            this.problem = problem;
        }

        InvalidComponents(String message, Throwable cause) {
            super(message, cause);
            this.problem = Problem.INVALID;
        }

        /**
         * How the content breaks the rules.
         *
         * @return the problem
         */
        public Problem problem() {
            return problem;
        }
    }

    /**
     * The components a tag may use.
     *
     * @param related whether the tag shows a menu of related tags
     * @return the number of components left next to Krile's own rows
     */
    public static int available(boolean related) {
        return MAX_COMPONENTS - OWN_ROW - (related ? RELATED_ROW : 0);
    }

    /**
     * Reads and checks a content.
     *
     * @param json    the content
     * @param related whether the tag shows a menu of related tags
     * @return the top-level components
     * @throws InvalidComponents if the content breaks a rule
     */
    public static List<MessageTopLevelComponentUnion> parse(String json, boolean related) throws InvalidComponents {
        DataArray array = array(json);
        MessageComponentTree tree;
        try {
            for (int i = 0; i < array.length(); i++) {
                check(object(array, i), "components[" + i + "]");
            }
            tree = new ComponentDeserializer(List.of()).deserializeAsTree(MessageComponentTree.class, array);
        } catch (RuntimeException e) {
            throw new InvalidComponents("The components are not valid: " + e.getMessage(), e);
        }
        List<MessageTopLevelComponentUnion> components = tree.getComponents();
        if (components.isEmpty()) throw new InvalidComponents(Problem.INVALID, "The tag holds no components.");
        long count = ComponentIterator.createStream(components).count();
        if (count > available(related)) {
            throw new InvalidComponents(
                    Problem.TOO_MANY,
                    "The tag uses %d components, but only %d fit next to Krile's own."
                            .formatted(count, available(related)));
        }
        int text = ComponentIterator.createStream(components)
                .filter(TextDisplay.class::isInstance)
                .mapToInt(component -> ((TextDisplay) component).getContent().length())
                .sum();
        if (text > MAX_TEXT) {
            throw new InvalidComponents(
                    Problem.TOO_LONG,
                    "The tag holds %d characters of text, but at most %d fit.".formatted(text, MAX_TEXT));
        }
        return components;
    }

    /**
     * The text of a content, as far as it can be read, for places that show a tag as text.
     *
     * @param json the content
     * @return the text of its text displays, one per line; empty if the content can not be read
     */
    public static String text(String json) {
        try {
            return text(new ComponentDeserializer(List.of())
                    .deserializeAsTree(MessageComponentTree.class, array(json))
                    .getComponents());
        } catch (InvalidComponents | RuntimeException e) {
            return "";
        }
    }

    private static String text(List<MessageTopLevelComponentUnion> components) {
        return ComponentIterator.createStream(components)
                .filter(TextDisplay.class::isInstance)
                .map(component -> ((TextDisplay) component).getContent())
                .collect(Collectors.joining("\n"));
    }

    private static DataArray array(String json) throws InvalidComponents {
        String trimmed = json.strip();
        try {
            if (trimmed.startsWith("[")) return DataArray.fromJson(trimmed);
            DataObject object = DataObject.fromJson(trimmed);
            if (object.isType("components", DataType.ARRAY)) return object.getArray("components");
        } catch (RuntimeException e) {
            throw new InvalidComponents("The components are not valid JSON: " + e.getMessage(), e);
        }
        throw new InvalidComponents(
                Problem.INVALID, "The components need to be an array, or an object with an array under components.");
    }

    private static DataObject object(DataArray array, int index) throws InvalidComponents {
        if (!array.isType(index, DataType.OBJECT)) {
            throw new InvalidComponents(Problem.INVALID, "Every component needs to be an object.");
        }
        return array.getObject(index);
    }

    private static void limit(DataObject component, String key, int max, String path, String what)
            throws InvalidComponents {
        int count =
                component.isType(key, DataType.ARRAY) ? component.getArray(key).length() : 0;
        if (count == 0) throw new InvalidComponents(Problem.INVALID, "%s holds no %s.".formatted(path, what));
        if (count > max) {
            throw new InvalidComponents(
                    Problem.TOO_MANY, "%s holds %d %s, but at most %d fit.".formatted(path, count, what, max));
        }
    }

    private static void check(DataObject component, String path) throws InvalidComponents {
        int type = component.getInt("type", -1);
        if (!ALLOWED.containsKey(type)) {
            throw new InvalidComponents(
                    Problem.INVALID,
                    "%s has type %d, which Krile does not allow. Krile allows %s."
                            .formatted(path, type, String.join(", ", ALLOWED.values())));
        }
        if (type == Component.Type.BUTTON.getKey() && component.getInt("style", -1) != LINK_STYLE) {
            throw new InvalidComponents(
                    Problem.INVALID,
                    "%s is a button that is not a link. Krile allows link buttons only.".formatted(path));
        }
        if (type == Component.Type.SECTION.getKey())
            limit(component, "components", Section.MAX_COMPONENTS, path, "texts");
        if (type == Component.Type.ACTION_ROW.getKey()) limit(component, "components", ROW_BUTTONS, path, "buttons");
        if (type == Component.Type.MEDIA_GALLERY.getKey())
            limit(component, "items", MediaGallery.MAX_ITEMS, path, "items");
        if (component.isType("components", DataType.ARRAY)) {
            DataArray children = component.getArray("components");
            for (int i = 0; i < children.length(); i++) {
                check(object(children, i), path + ".components[" + i + "]");
            }
        }
        if (component.isType("accessory", DataType.OBJECT)) {
            check(component.getObject("accessory"), path + ".accessory");
        }
    }
}
