/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import com.google.inject.Inject;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.Transactions;
import de.chojo.krile.data.access.ProposalData;
import de.chojo.krile.data.access.ProposalData.Proposal;
import de.chojo.krile.data.access.ProposalData.ProposalKind;
import de.chojo.krile.data.access.ProposalData.ProposalStatus;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.service.FieldErrors;
import de.chojo.krile.service.InvalidFields;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.krile.KrileTagService.Editor;
import de.chojo.krile.service.report.ReportService;
import de.chojo.krile.util.Texts;
import de.chojo.sadu.queries.api.transaction.Transaction;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.function.LongFunction;

/**
 * Proposed changes to tags of repositories on Krile. Anyone logged in proposes a new tag, a change or a deletion to a
 * public or unlisted repository; its owners accept or reject it, and an accepted proposal becomes a revision credited
 * to its author. A private repository takes no proposals and is not found for them.
 * <p>
 * A user keeps at most {@link #MAX_OPEN} proposals open per repository, so the list of its owners stays readable, and
 * a tag id has at most one open proposal for a new tag. Every new proposal is posted to the report channel of the
 * repository's guild once it is committed. A proposal is accepted with the related tags that still exist; one for a
 * new tag whose id was taken since can only be rejected.
 */
@Singleton
public class ProposalService {
    /**
     * Most proposals a user keeps open per repository.
     */
    public static final int MAX_OPEN = 10;

    /**
     * Longest message of a proposal or a review.
     */
    public static final int MAX_MESSAGE = 1000;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ProposalData proposals;
    private final KrileTagService tags;
    private final ReportService reports;
    private final Configuration configuration;

    @Inject
    public ProposalService(
            ProposalData proposals, KrileTagService tags, ReportService reports, Configuration configuration) {
        this.proposals = proposals;
        this.tags = tags;
        this.reports = reports;
        this.configuration = configuration;
    }

    /**
     * Checks that a repository takes proposals.
     *
     * @param repository the repository
     * @return the same repository
     * @throws Refusal {@link RefusalCode#NOT_FOUND} for a git repository and for a private one
     */
    public static Repository requireProposable(Repository repository) {
        if (!takesProposals(repository)) throw new Refusal(RefusalCode.NOT_FOUND);
        return repository;
    }

    /**
     * The latest revision of a tag, which a proposed change starts from.
     *
     * @param repository the repository
     * @param tagKey     the id of the tag
     * @return the tag
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the repository takes no proposals or has no such tag
     */
    public KrileTagState base(Repository repository, String tagKey) {
        return tags.get(requireProposable(repository), tagKey);
    }

    /**
     * The pages a proposed tag would have, checked as a save would check it.
     *
     * @param repository the repository
     * @param input      the proposed tag
     * @param texts      the texts in the reader's language, for the cards
     * @return the pages of a text tag and its cards; empty for an embed or components tag
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the repository takes no proposals
     */
    public KrileTagService.Preview preview(Repository repository, KrileTagInput input, Texts texts) {
        return tags.preview(requireProposable(repository), input, texts);
    }

    /**
     * Stores a proposal and posts it to the report channel once it is committed.
     *
     * @param repository the repository
     * @param author     the user who proposes it
     * @param input      the proposal
     * @return the stored proposal
     * @throws InvalidFields if a field breaks its rules, the proposed tag included
     * @throws Refusal                              {@link RefusalCode#NOT_FOUND} if the repository takes no proposals
     *                                              or the tag to change is gone, {@link RefusalCode#TAG_CHANGED} if it
     *                                              was saved since the base revision,
     *                                              {@link RefusalCode#PROPOSAL_LIMIT} when the user has
     *                                              {@link #MAX_OPEN} open proposals to the repository
     */
    public Proposal propose(Repository repository, Editor author, ProposalInput input) {
        requireProposable(repository);
        FieldErrors errors = new FieldErrors();
        String message = errors.optional("message", input.message(), MAX_MESSAGE);
        if (input.kind() == null) errors.add("kind", FieldErrors.REQUIRED);
        errors.throwIfAny();
        ProposalKind kind = input.kind();
        return Transactions.inTransaction(() -> {
            proposals.lockAuthor(repository.id(), author.userId());
            if (proposals.open(repository.id(), author.userId()) >= MAX_OPEN) {
                throw new Refusal(RefusalCode.PROPOSAL_LIMIT);
            }
            int id = switch (kind) {
                case CREATE -> {
                    KrileTagInput tag = proposedTag(repository, input.tag());
                    if (repository.tags().byTagId(tag.id()).isPresent()
                            || proposals.openCreate(repository.id(), tag.id())) {
                        throw FieldErrors.single("tag.id", FieldErrors.TAKEN);
                    }
                    yield proposals.add(
                            repository.id(),
                            tag.id(),
                            null,
                            kind,
                            JSON.writeValueAsString(tag),
                            message,
                            author.userId());
                }
                case UPDATE -> {
                    String tagKey = current(repository, input);
                    KrileTagInput tag = proposedTag(repository, input.tag());
                    if (!tagKey.equals(tag.id())) throw FieldErrors.single("tag.id", FieldErrors.IMMUTABLE);
                    yield proposals.add(
                            repository.id(),
                            tagKey,
                            input.baseRevision(),
                            kind,
                            JSON.writeValueAsString(tag),
                            message,
                            author.userId());
                }
                case DELETE ->
                    proposals.add(
                            repository.id(),
                            current(repository, input),
                            input.baseRevision(),
                            kind,
                            null,
                            message,
                            author.userId());
            };
            Proposal stored = proposals.byId(id).orElseThrow(() -> new Refusal(RefusalCode.INTERNAL));
            Transaction.whenCommitted(() -> announce(repository, stored, author));
            return stored;
        });
    }

