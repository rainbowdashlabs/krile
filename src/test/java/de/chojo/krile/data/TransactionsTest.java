/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data;

import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.sadu.queries.api.transaction.Transaction;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionsTest extends DatabaseTest {
    private static final String INSERT = "INSERT INTO author(name, mail) VALUES (?, 'mail')";

    private static int authors() {
        return query("SELECT count(*) AS count FROM author")
                .single()
                .map(row -> row.getInt("count"))
                .first()
                .orElseThrow();
    }

    @Test
    void commitsWhenTheWorkReturns() {
        int result = Transactions.inTransaction(() -> {
            query(INSERT).single(call().bind("first")).insert();
            query(INSERT).single(call().bind("second")).insert();
            return 2;
        });

        assertEquals(2, result);
        assertEquals(2, authors());
    }

    @Test
    void rollsBackARefusalAndPassesItOn() {
        Refusal refusal = new Refusal(RefusalCode.NOT_FOUND);

        Refusal thrown = assertThrows(
                Refusal.class,
                () -> Transactions.inTransaction(() -> {
                    query(INSERT).single(call().bind("first")).insert();
                    throw refusal;
                }));

        assertSame(refusal, thrown);
        assertEquals(0, authors());
    }

    @Test
    void rollsBackAFailedStatementAsAnInternalError() {
        Refusal thrown = assertThrows(
                Refusal.class,
                () -> Transactions.inTransaction(() -> {
                    query(INSERT).single(call().bind("first")).insert();
                    query("INSERT INTO author(name, mail, user_id) VALUES ('x', NULL, NULL)")
                            .single()
                            .insert();
                    return null;
                }));

        assertEquals(RefusalCode.INTERNAL, thrown.code());
        assertEquals(0, authors());
    }

    @Test
    void joinsAnOuterTransactionThatDecidesTheCommit() {
        try (Transaction outer = Transaction.begin()) {
            Transactions.inTransaction(() -> {
                query(INSERT).single(call().bind("inner")).insert();
                return null;
            });
            outer.rollback();
        }

        assertEquals(0, authors());
    }

    @Test
    void runsWorkWaitingForTheCommitOnlyOnceCommitted() {
        AtomicBoolean ran = new AtomicBoolean();

        Transactions.inTransaction(() -> {
            Transaction.whenCommitted(() -> ran.set(true));
            assertFalse(ran.get());
            return null;
        });

        assertTrue(ran.get());
    }
}
