/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag.meta;

import net.dv8tion.jda.api.components.mediagallery.MediaGallery;
import net.dv8tion.jda.api.components.mediagallery.MediaGalleryItem;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One image of the gallery of a card.
 *
 * <p>A tag file writes an image as its address alone, or as an object with {@code url} and {@code description}.
 *
 * @param url         the https address of the image
 * @param description the text read out in place of the image, or null
 */
public record GalleryImage(String url, @Nullable String description) {
    /**
     * Most images a gallery holds.
     */
    public static final int MAX_IMAGES = MediaGallery.MAX_ITEMS;

    /**
     * Longest description of an image.
     */
    public static final int MAX_DESCRIPTION = MediaGalleryItem.MAX_DESCRIPTION_LENGTH;

    /**
     * Longest address of an image.
     */
    public static final int MAX_URL = 1000;

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<GalleryImage>> LIST = new TypeReference<>() {};
    private static final Set<String> KEYS = Set.of("url", "description");

    /**
     * Reads the images a tag file writes.
     *
     * @param written the written images, a list of which each is an address or an object with url and description;
     *                null for none
     * @return the images
     * @throws IllegalArgumentException if they are no list, there are too many, or one has no valid address, an
     *                                  unknown key or too long a description
     */
    public static List<GalleryImage> read(@Nullable Object written) {
        if (written == null) return List.of();
        if (!(written instanceof List<?> values)) {
            throw new IllegalArgumentException("images must be a list, with one image per line starting with -");
        }
        if (values.size() > MAX_IMAGES) {
            throw new IllegalArgumentException("images may list at most %d images".formatted(MAX_IMAGES));
        }
        List<GalleryImage> images = new ArrayList<>();
        for (Object value : values) images.add(readOne(value));
        return List.copyOf(images);
    }

    private static GalleryImage readOne(@Nullable Object value) {
        if (value instanceof String url) return of(url, null);
        if (value instanceof Map<?, ?> map && map.get("url") instanceof String url) {
            List<String> unknown = map.keySet().stream()
                    .map(String::valueOf)
                    .filter(key -> !KEYS.contains(key))
                    .sorted()
                    .toList();
            if (!unknown.isEmpty()) {
                throw new IllegalArgumentException(
                        "an image knows only url and description, not " + String.join(", ", unknown));
            }
            Object description = map.get("description");
            if (description != null && !(description instanceof String)) {
                throw new IllegalArgumentException("the description of an image must be text");
            }
            return of(url, (String) description);
        }
        throw new IllegalArgumentException("an image must be an address, or an object with url and description");
    }

    /**
     * An image with a checked address and description.
     *
     * @param url         the address of the image
     * @param description the description, or null; a blank one counts as none
     * @return the image
     * @throws IllegalArgumentException if the address is not https or too long, or the description is too long
     */
    public static GalleryImage of(String url, @Nullable String description) {
        String text = description == null || description.isBlank() ? null : description.strip();
        if (text != null && text.length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException(
                    "the description of an image may be at most %d characters long".formatted(MAX_DESCRIPTION));
        }
        return new GalleryImage(address(url), text);
    }

    /**
     * Checks the address of an image.
     *
     * @param url the address
     * @return the address without surrounding spaces
     * @throws IllegalArgumentException if the address is not an https address with a host or is too long
     */
    public static String address(String url) {
        String address = url.strip();
        if (address.length() > MAX_URL) {
            throw new IllegalArgumentException("an image address may be at most %d characters long".formatted(MAX_URL));
        }
        try {
            URI uri = new URI(address);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (scheme.equals("https") && uri.getHost() != null) return address;
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("not a valid image address: " + address, e);
        }
        throw new IllegalArgumentException("an image needs an https address, not " + address);
    }

    /**
     * The images as stored.
     *
     * @param images the images
     * @return the images as JSON, or null for none
     */
    public static @Nullable String toJson(List<GalleryImage> images) {
        return images.isEmpty() ? null : JSON.writeValueAsString(images);
    }

    /**
     * The images from what is stored.
     *
     * @param json the stored JSON, or null for none
     * @return the images
     */
    public static List<GalleryImage> fromJson(@Nullable String json) {
        return json == null ? List.of() : List.copyOf(JSON.readValue(json, LIST));
    }

    /**
     * The image as Discord shows it in a gallery.
     *
     * @return the gallery item
     */
    public MediaGalleryItem item() {
        return MediaGalleryItem.fromUrl(url).withDescription(description);
    }
}
