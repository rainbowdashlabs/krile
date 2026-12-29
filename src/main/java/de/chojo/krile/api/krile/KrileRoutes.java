/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.krile;

import com.google.inject.Inject;
import de.chojo.krile.api.ApiBodies;
import de.chojo.krile.api.ApiError;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.api.publicapi.BrowseRoutes;
import de.chojo.krile.api.publicapi.OwnerDirectory;
import de.chojo.krile.api.publicapi.PreviewRoutes;
import de.chojo.krile.data.access.TagRevisionData.Head;
import de.chojo.krile.data.access.TagRevisionData.Revision;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.TagContent;
import de.chojo.krile.service.krile.KrileExportService;
import de.chojo.krile.service.krile.KrileRepositoryService;
import de.chojo.krile.service.krile.KrileRepositorySettings;
import de.chojo.krile.service.krile.KrileTagInput;
import de.chojo.krile.service.krile.KrileTagService;
import de.chojo.krile.service.krile.KrileTagService.Editor;
import de.chojo.krile.service.krile.KrileTagState;
import de.chojo.krile.service.krile.NewKrileRepository;
import de.chojo.krile.util.LanguageTexts;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiRequestBody;
import io.javalin.openapi.OpenApiResponse;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

/**
 * The routes of repositories that live on Krile: creating one, its settings, and its tags with their revisions. Every
 * route but the creation is for owners of the repository; a git repository is not found here.
 */
public class KrileRoutes implements ApiRoutes {
    public static final String REPOSITORIES = "/api/v1/krile/repositories";

    public static final String REPOSITORY = REPOSITORIES + "/{" + AccessCheck.REPOSITORY_PARAM + "}";

    public static final String TAGS = REPOSITORY + "/tags";

    public static final String TAG_PARAM = "tagId";

    public static final String TAG = TAGS + "/{" + TAG_PARAM + "}";

    public static final String REVISIONS = TAG + "/revisions";

    public static final String REVISION_PARAM = "revision";

    public static final String REVISION = REVISIONS + "/{" + REVISION_PARAM + "}";

    public static final String RESTORE = REVISION + "/restore";

    public static final String PREVIEW = TAGS + "/preview";

    public static final String EXPORT = REPOSITORY + "/export";

    public static final String USER_PARAM = "userId";

    public static final String USER = REPOSITORY + "/users/{" + USER_PARAM + "}";

    private final Sessions sessions;
    private final OwnerService owners;
    private final OwnerDirectory directory;
    private final KrileRepositoryService repositories;
    private final KrileTagService tags;
    private final Editors editors;
    private final LookupBudget lookups;
    private final KrileExportService exports;
    private final LanguageTexts texts;

    @Inject
    public KrileRoutes(
            Sessions sessions,
            OwnerService owners,
            OwnerDirectory directory,
            KrileRepositoryService repositories,
            KrileTagService tags,
            Editors editors,
            LookupBudget lookups,
            KrileExportService exports,
            LanguageTexts texts) {
        this.sessions = sessions;
        this.owners = owners;
        this.directory = directory;
        this.repositories = repositories;
        this.tags = tags;
        this.editors = editors;
        this.lookups = lookups;
        this.exports = exports;
        this.texts = texts;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.post(REPOSITORIES, this::create, Role.USER);
        routes.get(REPOSITORY, this::repository, Role.REPO_OWNER);
        routes.put(REPOSITORY, this::updateSettings, Role.REPO_OWNER);
        routes.get(TAGS, this::tags, Role.REPO_OWNER);
        routes.post(TAGS, this::createTag, Role.REPO_OWNER);
        routes.get(TAG, this::tag, Role.REPO_OWNER);
        routes.put(TAG, this::updateTag, Role.REPO_OWNER);
        routes.delete(TAG, this::deleteTag, Role.REPO_OWNER);
        routes.get(REVISIONS, this::revisions, Role.REPO_OWNER);
        routes.get(REVISION, this::revision, Role.REPO_OWNER);
        routes.post(RESTORE, this::restore, Role.REPO_OWNER);
        routes.post(PREVIEW, this::preview, Role.REPO_OWNER);
        routes.get(USER, this::user, Role.REPO_OWNER);
        routes.get(EXPORT, this::export, Role.REPO_OWNER);
    }

