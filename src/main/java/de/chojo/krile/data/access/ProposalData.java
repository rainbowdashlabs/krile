/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import de.chojo.sadu.mapper.wrapper.Row;
import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static de.chojo.sadu.queries.converter.StandardValueConverter.INSTANT_TIMESTAMP;

/**
 * Proposed changes to tags of repositories on Krile, from users who do not own them.
 */
public class ProposalData {
    @Language("postgresql")
    private static final String SELECT = """
            SELECT p.id, p.repository_id, r.platform || ':' || r.name || '/' || r.repo AS identifier, p.tag_key,
                   p.base_revision, p.kind, p.snapshot::TEXT AS snapshot, p.message, p.author_id, p.status,
                   p.reviewer_id, p.review_message, p.created, p.closed
            FROM tag_proposal p
                JOIN repository r ON r.id = p.repository_id""";

    /**
     * Most proposals a user's list shows, the latest first.
     */
    public static final int MAX_LISTED = 100;

    /**
     * Stores an open proposal.
     *
     * @param repositoryId the repository
     * @param tagKey       the id of the tag it creates, changes or deletes
     * @param baseRevision the revision a change or deletion starts from, null for a new tag
     * @param kind         what the proposal does
     * @param snapshot     the JSON of the proposed tag, null for a deletion
     * @param message      what the author wrote about it
     * @param authorId     the Discord id of the author
     * @return the id of the proposal
     */
    public int add(
            int repositoryId,
            String tagKey,
            @Nullable Integer baseRevision,
            ProposalKind kind,
            @Nullable String snapshot,
            @Nullable String message,
            long authorId) {
        return query("""
                        INSERT INTO tag_proposal(repository_id, tag_key, base_revision, kind, snapshot, message, author_id)
                        VALUES (?, ?, ?, ?, ?::JSONB, ?, ?)
                        RETURNING id""")
                .single(call().bind(repositoryId)
                        .bind(tagKey)
                        .bind(baseRevision)
                        .bind(kind.name())
                        .bind(snapshot)
                        .bind(message)
                        .bind(authorId))
                .map(row -> row.getInt("id"))
                .first()
                .orElseThrow();
    }

    /**
     * Holds the proposals of a user to a repository for the rest of the transaction, so concurrent proposals of them
     * take turns and the limit of open ones holds.
     *
     * @param repositoryId the repository
     * @param authorId     the Discord id of the user
     */
    public void lockAuthor(int repositoryId, long authorId) {
        query("SELECT 1 FROM pg_advisory_xact_lock(?, hashtext('proposal:' || ?::TEXT))")
                .single(call().bind(repositoryId).bind(authorId))
                .map(row -> row.getInt(1))
                .first();
    }

    /**
     * Whether a repository has an open proposal for a new tag with an id.
     *
     * @param repositoryId the repository
     * @param tagKey       the id of the tag
     * @return true when one is open
     */
    public boolean openCreate(int repositoryId, String tagKey) {
        return query("""
                        SELECT exists(SELECT 1 FROM tag_proposal
                                      WHERE repository_id = ? AND tag_key = ? AND kind = 'CREATE' AND status = 'OPEN')
                            AS taken""")
                .single(call().bind(repositoryId).bind(tagKey))
                .map(row -> row.getBoolean("taken"))
                .first()
                .orElse(false);
    }

    /**
     * How many proposals of a user to a repository are open.
     *
     * @param repositoryId the repository
     * @param authorId     the Discord id of the user
     * @return the number of open proposals
     */
    public int open(int repositoryId, long authorId) {
        return query("""
                        SELECT count(*) AS count FROM tag_proposal
                        WHERE repository_id = ? AND author_id = ? AND status = 'OPEN'""")
                .single(call().bind(repositoryId).bind(authorId))
                .map(row -> row.getInt("count"))
                .first()
                .orElse(0);
    }

    /**
     * A proposal, held for the rest of the transaction so it is closed only once.
     *
     * @param id the id of the proposal
     * @return the proposal, or empty if there is none with this id
     */
    public Optional<Proposal> locked(int id) {
        return query(SELECT + " WHERE p.id = ? FOR UPDATE OF p")
                .single(call().bind(id))
                .map(ProposalData::proposal)
                .first();
    }

    /**
     * A proposal.
     *
     * @param id the id of the proposal
     * @return the proposal, or empty if there is none with this id
     */
    public Optional<Proposal> byId(int id) {
        return query(SELECT + " WHERE p.id = ?")
                .single(call().bind(id))
                .map(ProposalData::proposal)
                .first();
    }