    private KrileTagInput proposedTag(Repository repository, @Nullable KrileTagInput tag) {
        if (tag == null) throw FieldErrors.single("tag", FieldErrors.REQUIRED);
        try {
            return tags.validate(repository, tag);
        } catch (InvalidFields e) {
            throw e.below("tag.");
        }
    }

    private String current(Repository repository, ProposalInput input) {
        String tagKey = input.tagId();
        Integer baseRevision = input.baseRevision();
        if (tagKey == null || tagKey.isBlank()) throw FieldErrors.single("tagId", FieldErrors.REQUIRED);
        if (baseRevision == null) throw FieldErrors.single("baseRevision", FieldErrors.REQUIRED);
        if (tags.get(repository, tagKey).revision() != baseRevision) throw new Refusal(RefusalCode.TAG_CHANGED);
        return tagKey;
    }

    private void announce(Repository repository, Proposal proposal, Editor author) {
        reports.proposed(
                repository, proposal.kind(), proposal.tagKey(), author.name(), reviewLink(repository, proposal));
    }

    private String reviewLink(Repository repository, Proposal proposal) {
        String web = configuration.main().api().url().replaceAll("/+$", "");
        return "%s/owner/krile/%d/proposals/%d".formatted(web, repository.id(), proposal.id());
    }

    /**
     * Withdraws an open proposal of the user.
     *
     * @param userId     the Discord id of the user
     * @param proposalId the id of the proposal
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the user has no such proposal,
     *                 {@link RefusalCode#PROPOSAL_CLOSED} if it is closed already
     */
    public void withdraw(long userId, int proposalId) {
        Transactions.inTransaction(() -> {
            Proposal proposal = proposals
                    .locked(proposalId)
                    .filter(found -> found.authorId() == userId)
                    .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
            requireOpen(proposal);
            proposals.close(proposal.id(), ProposalStatus.WITHDRAWN, null, null);
            return null;
        });
    }

    /**
     * The proposals of a user, the latest first.
     *
     * @param userId the Discord id of the user
     * @return the proposals
     */
    public List<Proposal> ofAuthor(long userId) {
        return proposals.ofAuthor(userId);
    }

    /**
     * The proposals to a repository, the oldest open ones first.
     *
     * @param repository the repository
     * @param closed     whether the latest closed ones are listed after them
     * @return the proposals
     */
    public List<Proposal> ofRepository(Repository repository, boolean closed) {
        return proposals.ofRepository(
                KrileRepositoryService.requireKrile(repository).id(), closed);
    }

    /**
     * A proposal with what its owners compare it against: the revision it started from and the tag as it is now.
     *
     * @param repository the repository
     * @param proposalId the id of the proposal
     * @return the proposal to review
     * @throws Refusal {@link RefusalCode#NOT_FOUND} if the repository has no such proposal
     */
    public Review review(Repository repository, int proposalId) {
        Proposal proposal = proposals
                .byId(proposalId)
                .filter(found -> found.repositoryId() == repository.id())
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
        Integer baseRevision = proposal.baseRevision();
        KrileTagInput base = baseRevision == null
                ? null
                : tags.revision(repository, proposal.tagKey(), baseRevision).tag();
        return new Review(proposal, proposed(proposal), base, latest(repository, proposal.tagKey()));
    }