    @OpenApi(
            summary = "Create a repository on Krile; the creator becomes an owner",
            operationId = "createKrileRepository",
            path = REPOSITORIES,
            methods = HttpMethod.POST,
            tags = {"Krile"},
            requestBody =
                    @OpenApiRequestBody(content = @OpenApiContent(from = NewKrileRepository.class), required = true),
            responses = {
                @OpenApiResponse(status = "201", content = @OpenApiContent(from = KrileRepository.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class))
            })
    private void create(Context ctx) {
        WebSession session = session(ctx);
        Repository repository = repositories.create(session.userId(), ApiBodies.read(ctx, NewKrileRepository.class));
        ctx.status(HttpStatus.CREATED).json(KrileRepository.of(repository));
    }

    @OpenApi(
            summary = "A repository on Krile with its settings",
            operationId = "krileRepository",
            path = REPOSITORY,
            methods = HttpMethod.GET,
            tags = {"Krile"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileRepository.class)),
                @OpenApiResponse(status = "404")
            })
    private void repository(Context ctx) {
        ctx.json(KrileRepository.of(managed(ctx)));
    }

    @OpenApi(
            summary = "Replace the settings of a repository on Krile",
            operationId = "updateKrileRepository",
            path = REPOSITORY,
            methods = HttpMethod.PUT,
            tags = {"Krile"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            requestBody =
                    @OpenApiRequestBody(
                            content = @OpenApiContent(from = KrileRepositorySettings.class),
                            required = true),
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileRepository.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404")
            })
    private void updateSettings(Context ctx) {
        Repository repository = managed(ctx);
        repositories.update(repository, ApiBodies.read(ctx, KrileRepositorySettings.class));
        ctx.json(KrileRepository.of(repository));
    }

    @OpenApi(
            summary = "Every tag the repository ever had at its latest revision, deleted ones included",
            operationId = "krileTags",
            path = TAGS,
            methods = HttpMethod.GET,
            tags = {"Krile"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagEntry[].class)),
                @OpenApiResponse(status = "404")
            })
    private void tags(Context ctx) {
        ctx.json(tags.list(managed(ctx)).stream().map(KrileTagEntry::of).toList());
    }

    @OpenApi(
            summary = "Create a tag",
            operationId = "createKrileTag",
            path = TAGS,
            methods = HttpMethod.POST,
            tags = {"Krile"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = KrileTagInput.class), required = true),
            responses = {
                @OpenApiResponse(status = "201", content = @OpenApiContent(from = KrileTagState.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404")
            })
    private void createTag(Context ctx) {
        Editor editor = editor(ctx);
        Repository repository = managed(ctx);
        KrileTagState state = tags.create(repository, editor, ApiBodies.read(ctx, KrileTagInput.class));
        ctx.status(HttpStatus.CREATED).json(state);
    }

    @OpenApi(
            summary = "A tag at its latest revision",
            operationId = "krileTag",
            path = TAG,
            methods = HttpMethod.GET,
            tags = {"Krile"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = TAG_PARAM, required = true)
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagState.class)),
                @OpenApiResponse(status = "404")
            })
    private void tag(Context ctx) {
        ctx.json(tags.get(managed(ctx), ctx.pathParam(TAG_PARAM)));
    }

    @OpenApi(
            summary = "Change a tag, starting from its latest revision",
            operationId = "updateKrileTag",
            path = TAG,
            methods = HttpMethod.PUT,
            tags = {"Krile"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = TAG_PARAM, required = true)
            },
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = KrileTagChange.class), required = true),
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagState.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class))
            })
    private void updateTag(Context ctx) {
        KrileTagChange change = ApiBodies.read(ctx, KrileTagChange.class);
        if (change.tag() == null || change.baseRevision() == null) throw new Refusal(RefusalCode.BAD_REQUEST);
        Editor editor = editor(ctx);
        Repository repository = managed(ctx);
        ctx.json(tags.update(repository, editor, ctx.pathParam(TAG_PARAM), change.baseRevision(), change.tag()));
    }

    @OpenApi(
            summary = "Delete a tag and keep its revisions",
            operationId = "deleteKrileTag",
            path = TAG,
            methods = HttpMethod.DELETE,
            tags = {"Krile"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = TAG_PARAM, required = true)
            },
            responses = {@OpenApiResponse(status = "204"), @OpenApiResponse(status = "404")})
    private void deleteTag(Context ctx) {
        Editor editor = editor(ctx);
        tags.delete(managed(ctx), editor, ctx.pathParam(TAG_PARAM));
        ctx.status(HttpStatus.NO_CONTENT);
    }

    @OpenApi(
            summary = "Every revision of a tag, the latest first",
            operationId = "krileTagRevisions",
            path = REVISIONS,
            methods = HttpMethod.GET,
            tags = {"Krile"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = TAG_PARAM, required = true)
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagRevision[].class)),
                @OpenApiResponse(status = "404")
            })
    private void revisions(Context ctx) {
        ctx.json(tags.revisions(managed(ctx), ctx.pathParam(TAG_PARAM)).stream()
                .map(KrileTagRevision::of)
                .toList());
    }

    @OpenApi(
            summary = "A tag as one of its revisions stored it",
            operationId = "krileTagRevision",
            path = REVISION,
            methods = HttpMethod.GET,
            tags = {"Krile"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = TAG_PARAM, required = true),
                @OpenApiParam(name = REVISION_PARAM, type = Integer.class, required = true)
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagState.class)),
                @OpenApiResponse(status = "404")
            })
    private void revision(Context ctx) {
        ctx.json(tags.revision(managed(ctx), ctx.pathParam(TAG_PARAM), revisionParam(ctx)));
    }

    @OpenApi(
            summary = "Save a revision again as the latest one, which also brings back a deleted tag",
            operationId = "restoreKrileTagRevision",
            path = RESTORE,
            methods = HttpMethod.POST,
            tags = {"Krile"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = TAG_PARAM, required = true),
                @OpenApiParam(name = REVISION_PARAM, type = Integer.class, required = true)
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagState.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404")
            })
    private void restore(Context ctx) {
        Editor editor = editor(ctx);
        ctx.json(tags.restore(managed(ctx), editor, ctx.pathParam(TAG_PARAM), revisionParam(ctx)));
    }

    @OpenApi(
            summary = "Check a tag as a save would, without saving it, and show the pages of its text",
            operationId = "previewKrileTag",
            path = PREVIEW,
            methods = HttpMethod.POST,
            tags = {"Krile"},
            queryParams = {@OpenApiParam(name = PreviewRoutes.LANGUAGE, description = "Language of the texts on a card")
            },
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = KrileTagInput.class), required = true),
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagPreview.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404")
            })
    private void preview(Context ctx) {
        Repository repository = managed(ctx);
        KrileTagService.Preview preview = tags.preview(
                repository, ApiBodies.read(ctx, KrileTagInput.class), texts.of(ctx.queryParam(PreviewRoutes.LANGUAGE)));
        ctx.json(new KrileTagPreview(preview.pages(), preview.cards()));
    }

    @OpenApi(
            summary = "The Discord name and avatar of a user, to add them as an owner",
            operationId = "krileRepositoryUser",
            path = USER,
            methods = HttpMethod.GET,
            tags = {"Krile"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = USER_PARAM, required = true)
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = BrowseRoutes.Owner.class)),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "429", content = @OpenApiContent(from = ApiError.class))
            })
    private void user(Context ctx) {
        Repository repository = managed(ctx);
        long userId = userParam(ctx);
        if (!repository.meta().owners().all().contains(userId))
            lookups.spend(session(ctx).userId());
        ctx.json(directory.owners(List.of(userId)).stream()
                .findFirst()
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND)));
    }

    @OpenApi(
            summary = "The repository as the files of a git repository of Krile, as a zip archive",
            operationId = "exportKrileRepository",
            path = EXPORT,
            methods = HttpMethod.GET,
            tags = {"Krile"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            responses = {
                @OpenApiResponse(
                        status = "200",
                        content = @OpenApiContent(type = "application/zip", format = "binary")),
                @OpenApiResponse(status = "404")
            })
    private void export(Context ctx) {
        Repository repository = managed(ctx);
        byte[] archive = exports.export(repository);
        ctx.header(
                "Content-Disposition",
                "attachment; filename=\"%s\"".formatted(KrileExportService.fileName(repository)));
        ctx.contentType("application/zip").result(archive);
    }

    private static long userParam(Context ctx) {
        try {
            long id = Long.parseLong(ctx.pathParam(USER_PARAM));
            if (id > 0) return id;
        } catch (NumberFormatException e) {
            throw new Refusal(RefusalCode.NOT_FOUND);
        }
        throw new Refusal(RefusalCode.NOT_FOUND);
    }

    private WebSession session(Context ctx) {
        return sessions.current(ctx).orElseThrow(() -> new Refusal(RefusalCode.UNAUTHORIZED));
    }

    private Repository managed(Context ctx) {
        int id = ctx.pathParamAsClass(AccessCheck.REPOSITORY_PARAM, Integer.class)
                .get();
        return owners.managed(session(ctx).userId(), id)
                .map(KrileRepositoryService::requireKrile)
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
    }

    private Editor editor(Context ctx) {
        return editors.of(session(ctx).userId());
    }

    private static int revisionParam(Context ctx) {
        return ctx.pathParamAsClass(REVISION_PARAM, Integer.class).get();
    }

    /**
     * A repository on Krile.
     *
     * @param id         the id
     * @param identifier the identifier, {@code krile:<namespace>/<name>}
     * @param url        the address of its page in the web interface
     * @param settings   its settings
     */
    public record KrileRepository(int id, String identifier, String url, KrileRepositorySettings settings) {
        static KrileRepository of(Repository repository) {
            return new KrileRepository(
                    repository.id(),
                    repository.identifier().toString(),
                    repository.url(),
                    KrileRepositorySettings.of(repository));
        }
    }

    /**
     * A change of a tag.
     *
     * @param baseRevision the revision the change starts from, which must still be the latest
     * @param tag          the tag after the change
     */
    public record KrileTagChange(Integer baseRevision, KrileTagInput tag) {}

    /**
     * A checked tag as Discord would show it.
     *
     * @param pages the pages of its text, empty for an embed or components tag
     * @param cards the cards of a text tag shown as a card, as Components V2 JSON
     */
    public record KrileTagPreview(List<String> pages, TagContent.Cards cards) {}

    /**
     * A tag of a repository on Krile at its latest revision.
     *
     * @param id       the id of the tag
     * @param name     its name
     * @param type     {@code TEXT}, {@code EMBED} or {@code COMPONENTS}
     * @param revision the number of the revision
     * @param modified when the revision was saved
     * @param deleted  whether the revision deleted the tag
     */
    public record KrileTagEntry(String id, String name, String type, int revision, Instant modified, boolean deleted) {
        static KrileTagEntry of(Head head) {
            return new KrileTagEntry(
                    head.tagKey(), head.name(), head.type(), head.revision(), head.created(), head.deleted());
        }
    }

    /**
     * A revision of a tag.
     *
     * @param revision   the number, counting from 1 per tag
     * @param authorId   the id of the user who saved it
     * @param authorName the name of that user at their last save, or null if unknown
     * @param created    when it was saved
     * @param deleted    whether it deleted the tag
     */
    public record KrileTagRevision(
            int revision, String authorId, @Nullable String authorName, Instant created, boolean deleted) {
        static KrileTagRevision of(Revision revision) {
            return new KrileTagRevision(
                    revision.revision(),
                    String.valueOf(revision.authorId()),
                    revision.authorName(),
                    revision.created(),
                    revision.deleted());
        }
    }
}