    /**
     * The proposals of a user, the latest first, at most {@link #MAX_LISTED}.
     *
     * @param authorId the Discord id of the user
     * @return the proposals
     */
    public List<Proposal> ofAuthor(long authorId) {
        return query(SELECT + " WHERE p.author_id = ? ORDER BY p.created DESC, p.id DESC LIMIT ?")
                .single(call().bind(authorId).bind(MAX_LISTED))
                .map(ProposalData::proposal)
                .all();
    }

    /**
     * The proposals to a repository, the oldest open ones first and then the latest closed ones.
     *
     * @param repositoryId the repository
     * @param closed       whether closed proposals are listed too, at most {@link #MAX_LISTED} of them
     * @return the proposals
     */
    public List<Proposal> ofRepository(int repositoryId, boolean closed) {
        List<Proposal> open = query(
                        SELECT + " WHERE p.repository_id = ? AND p.status = 'OPEN' ORDER BY p.created, p.id")
                .single(call().bind(repositoryId))
                .map(ProposalData::proposal)
                .all();
        if (!closed) return open;
        List<Proposal> done = query(SELECT
                        + " WHERE p.repository_id = ? AND p.status <> 'OPEN' ORDER BY p.closed DESC, p.id DESC LIMIT ?")
                .single(call().bind(repositoryId).bind(MAX_LISTED))
                .map(ProposalData::proposal)
                .all();
        return Stream.concat(open.stream(), done.stream()).toList();
    }

    /**
     * Closes an open proposal.
     *
     * @param id            the id of the proposal
     * @param status        how it is closed
     * @param reviewerId    the Discord id of the owner who reviewed it, null when its author withdraws it
     * @param reviewMessage what the reviewer wrote
     * @return true when it was open and is closed now
     */
    public boolean close(int id, ProposalStatus status, @Nullable Long reviewerId, @Nullable String reviewMessage) {
        return query("""
                        UPDATE tag_proposal
                        SET status = ?, reviewer_id = ?, review_message = ?, closed = (now() AT TIME ZONE 'UTC')
                        WHERE id = ? AND status = 'OPEN'""")
                .single(call().bind(status.name())
                        .bind(reviewerId)
                        .bind(reviewMessage)
                        .bind(id))
                .update()
                .changed();
    }

    private static Proposal proposal(Row row) throws SQLException {
        return new Proposal(
                row.getInt("id"),
                row.getInt("repository_id"),
                row.getString("identifier"),
                row.getString("tag_key"),
                row.getObject("base_revision", Integer.class),
                ProposalKind.valueOf(row.getString("kind")),
                row.getString("snapshot"),
                row.getString("message"),
                row.getLong("author_id"),
                ProposalStatus.valueOf(row.getString("status")),
                row.getObject("reviewer_id", Long.class),
                row.getString("review_message"),
                row.get("created", INSTANT_TIMESTAMP),
                row.get("closed", INSTANT_TIMESTAMP));
    }

    /**
     * What a proposal does to its tag.
     */
    public enum ProposalKind {
        CREATE,
        UPDATE,
        DELETE
    }

    /**
     * Where a proposal stands.
     */
    public enum ProposalStatus {
        OPEN,
        ACCEPTED,
        REJECTED,
        WITHDRAWN
    }

    /**
     * A stored proposal.
     *
     * @param id            the id of the proposal
     * @param repositoryId  the repository
     * @param identifier    the identifier of the repository
     * @param tagKey        the id of the tag
     * @param baseRevision  the revision a change or deletion starts from, null for a new tag
     * @param kind          what it does
     * @param snapshot      the JSON of the proposed tag, null for a deletion
     * @param message       what its author wrote
     * @param authorId      the Discord id of its author
     * @param status        where it stands
     * @param reviewerId    the owner who reviewed it
     * @param reviewMessage what the reviewer wrote
     * @param created       when it was proposed
     * @param closed        when it was closed, null while it is open
     */
    public record Proposal(
            int id,
            int repositoryId,
            String identifier,
            String tagKey,
            @Nullable Integer baseRevision,
            ProposalKind kind,
            @Nullable String snapshot,
            @Nullable String message,
            long authorId,
            ProposalStatus status,
            @Nullable Long reviewerId,
            @Nullable String reviewMessage,
            Instant created,
            @Nullable Instant closed) {}
}
