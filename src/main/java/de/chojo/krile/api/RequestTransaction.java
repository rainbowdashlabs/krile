/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api;

import de.chojo.krile.service.RefusalCode;
import de.chojo.logutil.marker.LogNotify;
import de.chojo.sadu.queries.api.transaction.Transaction;
import de.chojo.sadu.queries.api.transaction.TransactionRolledBack;
import io.javalin.http.Context;
import io.javalin.http.HandlerType;
import io.javalin.security.RouteRole;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Set;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * Runs every matched request that changes data in one database transaction, so it either changes everything it set out
 * to or nothing.
 *
 * <p>
 * The transaction begins after the access check and is bound to the thread of the request; every query of the request
 * joins it. It commits when the request answers with a status below 400 and rolls back otherwise. When the commit
 * fails, the request answers with an internal error instead. Work that has to wait for the commit, such as updating
 * Discord commands, registers itself with {@link Transaction#whenCommitted(Runnable)}; when that work fails, the data
 * is committed already, so the failure is logged and the answer stays.
 *
 * <p>
 * Reading requests ({@code GET}, {@code HEAD}, {@code OPTIONS}) run without one, so a page that waits for Discord
 * between its queries holds no connection meanwhile. A route that runs for a long time and must not hold one
 * transaction throughout, such as a streamed import, adds {@link #SKIP} to its roles.
 */
public enum RequestTransaction implements RouteRole {
    /**
     * Marks a route whose request runs without a request transaction.
     */
    SKIP;

    private static final Logger log = getLogger(RequestTransaction.class);
    private static final String ATTRIBUTE = "krile.transaction";
    private static final Set<HandlerType> READING = Set.of(HandlerType.GET, HandlerType.HEAD, HandlerType.OPTIONS);

    /**
     * Begins the transaction of a request, unless it only reads or its route skips it.
     *
     * @param ctx the request
     */
    static void begin(Context ctx) {
        if (READING.contains(ctx.method()) || ctx.routeRoles().contains(SKIP)) return;
        ctx.attribute(ATTRIBUTE, Transaction.begin());
    }

    /**
     * Commits or rolls back the transaction of a request, if it has one.
     *
     * @param ctx the request
     */
    static void end(Context ctx) {
        Transaction transaction = ctx.attribute(ATTRIBUTE);
        if (transaction == null) return;
        ctx.attribute(ATTRIBUTE, null);
        if (ctx.statusCode() >= 400) {
            rollBack(ctx, transaction);
            return;
        }
        try (transaction) {
            if (!transaction.commit()) {
                rolledBack(
                        ctx,
                        transaction.exceptions().isEmpty()
                                ? null
                                : transaction.exceptions().getFirst());
            }
        } catch (TransactionRolledBack e) {
            rolledBack(ctx, e);
        } catch (RuntimeException e) {
            log.error(
                    LogNotify.NOTIFY_ADMIN,
                    "Work after the commit of {} {} failed; the data is committed",
                    ctx.method(),
                    ctx.path(),
                    e);
        }
    }

    private static void rollBack(Context ctx, Transaction transaction) {
        try (transaction) {
            transaction.rollback();
        } catch (RuntimeException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Rolling back {} {} failed", ctx.method(), ctx.path(), e);
        }
    }

    private static void rolledBack(Context ctx, @Nullable Throwable cause) {
        log.error(LogNotify.NOTIFY_ADMIN, "The transaction of {} {} rolled back", ctx.method(), ctx.path(), cause);
        ApiErrors.answer(ctx, RefusalCode.INTERNAL.status(), ApiError.of(RefusalCode.INTERNAL));
    }
}
