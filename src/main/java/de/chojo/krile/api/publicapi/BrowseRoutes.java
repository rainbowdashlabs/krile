/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.publicapi;

import com.google.inject.Inject;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.data.access.BrowseData;
import de.chojo.krile.data.access.BrowseData.RepositorySearch;
import de.chojo.krile.data.access.BrowseData.Suggestion;
import de.chojo.krile.data.access.BrowseData.TagSearch;
import de.chojo.krile.data.access.CategoryData;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.base.TagVariant;
import de.chojo.krile.data.dao.Author;
import de.chojo.krile.data.dao.Category;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.RepositoryMeta;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.GalleryImage;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagLayout;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.service.Ownership;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.TagContent;
import de.chojo.krile.service.krile.ProposalService;
import de.chojo.krile.util.LanguageTexts;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiResponse;
import net.dv8tion.jda.api.entities.User;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The public part of the web interface: searching repositories and tags, the start page's featured repositories, and
 * the pages of one repository and one tag. None of it needs a login.
 * <p>
 * Searches, suggestions and featured repositories only contain public repositories, like {@code /discover}. A
 * repository or tag opened by the identifier of its repository is shown whether that repository is public or not, like
 * {@code /info}.
 */
public class BrowseRoutes implements ApiRoutes {
    /**
     * Searches public repositories.
     */
    public static final String REPOSITORIES = "/api/v1/repositories";

    /**
     * The repositories the start page shows.
     */
    public static final String FEATURED = "/api/v1/featured";

    /**
     * One repository, by its identifier, listed or not. Pages address repositories by identifier rather than by id, so
     * an unlisted repository opens only for someone who knows it.
     */
    public static final String REPOSITORY = "/api/v1/repository";

    /**
     * The tags of one repository.
     */
    public static final String REPOSITORY_TAGS = REPOSITORY + "/tags";

    /**
     * Searches the tags of public repositories.
     */
    public static final String TAGS = "/api/v1/tags";

    /**
     * One tag, by the identifier of its repository and its id within it.
     */
    public static final String TAG = REPOSITORY + "/tag";

    /**
     * Values suggested for a filter of the search.
     */
    public static final String SUGGESTIONS = "/api/v1/suggestions/{kind}";

    private static final String IDENTIFIER = "identifier";
    private static final String IDENTIFIER_DESCRIPTION = "Identifier of the repository, such as github:user/repo";
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int FEATURED_SIZE = 6;

    private final BrowseData browse;
    private final RepositoryData repositories;
    private final CategoryData categories;
    private final OwnerDirectory owners;
    private final Sessions sessions;
    private final Ownership ownership;
    private final LanguageTexts texts;

    @Inject
    public BrowseRoutes(
            BrowseData browse,
            RepositoryData repositories,
            CategoryData categories,
            OwnerDirectory owners,
            Sessions sessions,
            Ownership ownership,
            LanguageTexts texts) {
        this.browse = browse;
        this.repositories = repositories;
        this.categories = categories;
        this.owners = owners;
        this.sessions = sessions;
        this.ownership = ownership;
        this.texts = texts;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.get(REPOSITORIES, this::searchRepositories, Role.ANYONE);
        routes.get(FEATURED, this::featured, Role.ANYONE);
        routes.get(REPOSITORY, this::repository, Role.ANYONE);
        routes.get(REPOSITORY_TAGS, this::repositoryTags, Role.ANYONE);
        routes.get(TAGS, this::searchTags, Role.ANYONE);
        routes.get(TAG, this::tag, Role.ANYONE);
        routes.get(SUGGESTIONS, this::suggestions, Role.ANYONE);
    }

