/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data;

import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.sadu.queries.api.transaction.Transaction;

import java.util.function.Supplier;

/**
 * Runs work in one database transaction, bound to the current thread, so every query the work runs takes part in it.
 *
 * <p>
 * Inside a web request the work joins the transaction of the request, which commits once the request succeeded.
 * Krile's query configuration logs failed statements instead of throwing them, so a failed statement only shows in the
 * transaction. When one failed, the work ends with an internal refusal and the transaction rolls back. A refusal or
 * other exception the work throws rolls it back too and reaches the caller unchanged.
 */
public final class Transactions {
    private Transactions() {}

    /**
     * Runs the work in one transaction.
     *
     * @param work the work
     * @param <T>  the result of the work
     * @return the result of the work
     * @throws Refusal with {@link RefusalCode#INTERNAL} when a statement failed
     */
    public static <T> T inTransaction(Supplier<T> work) {
        try (Transaction transaction = Transaction.begin()) {
            T result = work.get();
            if (!transaction.commit()) {
                Throwable cause = transaction.exceptions().isEmpty()
                        ? null
                        : transaction.exceptions().getFirst();
                throw new Refusal(RefusalCode.INTERNAL, null, cause);
            }
            return result;
        }
    }
}
