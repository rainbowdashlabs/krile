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
import de.chojo.krile.api.krile.KrileRoutes.KrileTagPreview;
import de.chojo.krile.api.publicapi.BrowseRoutes.Owner;
import de.chojo.krile.api.publicapi.OwnerDirectory;
import de.chojo.krile.api.publicapi.PreviewRoutes;
import de.chojo.krile.data.access.ProposalData.Proposal;
import de.chojo.krile.data.access.ProposalData.ProposalKind;
import de.chojo.krile.data.access.ProposalData.ProposalStatus;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.krile.KrileRepositoryService;
import de.chojo.krile.service.krile.KrileTagInput;
import de.chojo.krile.service.krile.KrileTagService;
import de.chojo.krile.service.krile.KrileTagState;
import de.chojo.krile.service.krile.ProposalInput;
import de.chojo.krile.service.krile.ProposalService;
import de.chojo.krile.service.krile.ProposalService.Review;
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
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Proposals to tags of repositories on Krile. A logged in user proposes to a repository they address by identifier,
 * as the public pages do, so an unlisted repository takes proposals only from someone who knows it. Its owners review
 * them under the repository's numeric id, as they manage it.
 */
public class ProposalRoutes implements ApiRoutes {
    /**
     * Proposals of the logged in user, and where they propose one.
     */
    public static final String PROPOSALS = "/api/v1/proposals";

    /**
     * The latest revision of a tag a proposed change starts from.
     */
    public static final String BASE = PROPOSALS + "/base";

    /**
     * The pages a proposed tag would have.
     */
    public static final String PREVIEW = PROPOSALS + "/preview";

    /**
     * Path parameter holding the id of a proposal.
     */
    public static final String PROPOSAL_PARAM = "proposalId";

    /**
     * Withdraws a proposal of the logged in user.
     */
    public static final String WITHDRAW = PROPOSALS + "/{" + PROPOSAL_PARAM + "}/withdraw";

    /**
     * The proposals to a repository its owners review.
     */
    public static final String REVIEWS = KrileRoutes.REPOSITORY + "/proposals";

    /**
     * One proposal to review.
     */
    public static final String REVIEW = REVIEWS + "/{" + PROPOSAL_PARAM + "}";

    /**
     * Accepts a proposal.
     */
    public static final String ACCEPT = REVIEW + "/accept";

    /**
     * Rejects a proposal.
     */
    public static final String REJECT = REVIEW + "/reject";

    private static final String IDENTIFIER = "identifier";
    private static final String TAG = "tag";
    private static final String CLOSED = "closed";

    private final Sessions sessions;
    private final OwnerService owners;
    private final OwnerDirectory directory;
    private final RepositoryData repositories;
    private final ProposalService proposals;
    private final Editors editors;
    private final LanguageTexts texts;

    @Inject
    public ProposalRoutes(
            Sessions sessions,
            OwnerService owners,
            OwnerDirectory directory,
            RepositoryData repositories,
            ProposalService proposals,
            Editors editors,
            LanguageTexts texts) {
        this.sessions = sessions;
        this.owners = owners;
        this.directory = directory;
        this.repositories = repositories;
        this.proposals = proposals;
        this.editors = editors;
        this.texts = texts;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.get(PROPOSALS, this::mine, Role.USER);
        routes.post(PROPOSALS, this::propose, Role.USER);
        routes.get(BASE, this::base, Role.USER);
        routes.post(PREVIEW, this::preview, Role.USER);
        routes.post(WITHDRAW, this::withdraw, Role.USER);
        routes.get(REVIEWS, this::reviews, Role.REPO_OWNER);
        routes.get(REVIEW, this::review, Role.REPO_OWNER);
        routes.post(ACCEPT, this::accept, Role.REPO_OWNER);
        routes.post(REJECT, this::reject, Role.REPO_OWNER);
    }

