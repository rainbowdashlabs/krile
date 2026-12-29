/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.util;

import dev.goldmensch.fluava.Bundle;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * The bot's texts in a language a web page asks for, so a preview shows a card with the words the bot would use for
 * a reader of that language.
 */
@FunctionalInterface
public interface LanguageTexts {
    /**
     * The texts in a language.
     *
     * @param language the language tag, such as {@code de}; null or blank for English
     * @return the texts, falling back to English where the language has none
     */
    Texts of(@Nullable String language);

    /**
     * The texts of a bundle.
     *
     * @param bundle the bundle of the bot's texts
     * @return the texts by language
     */
    static LanguageTexts of(Bundle bundle) {
        return language -> Texts.of(
                bundle, language == null || language.isBlank() ? Locale.ENGLISH : Locale.forLanguageTag(language));
    }
}
