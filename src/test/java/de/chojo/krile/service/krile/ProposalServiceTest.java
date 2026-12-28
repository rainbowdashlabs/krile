/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.access.ProposalData;
import de.chojo.krile.data.access.ProposalData.Proposal;
import de.chojo.krile.data.access.ProposalData.ProposalKind;
import de.chojo.krile.data.access.ProposalData.ProposalStatus;
import de.chojo.krile.data.access.TagRevisionData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.service.InvalidFields;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.TagCommandService;
import de.chojo.krile.service.krile.KrileTagService.Editor;
import de.chojo.krile.service.report.ReportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProposalServiceTest extends DatabaseTest {
    private static final Editor OWNER = new Editor(111111111111111111L, "Owner");
    private static final Editor ALICE = new Editor(222222222222222222L, "Alice");
    private static final Editor BOB = new Editor(333333333333333333L, "Bob");
    private final TagRevisionData revisions = new TagRevisionData();
    private KrileTagService tags;
    private ReportService reports;
    private ProposalService proposals;
    private Repository repository;

    @BeforeEach
    void setUp() {
        tags = new KrileTagService(revisions, data().authors(), mock(TagCommandService.class));
        reports = mock(ReportService.class);
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().api().url()).thenReturn("https://krile.example/");
        proposals = new ProposalService(new ProposalData(), tags, reports, configuration);
        repository = krileRepository("docs");
    }

    private Repository krileRepository(String name) {
        return data().repositories().byId(insertKrileRepository("krile", name)).orElseThrow();
    }

    private static KrileTagInput tag(String id, String content) {
        return new KrileTagInput(id, "Name " + id, List.of(), List.of(), TagType.TEXT, null, true, List.of(), content);
    }

    private static ProposalInput create(KrileTagInput tag) {
        return new ProposalInput(ProposalKind.CREATE, null, null, tag, "please add");
    }

    private static ProposalInput update(int base, KrileTagInput tag) {
        return new ProposalInput(ProposalKind.UPDATE, tag.id(), base, tag, null);
    }

    private static RefusalCode refused(Runnable action) {
        return assertThrows(Refusal.class, action::run).code();
    }

    private static Editor editor(long userId) {
        return userId == ALICE.userId() ? ALICE : userId == BOB.userId() ? BOB : OWNER;
    }

    @Test
    void aProposedTagIsStoredOpenAndAnnounced() {
        Proposal proposal = proposals.propose(repository, ALICE, create(tag("install", "Run it")));

        assertEquals(ProposalStatus.OPEN, proposal.status());
        assertEquals(ProposalKind.CREATE, proposal.kind());
        assertEquals("install", proposal.tagKey());
        assertNull(proposal.baseRevision());
        assertEquals("please add", proposal.message());
        verify(reports)
                .proposed(
                        eq(repository),
                        eq(ProposalKind.CREATE),
                        eq("install"),
                        eq("Alice"),
                        eq("https://krile.example/owner/krile/%d/proposals/%d"
                                .formatted(repository.id(), proposal.id())));
    }

    @Test
    void acceptingANewTagCreditsItsAuthor() {
        Proposal proposal = proposals.propose(repository, ALICE, create(tag("install", "Run it")));

        proposals.accept(repository, proposal.id(), OWNER.userId(), null, ProposalServiceTest::editor);

        KrileTagState state = tags.get(repository, "install");
        assertEquals("Run it", state.tag().content());
        assertEquals(
                ALICE.userId(),
                revisions.latest(repository.id(), "install").orElseThrow().authorId());
        Proposal closed = proposals.ofAuthor(ALICE.userId()).getFirst();
        assertEquals(ProposalStatus.ACCEPTED, closed.status());
        assertEquals(OWNER.userId(), closed.reviewerId());
    }

    @Test
    void acceptingAChangeAndADeletionAppliesThem() {
        tags.create(repository, OWNER, tag("install", "Run it"));
        Proposal change = proposals.propose(repository, ALICE, update(1, tag("install", "Run it twice")));
        proposals.accept(repository, change.id(), OWNER.userId(), 1, ProposalServiceTest::editor);
        assertEquals("Run it twice", tags.get(repository, "install").tag().content());

        Proposal deletion = proposals.propose(
                repository, BOB, new ProposalInput(ProposalKind.DELETE, "install", 2, null, "outdated"));
        proposals.accept(repository, deletion.id(), OWNER.userId(), 2, ProposalServiceTest::editor);

        assertEquals(RefusalCode.NOT_FOUND, refused(() -> tags.get(repository, "install")));
        assertEquals(
                BOB.userId(),
                revisions.latest(repository.id(), "install").orElseThrow().authorId());
    }

    @Test
    void aChangeFromAnOldRevisionIsRefused() {
        tags.create(repository, OWNER, tag("install", "Run it"));
        tags.update(repository, OWNER, "install", 1, tag("install", "Run it now"));

        assertEquals(
                RefusalCode.TAG_CHANGED,
                refused(() -> proposals.propose(repository, ALICE, update(1, tag("install", "Run it twice")))));
    }

    @Test
    void acceptingRefusesATagSavedSinceTheReview() {
        tags.create(repository, OWNER, tag("install", "Run it"));
        Proposal change = proposals.propose(repository, ALICE, update(1, tag("install", "Run it twice")));
        tags.update(repository, OWNER, "install", 1, tag("install", "Run it now"));

        assertEquals(
                RefusalCode.TAG_CHANGED,
                refused(() ->
                        proposals.accept(repository, change.id(), OWNER.userId(), 1, ProposalServiceTest::editor)));
        assertEquals(
                ProposalStatus.OPEN,
                proposals.ofAuthor(ALICE.userId()).getFirst().status());
        proposals.accept(repository, change.id(), OWNER.userId(), 2, ProposalServiceTest::editor);
        assertEquals("Run it twice", tags.get(repository, "install").tag().content());
    }

    @Test
    void theReviewShowsTheBaseAndTheTagAsItIsNow() {
        tags.create(repository, OWNER, tag("install", "Run it"));
        Proposal change = proposals.propose(repository, ALICE, update(1, tag("install", "Run it twice")));
        tags.update(repository, OWNER, "install", 1, tag("install", "Run it now"));

        ProposalService.Review review = proposals.review(repository, change.id());

        assertEquals("Run it twice", review.proposed().content());
        assertEquals("Run it", review.base().content());
        assertEquals(2, review.current().revision());
        assertEquals("Run it now", review.current().tag().content());
    }

    @Test
    void aClosedProposalIsNotClosedAgain() {
        Proposal proposal = proposals.propose(repository, ALICE, create(tag("install", "Run it")));
        proposals.reject(repository, proposal.id(), OWNER.userId(), "not needed");

        assertEquals(
                RefusalCode.PROPOSAL_CLOSED,
                refused(() -> proposals.accept(
                        repository, proposal.id(), OWNER.userId(), null, ProposalServiceTest::editor)));
        assertEquals(RefusalCode.PROPOSAL_CLOSED, refused(() -> proposals.withdraw(ALICE.userId(), proposal.id())));
        Proposal rejected = proposals.ofAuthor(ALICE.userId()).getFirst();
        assertEquals(ProposalStatus.REJECTED, rejected.status());
        assertEquals("not needed", rejected.reviewMessage());
        assertTrue(tags.list(repository).isEmpty());
    }

    @Test
    void onlyItsAuthorWithdrawsAProposal() {
        Proposal proposal = proposals.propose(repository, ALICE, create(tag("install", "Run it")));

        assertEquals(RefusalCode.NOT_FOUND, refused(() -> proposals.withdraw(BOB.userId(), proposal.id())));
        proposals.withdraw(ALICE.userId(), proposal.id());

        assertEquals(
                ProposalStatus.WITHDRAWN,
                proposals.ofAuthor(ALICE.userId()).getFirst().status());
    }

    @Test
    void anotherRepositoryCannotReviewAProposal() {
        Proposal proposal = proposals.propose(repository, ALICE, create(tag("install", "Run it")));
        Repository other = krileRepository("other");

        assertEquals(RefusalCode.NOT_FOUND, refused(() -> proposals.review(other, proposal.id())));
        assertEquals(
                RefusalCode.NOT_FOUND,
                refused(() ->
                        proposals.accept(other, proposal.id(), OWNER.userId(), null, ProposalServiceTest::editor)));
        assertEquals(
                RefusalCode.NOT_FOUND, refused(() -> proposals.reject(other, proposal.id(), OWNER.userId(), null)));
    }

    @Test
    void aUserKeepsAtMostTenProposalsOpenPerRepository() {
        for (int i = 0; i < ProposalService.MAX_OPEN; i++) {
            proposals.propose(repository, ALICE, create(tag("tag" + i, "Text")));
        }

        assertEquals(
                RefusalCode.PROPOSAL_LIMIT,
                refused(() -> proposals.propose(repository, ALICE, create(tag("more", "Text")))));
        proposals.propose(repository, BOB, create(tag("more", "Text")));
        proposals.propose(krileRepository("other"), ALICE, create(tag("more", "Text")));
    }

    @Test
    void privateAndGitRepositoriesTakeNoProposals() {
        query("INSERT INTO repository_meta(repository_id, visibility) VALUES (?, 'PRIVATE')")
                .single(call().bind(repository.id()))
                .insert();
        Repository git = data().repositories().byId(insertRepository("tags")).orElseThrow();

        assertEquals(
                RefusalCode.NOT_FOUND,
                refused(() -> proposals.propose(repository, ALICE, create(tag("install", "Run it")))));
        assertEquals(
                RefusalCode.NOT_FOUND, refused(() -> proposals.propose(git, ALICE, create(tag("install", "Run it")))));
        assertEquals(RefusalCode.NOT_FOUND, refused(() -> proposals.base(repository, "install")));
        verify(reports, never()).proposed(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void theProposedTagIsCheckedAsASaveChecksIt() {
        tags.create(repository, OWNER, tag("install", "Run it"));

        var taken = assertThrows(
                        InvalidFields.class,
                        () -> proposals.propose(repository, ALICE, create(tag("install", "Again"))))
                .fields();
        var broken = assertThrows(
                        InvalidFields.class, () -> proposals.propose(repository, ALICE, create(tag("Not Valid", ""))))
                .fields();
        var renamed = assertThrows(
                        InvalidFields.class,
                        () -> proposals.propose(
                                repository,
                                ALICE,
                                new ProposalInput(ProposalKind.UPDATE, "install", 1, tag("other", "x"), null)))
                .fields();

        assertEquals("taken", taken.get("tag.id"));
        assertEquals("invalid-format", broken.get("tag.id"));
        assertEquals("required", broken.get("tag.content"));
        assertEquals("immutable", renamed.get("tag.id"));
    }

    @Test
    void theOwnersListOpenProposalsFirst() {
        Proposal first = proposals.propose(repository, ALICE, create(tag("one", "Text")));
        Proposal second = proposals.propose(repository, BOB, create(tag("two", "Text")));
        proposals.reject(repository, first.id(), OWNER.userId(), null);

        assertEquals(
                List.of(second.id()),
                proposals.ofRepository(repository, false).stream()
                        .map(Proposal::id)
                        .toList());
        assertEquals(
                List.of(second.id(), first.id()),
                proposals.ofRepository(repository, true).stream()
                        .map(Proposal::id)
                        .toList());
    }

    @Test
    void acceptingADeletionRefusesATagSavedSinceTheReview() {
        tags.create(repository, OWNER, tag("install", "Run it"));
        Proposal deletion =
                proposals.propose(repository, ALICE, new ProposalInput(ProposalKind.DELETE, "install", 1, null, null));
        tags.update(repository, OWNER, "install", 1, tag("install", "Run it now"));

        assertEquals(
                RefusalCode.TAG_CHANGED,
                refused(() ->
                        proposals.accept(repository, deletion.id(), OWNER.userId(), 1, ProposalServiceTest::editor)));
        assertEquals(
                ProposalStatus.OPEN,
                proposals.ofAuthor(ALICE.userId()).getFirst().status());
        proposals.accept(repository, deletion.id(), OWNER.userId(), 2, ProposalServiceTest::editor);
        assertEquals(RefusalCode.NOT_FOUND, refused(() -> tags.get(repository, "install")));
    }

    @Test
    void acceptingAChangeNeedsTheReviewedRevision() {
        tags.create(repository, OWNER, tag("install", "Run it"));
        Proposal change = proposals.propose(repository, ALICE, update(1, tag("install", "Run it twice")));
        Proposal deletion =
                proposals.propose(repository, BOB, new ProposalInput(ProposalKind.DELETE, "install", 1, null, null));

        var forChange = assertThrows(
                        InvalidFields.class,
                        () -> proposals.accept(
                                repository, change.id(), OWNER.userId(), null, ProposalServiceTest::editor))
                .fields();
        var forDeletion = assertThrows(
                        InvalidFields.class,
                        () -> proposals.accept(
                                repository, deletion.id(), OWNER.userId(), null, ProposalServiceTest::editor))
                .fields();

        assertEquals("required", forChange.get("revision"));
        assertEquals("required", forDeletion.get("revision"));
    }

    @Test
    void messagesAreLimitedInLength() {
        String tooLong = "x".repeat(ProposalService.MAX_MESSAGE + 1);
        Proposal proposal = proposals.propose(repository, ALICE, create(tag("install", "Run it")));

        var proposed = assertThrows(
                        InvalidFields.class,
                        () -> proposals.propose(
                                repository,
                                ALICE,
                                new ProposalInput(ProposalKind.CREATE, null, null, tag("other", "x"), tooLong)))
                .fields();
        var rejected = assertThrows(
                        InvalidFields.class, () -> proposals.reject(repository, proposal.id(), OWNER.userId(), tooLong))
                .fields();

        assertEquals("too-long", proposed.get("message"));
        assertEquals("too-long", rejected.get("message"));
        proposals.reject(repository, proposal.id(), OWNER.userId(), "x".repeat(ProposalService.MAX_MESSAGE));
    }

    @Test
    void aTagIdHasOneOpenProposalForANewTag() {
        Proposal first = proposals.propose(repository, ALICE, create(tag("install", "Run it")));

        var taken = assertThrows(
                        InvalidFields.class,
                        () -> proposals.propose(repository, BOB, create(tag("install", "Run it too"))))
                .fields();
        assertEquals("taken", taken.get("tag.id"));
        proposals.withdraw(ALICE.userId(), first.id());
        proposals.propose(repository, BOB, create(tag("install", "Run it too")));
    }

    @Test
    void aNewTagWhoseIdWasTakenSinceIsNotAccepted() {
        Proposal proposal = proposals.propose(repository, ALICE, create(tag("install", "Run it")));
        tags.create(repository, OWNER, tag("install", "Owner text"));

        assertTrue(proposals.review(repository, proposal.id()).current() != null);
        var taken = assertThrows(
                        InvalidFields.class,
                        () -> proposals.accept(
                                repository, proposal.id(), OWNER.userId(), null, ProposalServiceTest::editor))
                .fields();
        assertEquals("taken", taken.get("id"));
        assertEquals("Owner text", tags.get(repository, "install").tag().content());
    }

    @Test
    void acceptingLeavesOutRelatedTagsDeletedSince() {
        tags.create(repository, OWNER, tag("setup", "Set it up"));
        KrileTagInput withRelated = new KrileTagInput(
                "install", "Install", List.of(), List.of(), TagType.TEXT, null, true, List.of("setup"), "Run it");
        Proposal proposal = proposals.propose(repository, ALICE, create(withRelated));
        tags.delete(repository, OWNER, "setup");

        proposals.accept(repository, proposal.id(), OWNER.userId(), null, ProposalServiceTest::editor);

        assertEquals(List.of(), tags.get(repository, "install").tag().related());
    }

    @Test
    void onlyListedAndUnlistedRepositoriesOnKrileTakeProposals() {
        Repository git = data().repositories().byId(insertRepository("tags")).orElseThrow();
        Repository hidden = krileRepository("hidden");
        query("INSERT INTO repository_meta(repository_id, visibility) VALUES (?, 'PRIVATE')")
                .single(call().bind(hidden.id()))
                .insert();

        assertTrue(ProposalService.takesProposals(repository));
        assertFalse(ProposalService.takesProposals(git));
        assertFalse(ProposalService.takesProposals(hidden));
    }
}