    @OpenApi(
            summary = "The proposals of the logged in user, the latest first",
            operationId = "myProposals",
            path = PROPOSALS,
            methods = HttpMethod.GET,
            tags = {"Proposals"},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = ProposalEntry[].class))})
    private void mine(Context ctx) {
        ctx.json(proposals.ofAuthor(userId(ctx)).stream()
                .map(proposal -> ProposalEntry.of(proposal, null))
                .toList());
    }

    @OpenApi(
            summary = "Propose a new tag, a change or a deletion to a repository on Krile",
            operationId = "propose",
            path = PROPOSALS,
            methods = HttpMethod.POST,
            tags = {"Proposals"},
            queryParams = {@OpenApiParam(name = IDENTIFIER, required = true)},
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = ProposalInput.class), required = true),
            responses = {
                @OpenApiResponse(status = "201", content = @OpenApiContent(from = ProposalEntry.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "429", content = @OpenApiContent(from = ApiError.class))
            })
    private void propose(Context ctx) {
        Repository repository = proposable(ctx);
        Proposal proposal =
                proposals.propose(repository, editors.of(userId(ctx)), ApiBodies.read(ctx, ProposalInput.class));
        ctx.status(HttpStatus.CREATED).json(ProposalEntry.of(proposal, null));
    }

    @OpenApi(
            summary = "The latest revision of a tag that a proposed change starts from",
            operationId = "proposalBase",
            path = BASE,
            methods = HttpMethod.GET,
            tags = {"Proposals"},
            queryParams = {@OpenApiParam(name = IDENTIFIER, required = true), @OpenApiParam(name = TAG, required = true)
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagState.class)),
                @OpenApiResponse(status = "404")
            })
    private void base(Context ctx) {
        String tag = Optional.ofNullable(ctx.queryParam(TAG)).orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
        ctx.json(proposals.base(proposable(ctx), tag));
    }

    @OpenApi(
            summary = "Check a proposed tag and split it into the pages Discord would show",
            operationId = "previewProposal",
            path = PREVIEW,
            methods = HttpMethod.POST,
            tags = {"Proposals"},
            queryParams = {
                @OpenApiParam(name = IDENTIFIER, required = true),
                @OpenApiParam(name = PreviewRoutes.LANGUAGE, description = "Language of the texts on a card")
            },
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = KrileTagInput.class), required = true),
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = KrileTagPreview.class)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404")
            })
    private void preview(Context ctx) {
        KrileTagService.Preview preview = proposals.preview(
                proposable(ctx),
                ApiBodies.read(ctx, KrileTagInput.class),
                texts.of(ctx.queryParam(PreviewRoutes.LANGUAGE)));
        ctx.json(new KrileTagPreview(preview.pages(), preview.cards()));
    }

    @OpenApi(
            summary = "Withdraw an open proposal of the logged in user",
            operationId = "withdrawProposal",
            path = WITHDRAW,
            methods = HttpMethod.POST,
            tags = {"Proposals"},
            pathParams = {@OpenApiParam(name = PROPOSAL_PARAM, type = Integer.class, required = true)},
            responses = {
                @OpenApiResponse(status = "204"),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class))
            })
    private void withdraw(Context ctx) {
        proposals.withdraw(userId(ctx), proposalParam(ctx));
        ctx.status(HttpStatus.NO_CONTENT);
    }

    @OpenApi(
            summary = "The proposals to a repository on Krile, the oldest open ones first",
            operationId = "repositoryProposals",
            path = REVIEWS,
            methods = HttpMethod.GET,
            tags = {"Proposals"},
            pathParams = {@OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true)},
            queryParams = {@OpenApiParam(name = CLOSED, type = Boolean.class)},
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = ProposalEntry[].class)),
                @OpenApiResponse(status = "404")
            })
    private void reviews(Context ctx) {
        Repository repository = managed(ctx);
        boolean closed = Boolean.parseBoolean(ctx.queryParam(CLOSED));
        List<Proposal> listed = proposals.ofRepository(repository, closed);
        Map<String, Owner> authors =
                authors(listed.stream().map(Proposal::authorId).distinct().toList());
        ctx.json(listed.stream()
                .map(proposal -> ProposalEntry.of(proposal, authors.get(String.valueOf(proposal.authorId()))))
                .toList());
    }

    @OpenApi(
            summary = "A proposal with the revision it started from and the tag as it is now",
            operationId = "reviewProposal",
            path = REVIEW,
            methods = HttpMethod.GET,
            tags = {"Proposals"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = PROPOSAL_PARAM, type = Integer.class, required = true)
            },
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = ProposalReview.class)),
                @OpenApiResponse(status = "404")
            })
    private void review(Context ctx) {
        Repository repository = managed(ctx);
        Review review = proposals.review(repository, proposalParam(ctx));
        Owner author = authors(List.of(review.proposal().authorId()))
                .get(String.valueOf(review.proposal().authorId()));
        ctx.json(new ProposalReview(
                ProposalEntry.of(review.proposal(), author), review.proposed(), review.base(), review.current()));
    }

    @OpenApi(
            summary = "Accept a proposal; its tag becomes the latest revision, credited to its author",
            operationId = "acceptProposal",
            path = ACCEPT,
            methods = HttpMethod.POST,
            tags = {"Proposals"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = PROPOSAL_PARAM, type = Integer.class, required = true)
            },
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = Acceptance.class), required = true),
            responses = {
                @OpenApiResponse(status = "204"),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class))
            })
    private void accept(Context ctx) {
        Repository repository = managed(ctx);
        Acceptance acceptance = ApiBodies.read(ctx, Acceptance.class);
        proposals.accept(repository, proposalParam(ctx), userId(ctx), acceptance.revision(), editors::of);
        ctx.status(HttpStatus.NO_CONTENT);
    }

    @OpenApi(
            summary = "Reject a proposal",
            operationId = "rejectProposal",
            path = REJECT,
            methods = HttpMethod.POST,
            tags = {"Proposals"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.REPOSITORY_PARAM, type = Integer.class, required = true),
                @OpenApiParam(name = PROPOSAL_PARAM, type = Integer.class, required = true)
            },
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = Rejection.class), required = true),
            responses = {
                @OpenApiResponse(status = "204"),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "409", content = @OpenApiContent(from = ApiError.class))
            })
    private void reject(Context ctx) {
        Repository repository = managed(ctx);
        Rejection rejection = ApiBodies.read(ctx, Rejection.class);
        proposals.reject(repository, proposalParam(ctx), userId(ctx), rejection.message());
        ctx.status(HttpStatus.NO_CONTENT);
    }

    private Map<String, Owner> authors(List<Long> ids) {
        return directory.owners(ids).stream().collect(Collectors.toMap(Owner::id, Function.identity(), (a, b) -> a));
    }

    private Repository proposable(Context ctx) {
        String identifier = ctx.queryParam(IDENTIFIER);
        if (identifier == null) throw new Refusal(RefusalCode.NOT_FOUND);
        return Identifier.parse(identifier.strip())
                .flatMap(parsed -> repositories.byIdentifier(parsed.toString()))
                .map(ProposalService::requireProposable)
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
    }

    private Repository managed(Context ctx) {
        int id = ctx.pathParamAsClass(AccessCheck.REPOSITORY_PARAM, Integer.class)
                .get();
        return owners.managed(userId(ctx), id)
                .map(KrileRepositoryService::requireKrile)
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
    }

    private long userId(Context ctx) {
        return sessions.current(ctx)
                .orElseThrow(() -> new Refusal(RefusalCode.UNAUTHORIZED))
                .userId();
    }

    private static int proposalParam(Context ctx) {
        try {
            return Integer.parseInt(ctx.pathParam(PROPOSAL_PARAM));
        } catch (NumberFormatException e) {
            throw new Refusal(RefusalCode.NOT_FOUND);
        }
    }

    /**
     * A proposal in a list.
     *
     * @param id            the id of the proposal
     * @param repository    the identifier of its repository
     * @param tagId         the id of the tag it creates, changes or deletes
     * @param baseRevision  the revision it started from, null for a new tag
     * @param kind          what it does
     * @param message       what its author wrote
     * @param author        its author as Discord shows them, null when Discord does not know them or for the author's
     *                      own list
     * @param authorId      the Discord id of its author
     * @param status        where it stands
     * @param reviewMessage what the reviewer wrote when rejecting it
     * @param created       when it was proposed
     * @param closed        when it was closed
     */
    public record ProposalEntry(
            int id,
            String repository,
            String tagId,
            @Nullable Integer baseRevision,
            ProposalKind kind,
            @Nullable String message,
            @Nullable Owner author,
            String authorId,
            ProposalStatus status,
            @Nullable String reviewMessage,
            Instant created,
            @Nullable Instant closed) {
        static ProposalEntry of(Proposal proposal, @Nullable Owner author) {
            return new ProposalEntry(
                    proposal.id(),
                    proposal.identifier(),
                    proposal.tagKey(),
                    proposal.baseRevision(),
                    proposal.kind(),
                    proposal.message(),
                    author,
                    String.valueOf(proposal.authorId()),
                    proposal.status(),
                    proposal.reviewMessage(),
                    proposal.created(),
                    proposal.closed());
        }
    }

    /**
     * A proposal with what its owners compare it against.
     *
     * @param proposal the proposal
     * @param proposed the proposed tag, null for a deletion
     * @param base     the revision it started from, null for a new tag
     * @param current  the tag as it is now with its revision, null while it does not exist
     */
    public record ProposalReview(
            ProposalEntry proposal,
            @Nullable KrileTagInput proposed,
            @Nullable KrileTagInput base,
            @Nullable KrileTagState current) {}

    /**
     * Accepting a proposal.
     *
     * @param revision the latest revision of the tag the owner reviewed it against, null for a new tag
     */
    public record Acceptance(@Nullable Integer revision) {}

    /**
     * Rejecting a proposal.
     *
     * @param message what the owner writes to its author
     */
    public record Rejection(@Nullable String message) {}
}
