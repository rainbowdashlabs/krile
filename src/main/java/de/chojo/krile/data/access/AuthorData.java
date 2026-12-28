/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import de.chojo.krile.data.dao.Author;
import de.chojo.krile.tagimport.tag.entities.RawAuthor;
import de.chojo.sadu.queries.api.transaction.Transaction;
import org.intellij.lang.annotations.Language;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

public class AuthorData {
    private final Cache<Integer, Author> authorCache =
            CacheBuilder.newBuilder().expireAfterAccess(30, TimeUnit.MINUTES).build();

    /**
     * The stored author of a raw author, created if it is new. A Discord user is stored once by their id and keeps the
     * name of their last save.
     *
     * @param author the raw author
     * @return the author, or empty if it could not be stored
     */
    public Optional<Author> getOrCreate(RawAuthor author) {
        Long userId = author.userId();
        if (userId != null) return user(userId, author.name());
        return get(author).or(() -> create(author));
    }

    private Optional<Author> user(long userId, String name) {
        @Language("postgresql")
        var query = """
                INSERT INTO author(name, user_id)
                VALUES (?, ?)
                ON CONFLICT(user_id) WHERE user_id IS NOT NULL
                    DO UPDATE SET name = excluded.name
                RETURNING id, name, mail, user_id""";
        return cache(query(query)
                .single(call().bind(name).bind(userId))
                .map(Author::build)
                .first());
    }

    /**
     * Create a new author in the database.
     *
     * @param author the raw author object containing the name and mail of the author
     * @return an Optional object containing the created Author, if successful; otherwise empty
     */
    public Optional<Author> create(RawAuthor author) {
        @Language("postgresql")
        var query = """
                INSERT INTO author(name, mail)
                VALUES (?, ?)
                ON CONFLICT(name, mail)
                    DO NOTHING
                RETURNING id, name, mail, user_id""";
        return cache(query(query)
                .single(call().bind(author.name()).bind(author.mail()))
                .map(Author::build)
                .first());
    }

    /**
     * Retrieve an existing author from the database based on their name and mail.
     *
     * @param author the raw author object containing the name and mail of the author
     * @return an Optional object containing the retrieved Author if it exists; otherwise empty
     */
    public Optional<Author> get(RawAuthor author) {
        @Language("postgresql")
        var query = """
                SELECT id, name, mail, user_id FROM author WHERE name = ? AND mail = ?""";
        return cache(query(query)
                .single(call().bind(author.name()).bind(author.mail()))
                .map(Author::build)
                .first());
    }

    /**
     * Retrieve an existing author from the cache based on their ID. If the author is not found in the cache,
     * it will be retrieved from the database and then cached.
     *
     * @param id the ID of the author
     * @return an Optional object containing the retrieved Author if it exists in the cache or database; otherwise empty
     */
    public Optional<Author> get(int id) {
        return Optional.ofNullable(authorCache.getIfPresent(id))
                .or(() -> retrieveById(id))
                .map(this::cache);
    }

    private Author cache(Author author) {
        Transaction.whenCommitted(() -> authorCache.put(author.id(), author));
        return author;
    }

    private Optional<Author> cache(Optional<Author> author) {
        author.ifPresent(this::cache);
        return author;
    }

    /**
     * The stored author of a Discord user.
     *
     * @param userId the id of the user
     * @return the author, or empty if the user never saved anything on Krile
     */
    public Optional<Author> byUser(long userId) {
        @Language("postgresql")
        var query = """
                SELECT id, name, mail, user_id FROM author WHERE user_id = ?""";
        return query(query).single(call().bind(userId)).map(Author::build).first();
    }

    private Optional<Author> retrieveById(int id) {
        @Language("postgresql")
        var query = """
                SELECT id, name, mail, user_id FROM author WHERE id = ?""";
        return query(query).single(call().bind(id)).map(Author::build).first();
    }
}