    @OpenApi(
            summary = "Search public repositories",
            operationId = "searchRepositories",
            path = REPOSITORIES,
            methods = HttpMethod.GET,
            tags = {"Browse"},
            queryParams = {
                @OpenApiParam(name = "name", description = "Part of the name or identifier"),
                @OpenApiParam(name = "category", description = "Name of a category"),
                @OpenApiParam(name = "language"),
                @OpenApiParam(name = "platform"),
                @OpenApiParam(name = "user", description = "User or organisation on the platform"),
                @OpenApiParam(name = "page", type = Integer.class, description = "Counted from 0"),
                @OpenApiParam(name = "size", type = Integer.class, description = "At most 50")
            },
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = RepositoryPage.class))})
    private void searchRepositories(Context ctx) {
        int page = page(ctx);
        int size = size(ctx);
        CategoryFilter category = category(ctx);
        if (category.matchesNothing()) {
            ctx.json(new RepositoryPage(List.of(), page, size, 0));
            return;
        }
        BrowseData.Page<BrowseData.RepositorySummary> found = browse.repositories(
                new RepositorySearch(
                        category.id(),
                        ctx.queryParam("name"),
                        ctx.queryParam("language"),
                        ctx.queryParam("platform"),
                        ctx.queryParam("user")),
                page,
                size);
        ctx.json(new RepositoryPage(
                found.entries().stream().map(RepositoryEntry::of).toList(), found.page(), found.size(), found.total()));
    }

    @OpenApi(
            summary = "The repositories the start page shows",
            operationId = "featured",
            path = FEATURED,
            methods = HttpMethod.GET,
            tags = {"Browse"},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = Featured.class))})
    private void featured(Context ctx) {
        ctx.json(new Featured(
                browse.popular(FEATURED_SIZE).stream().map(RepositoryEntry::of).toList(),
                browse.random(FEATURED_SIZE).stream().map(RepositoryEntry::of).toList()));
    }

    @OpenApi(
            summary = "One repository",
            operationId = "repository",
            path = REPOSITORY,
            methods = HttpMethod.GET,
            tags = {"Browse"},
            queryParams = {@OpenApiParam(name = IDENTIFIER, required = true, description = IDENTIFIER_DESCRIPTION)},
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = RepositoryDetail.class)),
                @OpenApiResponse(status = "404")
            })
    private void repository(Context ctx) {
        Repository repository = viewable(ctx);
        BrowseData.RepositorySummary summary =
                browse.repository(repository.id()).orElseThrow(BrowseRoutes::notFound);
        RepositoryMeta meta = repository.meta().get();
        ctx.json(new RepositoryDetail(
                RepositoryEntry.of(summary),
                repository.identifier().platform(),
                repository.link(),
                meta.visible(),
                ProposalService.takesProposals(repository),
                owners.owners(repository.meta().owners().all()),
                meta.invite()));
    }

    @OpenApi(
            summary = "The tags of one repository",
            operationId = "repositoryTags",
            path = REPOSITORY_TAGS,
            methods = HttpMethod.GET,
            tags = {"Browse"},
            queryParams = {
                @OpenApiParam(name = IDENTIFIER, required = true, description = IDENTIFIER_DESCRIPTION),
                @OpenApiParam(name = "search", description = "Part of a name, id or alias")
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = TagEntry[].class)),
                @OpenApiResponse(status = "404")
            })
    private void repositoryTags(Context ctx) {
        Repository repository = viewable(ctx);
        ctx.json(browse.repositoryTags(repository.id(), ctx.queryParam("search")).stream()
                .map(TagEntry::of)
                .toList());
    }

    @OpenApi(
            summary = "Search the tags of public repositories",
            operationId = "searchTags",
            path = TAGS,
            methods = HttpMethod.GET,
            tags = {"Browse"},
            queryParams = {
                @OpenApiParam(name = "name", description = "Part of a name, id or alias"),
                @OpenApiParam(name = "category", description = "Name of a category"),
                @OpenApiParam(name = "language", description = "Language of the repository"),
                @OpenApiParam(name = "page", type = Integer.class, description = "Counted from 0"),
                @OpenApiParam(name = "size", type = Integer.class, description = "At most 50")
            },
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = TagPage.class))})
    private void searchTags(Context ctx) {
        int page = page(ctx);
        int size = size(ctx);
        CategoryFilter category = category(ctx);
        if (category.matchesNothing()) {
            ctx.json(new TagPage(List.of(), page, size, 0));
            return;
        }
        BrowseData.Page<BrowseData.TagSummary> found = browse.tags(
                new TagSearch(category.id(), ctx.queryParam("name"), ctx.queryParam("language")), page, size);
        ctx.json(new TagPage(
                found.entries().stream().map(TagEntry::of).toList(), found.page(), found.size(), found.total()));
    }

    @OpenApi(
            summary = "One tag",
            operationId = "tag",
            path = TAG,
            methods = HttpMethod.GET,
            tags = {"Browse"},
            queryParams = {
                @OpenApiParam(name = IDENTIFIER, required = true, description = IDENTIFIER_DESCRIPTION),
                @OpenApiParam(name = "tag", required = true, description = "Id of the tag within the repository"),
                @OpenApiParam(name = PreviewRoutes.LANGUAGE, description = "Language of the texts on a card")
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = TagDetail.class)),
                @OpenApiResponse(status = "404")
            })
    private void tag(Context ctx) {
        Repository repository = viewable(ctx);
        String tagId = ctx.queryParam("tag");
        if (tagId == null || tagId.isBlank()) throw notFound();
        Tag tag = repository.tags().byTagId(tagId).orElseThrow(BrowseRoutes::notFound);
        var meta = tag.meta();
        RepositoryMeta repositoryMeta = repository.meta().get();
        CardMeta look = meta.tagMeta().card();
        Integer accent = look.accent();
        String identifier = repository.identifier().toString();
        ctx.json(new TagDetail(
                tag.tagId(),
                tag.tag(),
                repository.identifier().toString(),
                repositoryMeta.name(),
                repositoryMeta.visible(),
                ProposalService.takesProposals(repository),
                meta.tagMeta().type(),
                tag.paged(),
                meta.tagMeta().image(),
                look.images(),
                look.thumbnail(),
                look.isCard() ? TagLayout.CARD : null,
                accent == null ? null : CardMeta.hex(accent),
                look.steps(),
                look.defaultVariant(),
                tag.variants(),
                TagContent.cards(
                        tag.paged(),
                        tag.variants(),
                        look,
                        identifier,
                        texts.of(ctx.queryParam(PreviewRoutes.LANGUAGE))),
                meta.aliases().all(),
                meta.categories().all().stream().map(Category::name).toList(),
                meta.tagAuthors().all().stream().map(Author::name).distinct().toList(),
                meta.related().all().stream().map(Related::of).toList(),
                browse.tagViews(tag.id()),
                tag.link()));
    }

    @OpenApi(
            summary = "Values suggested for a filter of the search",
            operationId = "suggestions",
            path = SUGGESTIONS,
            methods = HttpMethod.GET,
            tags = {"Browse"},
            pathParams = {
                @OpenApiParam(
                        name = "kind",
                        required = true,
                        description = "repository-category, tag-category, language, platform or user")
            },
            queryParams = {@OpenApiParam(name = "value", description = "Part of the value")},
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = String[].class)),
                @OpenApiResponse(status = "404")
            })
    private void suggestions(Context ctx) {
        Suggestion kind = suggestion(ctx.pathParam("kind")).orElseThrow(BrowseRoutes::notFound);
        ctx.json(browse.suggestions(kind, Objects.requireNonNullElse(ctx.queryParam("value"), "")));
    }

    private CategoryFilter category(Context ctx) {
        String name = ctx.queryParam("category");
        if (name == null || name.isBlank()) return new CategoryFilter(null, false);
        return categories
                .get(name.strip())
                .map(category -> new CategoryFilter(category.id(), false))
                .orElse(new CategoryFilter(null, true));
    }

    private static Optional<Suggestion> suggestion(String kind) {
        try {
            return Optional.of(Suggestion.valueOf(kind.toUpperCase(Locale.ROOT).replace('-', '_')));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * The repository the request names, as long as its caller may see it: a private repository only shows to its
     * owners and to the owners of this instance, and is not found for anyone else.
     */
    private Repository viewable(Context ctx) {
        Repository repository = repository(ctx.queryParam(IDENTIFIER));
        if (repository.meta().visibility() != Visibility.PRIVATE) return repository;
        boolean owner = sessions.current(ctx)
                .map(session -> ownership.mayManage(repository, session.userId()))
                .orElse(false);
        if (!owner) throw notFound();
        return repository;
    }

    private Repository repository(@Nullable String identifier) {
        if (identifier == null) throw notFound();
        return Identifier.parse(identifier.strip())
                .flatMap(parsed -> repositories.byIdentifier(parsed.toString()))
                .orElseThrow(BrowseRoutes::notFound);
    }

    private static int page(Context ctx) {
        return ctx.queryParamAsClass("page", Integer.class)
                .check(page -> page >= 0, "page")
                .getOrDefault(0);
    }

    private static int size(Context ctx) {
        return ctx.queryParamAsClass("size", Integer.class)
                .check(size -> size > 0 && size <= BrowseData.MAX_PAGE_SIZE, "size")
                .getOrDefault(DEFAULT_PAGE_SIZE);
    }

    private static Refusal notFound() {
        return new Refusal(RefusalCode.NOT_FOUND);
    }

    /**
     * The category a search filters by.
     *
     * @param id             id of the category, null without a filter
     * @param matchesNothing whether the request names a category that does not exist
     */
    private record CategoryFilter(@Nullable Integer id, boolean matchesNothing) {}

    /**
     * A repository in a list.
     *
     * @param id          id of the repository
     * @param identifier  identifier of the repository
     * @param name        display name, null if the repository sets none
     * @param description description, null if the repository sets none
     * @param language    language, null if the repository sets none
     * @param categories  names of the categories
     * @param tags        number of tags
     * @param views       views of its tags across all servers
     * @param updated     when its tags last changed, null before the first import finished
     */
    public record RepositoryEntry(
            int id,
            String identifier,
            @Nullable String name,
            @Nullable String description,
            @Nullable String language,
            List<String> categories,
            int tags,
            long views,
            @Nullable Instant updated) {
        static RepositoryEntry of(BrowseData.RepositorySummary summary) {
            return new RepositoryEntry(
                    summary.id(),
                    summary.identifier(),
                    summary.name(),
                    summary.description(),
                    summary.language(),
                    summary.categories(),
                    summary.tags(),
                    summary.views(),
                    summary.updated());
        }
    }

    /**
     * One page of a repository search.
     *
     * @param entries the repositories of the page
     * @param page    the page, counted from 0
     * @param size    the entries per page
     * @param total   the repositories of all pages; 0 for a page past the last one
     */
    public record RepositoryPage(List<RepositoryEntry> entries, int page, int size, int total) {}

    /**
     * The repositories the start page shows.
     *
     * @param popular the public repositories with the most views
     * @param random  public repositories picked at random
     */
    public record Featured(List<RepositoryEntry> popular, List<RepositoryEntry> random) {}

    /**
     * One repository.
     *
     * @param repository the repository as it appears in lists
     * @param platform   name of the platform it is hosted on
     * @param link       its address on the platform
     * @param listed     whether searches list it
     * @param proposable whether it takes proposed changes to its tags
     * @param owners     the owners Discord knows
     * @param invite     invite to its community server, null if it sets none
     */
    public record RepositoryDetail(
            RepositoryEntry repository,
            String platform,
            String link,
            boolean listed,
            boolean proposable,
            List<Owner> owners,
            @Nullable String invite) {}

    /**
     * An owner of a repository.
     *
     * @param id        Discord id
     * @param name      Discord name
     * @param avatarUrl address of the avatar
     */
    public record Owner(String id, String name, String avatarUrl) {
        static Owner of(User user) {
            return new Owner(user.getId(), user.getEffectiveName(), user.getEffectiveAvatarUrl());
        }
    }

    /**
     * A tag in a list.
     *
     * @param id             id of the tag
     * @param tagId          id of the tag within its repository
     * @param tag            name of the tag
     * @param repositoryId   id of its repository
     * @param identifier     identifier of its repository
     * @param repositoryName display name of its repository, null if the repository sets none
     * @param aliases        aliases of the tag
     * @param categories     names of the categories
     * @param views          views across all servers
     */
    public record TagEntry(
            int id,
            String tagId,
            String tag,
            int repositoryId,
            String identifier,
            @Nullable String repositoryName,
            List<String> aliases,
            List<String> categories,
            long views) {
        static TagEntry of(BrowseData.TagSummary summary) {
            return new TagEntry(
                    summary.id(),
                    summary.tagId(),
                    summary.tag(),
                    summary.repositoryId(),
                    summary.identifier(),
                    summary.repositoryName(),
                    summary.aliases(),
                    summary.categories(),
                    summary.views());
        }
    }

    /**
     * One page of a tag search.
     *
     * @param entries the tags of the page
     * @param page    the page, counted from 0
     * @param size    the entries per page
     * @param total   the tags of all pages; 0 for a page past the last one
     */
    public record TagPage(List<TagEntry> entries, int page, int size, int total) {}

    /**
     * One tag.
     *
     * @param tagId          id of the tag within its repository
     * @param tag            name of the tag
     * @param identifier     identifier of its repository
     * @param repositoryName display name of its repository, null if the repository sets none
     * @param listed         whether its repository is listed in the directory, which decides whether search engines may
     *                       index the tag
     * @param proposable     whether its repository takes proposed changes to its tags
     * @param type           {@code TEXT} for markdown, {@code EMBED} for an embed message as JSON, {@code COMPONENTS}
     *                       for Components V2 as JSON
     * @param pages          the pages; a tag that is not paged has one
     * @param image          address of the image an embed shows with a plain tag, null if it has none
     * @param images         the gallery a card shows on its first page, empty for none
     * @param thumbnail      address of the image a card shows beside its text, null if it has none
     * @param layout         {@code CARD} for a card, null for a plain tag
     * @param accent         the accent colour of a card as {@code #rrggbb}, null for none
     * @param steps          whether the pages of a card are steps
     * @param defaultVariant the name of the variant shown first, null for the first
     * @param variants       the variants as Discord shows them, below the introduction in {@code pages}
     * @param cards          the cards a card tag shows, as Components V2 JSON; empty for a plain tag
     * @param aliases        aliases of the tag
     * @param categories     names of the categories
     * @param authors        names of the authors
     * @param related        the related tags, in order
     * @param views          views across all servers
     * @param link           address of its file on the platform
     */
    public record TagDetail(
            String tagId,
            String tag,
            String identifier,
            @Nullable String repositoryName,
            boolean listed,
            boolean proposable,
            TagType type,
            List<String> pages,
            @Nullable String image,
            List<GalleryImage> images,
            @Nullable String thumbnail,
            @Nullable TagLayout layout,
            @Nullable String accent,
            boolean steps,
            @Nullable String defaultVariant,
            List<TagVariant> variants,
            TagContent.Cards cards,
            List<String> aliases,
            List<String> categories,
            List<String> authors,
            List<Related> related,
            long views,
            String link) {}

    /**
     * A related tag.
     *
     * @param tagId id of the tag within the repository of the tag it relates to
     * @param tag   name of the tag
     */
    public record Related(String tagId, String tag) {
        static Related of(RelatedTag related) {
            return new Related(related.tagId(), related.tag());
        }
    }
}