    private @Nullable KrileTagState latest(Repository repository, String tagKey) {
        try {
            return tags.get(repository, tagKey);
        } catch (Refusal refusal) {
            if (refusal.code() == RefusalCode.NOT_FOUND) return null;
            throw refusal;
        }
    }

    private static @Nullable KrileTagInput proposed(Proposal proposal) {
        return proposal.snapshot() == null ? null : JSON.readValue(proposal.snapshot(), KrileTagInput.class);
    }

    /**
     * Accepts an open proposal: its tag becomes the latest revision, credited to the author of the proposal.
     *
     * @param repository the repository
     * @param proposalId the id of the proposal
     * @param reviewerId the Discord id of the owner who accepts it
     * @param seen       the latest revision of the tag the owner reviewed it against, null for a new tag
     * @param editorOf   the editor a Discord user saves as
     * @throws de.chojo.krile.service.InvalidFields if the proposed tag no longer keeps the rules of now
     * @throws Refusal                              {@link RefusalCode#NOT_FOUND} if the repository has no such
     *                                              proposal or the tag is gone, {@link RefusalCode#PROPOSAL_CLOSED} if
     *                                              it is closed, {@link RefusalCode#TAG_CHANGED} if the tag was saved
     *                                              since the owner reviewed it
     */
    public void accept(
            Repository repository,
            int proposalId,
            long reviewerId,
            @Nullable Integer seen,
            LongFunction<Editor> editorOf) {
        Transactions.inTransaction(() -> {
            Proposal proposal = lockedOpen(repository, proposalId);
            Editor author = editorOf.apply(proposal.authorId());
            switch (proposal.kind()) {
                case CREATE -> tags.create(repository, author, applicable(repository, proposal));
                case UPDATE ->
                    tags.update(
                            repository, author, proposal.tagKey(), requireSeen(seen), applicable(repository, proposal));
                case DELETE -> tags.delete(repository, author, proposal.tagKey(), requireSeen(seen));
            }
            proposals.close(proposal.id(), ProposalStatus.ACCEPTED, reviewerId, null);
            return null;
        });
    }

    private KrileTagInput applicable(Repository repository, Proposal proposal) {
        KrileTagInput tag = proposed(proposal);
        if (tag == null) throw new Refusal(RefusalCode.INTERNAL);
        return tags.withExistingRelated(repository, tag);
    }

    /**
     * Whether a repository takes proposals: it lives on Krile and is not private.
     *
     * @param repository the repository
     * @return true when users may propose changes to its tags
     */
    public static boolean takesProposals(Repository repository) {
        return repository.source() == Source.KRILE && repository.meta().visibility() != Visibility.PRIVATE;
    }

    private static int requireSeen(@Nullable Integer seen) {
        if (seen == null) throw FieldErrors.single("revision", FieldErrors.REQUIRED);
        return seen;
    }

    /**
     * Rejects an open proposal.
     *
     * @param repository the repository
     * @param proposalId the id of the proposal
     * @param reviewerId the Discord id of the owner who rejects it
     * @param message    what the owner writes to its author
     * @throws de.chojo.krile.service.InvalidFields if the message is too long
     * @throws Refusal                              {@link RefusalCode#NOT_FOUND} if the repository has no such
     *                                              proposal, {@link RefusalCode#PROPOSAL_CLOSED} if it is closed
     */
    public void reject(Repository repository, int proposalId, long reviewerId, @Nullable String message) {
        FieldErrors errors = new FieldErrors();
        String reason = errors.optional("message", message, MAX_MESSAGE);
        errors.throwIfAny();
        Transactions.inTransaction(() -> {
            Proposal proposal = lockedOpen(repository, proposalId);
            proposals.close(proposal.id(), ProposalStatus.REJECTED, reviewerId, reason);
            return null;
        });
    }

    private Proposal lockedOpen(Repository repository, int proposalId) {
        Proposal proposal = proposals
                .locked(proposalId)
                .filter(found -> found.repositoryId() == repository.id())
                .orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
        requireOpen(proposal);
        return proposal;
    }

    private static void requireOpen(Proposal proposal) {
        if (proposal.status() != ProposalStatus.OPEN) throw new Refusal(RefusalCode.PROPOSAL_CLOSED);
    }

    /**
     * A proposal and what it is compared against.
     *
     * @param proposal the proposal
     * @param proposed the proposed tag, null for a deletion
     * @param base     the revision it started from, null for a new tag
     * @param current  the tag as it is now, null while it does not exist
     */
    public record Review(
            Proposal proposal,
            @Nullable KrileTagInput proposed,
            @Nullable KrileTagInput base,
            @Nullable KrileTagState current) {}
}
