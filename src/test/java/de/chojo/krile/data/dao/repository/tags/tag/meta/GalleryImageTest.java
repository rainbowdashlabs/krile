/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags.tag.meta;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GalleryImageTest {
    @Test
    void readsAddressesAndObjects() {
        assertEquals(
                List.of(
                        new GalleryImage("https://example.com/one.png", null),
                        new GalleryImage("https://example.com/two.png", "Two")),
                GalleryImage.read(List.of(
                        " https://example.com/one.png ",
                        Map.of("url", "https://example.com/two.png", "description", " Two "))));
        assertEquals(List.of(), GalleryImage.read(null));
    }

    @Test
    void aBlankDescriptionCountsAsNone() {
        assertNull(GalleryImage.of("https://example.com/one.png", "  ").description());
    }

    @Test
    void refusesWhatDiscordWouldNotShow() {
        assertThrows(
                IllegalArgumentException.class,
                () -> GalleryImage.read(Collections.nCopies(GalleryImage.MAX_IMAGES + 1, "https://example.com/a.png")));
        assertThrows(IllegalArgumentException.class, () -> GalleryImage.read(List.of("ftp://example.com/a.png")));
        assertThrows(IllegalArgumentException.class, () -> GalleryImage.read(List.of("http://example.com/a.png")));
        assertThrows(
                IllegalArgumentException.class,
                () -> GalleryImage.read(List.of("https://example.com/" + "a".repeat(GalleryImage.MAX_URL))));
        assertThrows(
                IllegalArgumentException.class,
                () -> GalleryImage.read(List.of(Map.of("url", "https://example.com/a.png", "descripton", "x"))));
        assertThrows(IllegalArgumentException.class, () -> GalleryImage.read("https://example.com/a.png"));
        assertThrows(IllegalArgumentException.class, () -> GalleryImage.read(List.of("not an address")));
        assertThrows(IllegalArgumentException.class, () -> GalleryImage.read(List.of(Map.of("description", "x"))));
        assertThrows(IllegalArgumentException.class, () -> GalleryImage.read(List.of(42)));
        assertThrows(
                IllegalArgumentException.class,
                () -> GalleryImage.read(List.of(Map.of("url", "https://example.com/a.png", "description", 1))));
        assertThrows(
                IllegalArgumentException.class,
                () -> GalleryImage.of("https://example.com/a.png", "x".repeat(GalleryImage.MAX_DESCRIPTION + 1)));
    }

    @Test
    void theStoredFormReadsBack() {
        List<GalleryImage> images = List.of(
                new GalleryImage("https://example.com/one.png", null),
                new GalleryImage("https://example.com/two.png", "Two"));

        assertEquals(images, GalleryImage.fromJson(GalleryImage.toJson(images)));
        assertNull(GalleryImage.toJson(List.of()));
        assertEquals(List.of(), GalleryImage.fromJson(null));
    }
}
