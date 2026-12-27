/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.publicapi;

import com.google.inject.Inject;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.Links;
import de.chojo.krile.configuration.elements.WebTheme;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiRequired;
import io.javalin.openapi.OpenApiResponse;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What every page of the web interface needs from this instance: the theme policy and the links of its footer.
 */
public class InstanceRoutes implements ApiRoutes {
    /**
     * The theme policy, in the shape the theme of the web interface reads.
     */
    public static final String THEME = "/api/v1/theme";

    /**
     * The links shown in the footer.
     */
    public static final String LINKS = "/api/v1/links";

    private final Configuration configuration;

    @Inject
    public InstanceRoutes(Configuration configuration) {
        this.configuration = configuration;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.get(THEME, this::theme, Role.ANYONE);
        routes.get(LINKS, this::links, Role.ANYONE);
    }

    @OpenApi(
            summary = "The theme policy",
            operationId = "theme",
            path = THEME,
            methods = HttpMethod.GET,
            tags = {"Instance"},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = Theme.class))})
    private void theme(Context ctx) {
        WebTheme theme = configuration.main().api().theme();
        ctx.json(new Theme(theme.defaultTheme(), theme.enabledThemes(), theme.allowUserTheme()));
    }

    @OpenApi(
            summary = "The links of the footer",
            operationId = "links",
            path = LINKS,
            methods = HttpMethod.GET,
            tags = {"Instance"},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = FooterLinks.class))})
    private void links(Context ctx) {
        Links links = configuration.main().links();
        ctx.json(new FooterLinks(
                link(links.website()),
                link(links.invite()),
                link(links.support()),
                link(links.privacy()),
                link(links.tos())));
    }

    private static @Nullable String link(String link) {
        return link == null || link.isBlank() ? null : link;
    }

    /**
     * The theme policy.
     *
     * @param defaultTheme   the theme shown until a user chooses another
     * @param enabledThemes  the themes users may choose from, empty for every theme
     * @param allowUserTheme whether users choose their own theme
     */
    public record Theme(
            @OpenApiRequired String defaultTheme,
            @OpenApiRequired List<String> enabledThemes,
            boolean allowUserTheme) {}

    /**
     * The links of the footer; a link this instance does not set is {@code null}.
     *
     * @param docs    the documentation
     * @param invite  the address that adds Krile to a server
     * @param support the support server
     * @param privacy the privacy policy
     * @param tos     the terms of service
     */
    public record FooterLinks(
            @OpenApiRequired @Nullable String docs,
            @OpenApiRequired @Nullable String invite,
            @OpenApiRequired @Nullable String support,
            @OpenApiRequired @Nullable String privacy,
            @OpenApiRequired @Nullable String tos) {}
}
