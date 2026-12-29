/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.publicapi;

import com.google.inject.Inject;
import de.chojo.krile.api.ApiBodies;
import de.chojo.krile.api.ApiError;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.RequestTransaction;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.service.FieldErrors;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.TagContent;
import de.chojo.krile.service.TagLook;
import de.chojo.krile.util.LanguageTexts;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiRequestBody;
import io.javalin.openapi.OpenApiResponse;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shows the content of a tag as Krile sends it and the rules it breaks, without a repository and without logging in,
 * so the tag editors can check what they show while it is written. It applies the checks of the import and of saving,
 * runs without a request transaction and touches no database.
 */
public class PreviewRoutes implements ApiRoutes {
    public static final String PREVIEW = "/api/v1/preview";
    /**
     * The query parameter with the language of the texts on a card, such as {@code de}.
     */
    public static final String LANGUAGE = "language";
    /**
     * Most characters of content the preview takes.
     */
    public static final int MAX_CONTENT = 100_000;

    private final LanguageTexts texts;

    @Inject
    public PreviewRoutes(LanguageTexts texts) {
        this.texts = texts;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.post(PREVIEW, this::preview, Role.ANYONE, RequestTransaction.SKIP);
    }

    @OpenApi(
            summary = "Check the content of a tag and show it as Krile sends it",
            operationId = "previewTag",
            path = PREVIEW,
            methods = HttpMethod.POST,
            tags = {"Preview"},
            queryParams = {
                @OpenApiParam(name = LANGUAGE, description = "Language of the texts on a card, English by default")
            },
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = TagPreviewInput.class), required = true),
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = TagPreview.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class))
            })
    private void preview(Context ctx) {
        TagPreviewInput input = ApiBodies.read(ctx, TagPreviewInput.class);
        TagType type = input.type();
        String content = input.content();
        if (type == null || content == null) throw new Refusal(RefusalCode.BAD_REQUEST);
        if (content.length() > MAX_CONTENT) {
            ctx.json(new TagPreview(
                    List.of(), null, Map.of("content", FieldErrors.TOO_LONG), null, TagContent.Cards.NONE));
            return;
        }
        FieldErrors errors = new FieldErrors();
        String image = errors.httpsUrl("image", input.image(), TagLook.MAX_IMAGE);
        TagLook look = TagLook.check(
                type,
                image,
                content,
                input.layout(),
                input.accent(),
                input.images(),
                input.thumbnail(),
                input.steps(),
                input.defaultVariant(),
                errors);
        CardMeta card = look.card(type, image, content);
        boolean enhanceMarkdown = !Boolean.FALSE.equals(input.enhanceMarkdown());
        TagContent.Checked checked =
                TagContent.check(type, content, enhanceMarkdown, Boolean.TRUE.equals(input.related()), card);
        Map<String, String> broken = new LinkedHashMap<>(errors.all());
        checked.errors().forEach(broken::putIfAbsent);
        TagContent.Cards cards = broken.isEmpty()
                ? TagContent.cards(content, enhanceMarkdown, card, "", texts.of(ctx.queryParam(LANGUAGE)))
                : TagContent.Cards.NONE;
        ctx.json(new TagPreview(checked.pages(), checked.message(), broken, checked.detail(), cards));
    }

    /**
     * The content to check.
     *
     * @param type            the type of the tag
     * @param content         the markdown of a text tag, or the JSON of an embed or components tag
     * @param enhanceMarkdown whether the markdown of a text tag is enhanced; true if left out
     * @param related         whether the tag shows a menu of related tags, which takes room of a components tag; false if
     *                        left out
     * @param image           the https address of the single image of a text tag, or null
     * @param layout          {@code CARD} to show a text tag as a card, {@code PLAIN} or null for a plain message
     * @param accent          the accent colour of a card as {@code #rrggbb}, or null
     * @param images          the gallery of a card, or null for none
     * @param thumbnail       the https address of the thumbnail of a card, or null
     * @param steps           whether the pages of a card are steps; false if left out
     * @param defaultVariant  the name of the variant shown first, or null
     */
    public record TagPreviewInput(
            @Nullable TagType type,
            @Nullable String content,
            @Nullable Boolean enhanceMarkdown,
            @Nullable Boolean related,
            @Nullable String image,
            @Nullable TagLayout layout,
            @Nullable String accent,
            @Nullable List<GalleryImage> images,
            @Nullable String thumbnail,
            @Nullable Boolean steps,
            @Nullable String defaultVariant) {}

    /**
     * A tag's content as Krile sends it.
     *
     * @param pages   the pages of a text tag; empty for other types
     * @param message the message of an embed or components tag as Krile reads it, as JSON: an object with
     *                {@code content} and {@code embeds}, or the list of components; null for a text tag and while a rule
     *                is broken
     * @param errors  the broken rule of each field, such as {@code content: invalid-components} or {@code accent:
     *                invalid-format}
     * @param detail  what is wrong in the words of the parser, such as the path of a refused component; null if nothing
     *                is
     * @param cards   the cards of a text tag shown as a card, as Components V2 JSON; empty for a plain tag and while a
     *                rule is broken
     */
    public record TagPreview(
            List<String> pages,
            @Nullable String message,
            Map<String, String> errors,
            @Nullable String detail,
            TagContent.Cards cards) {}
}
