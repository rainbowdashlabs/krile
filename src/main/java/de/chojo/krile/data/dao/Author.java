/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao;

import de.chojo.sadu.mapper.wrapper.Row;
import org.jspecify.annotations.Nullable;

import java.sql.SQLException;

/**
 * An author of tags. Authors of git tags come from the commits and have a name and a mail; authors of Krile tags are
 * Discord users with the name of their last save.
 *
 * @param id     id of the author
 * @param name   name of the author
 * @param mail   mail from the commits, null for a Discord user
 * @param userId Discord user id, null for an author from the commits
 */
public record Author(
        int id,
        String name,
        @Nullable String mail,
        @Nullable Long userId) {
    /**
     * Stands in when a tag has no recorded author.
     */
    public static final Author NONE = new Author(-1, "none", "none", null);

    /**
     * Reads an author from the columns {@code id}, {@code name}, {@code mail} and {@code user_id}.
     *
     * @param row the row
     * @return the author
     * @throws SQLException if a column cannot be read
     */
    public static Author build(Row row) throws SQLException {
        return build(row, "id", "name", "mail", "user_id");
    }

    /**
     * Reads an author from columns with the given names.
     *
     * @param row    the row
     * @param id     column of the id
     * @param name   column of the name
     * @param mail   column of the mail
     * @param userId column of the Discord user id
     * @return the author
     * @throws SQLException if a column cannot be read
     */
    public static Author build(Row row, String id, String name, String mail, String userId) throws SQLException {
        return new Author(row.getInt(id), row.getString(name), row.getString(mail), row.getObject(userId, Long.class));
    }
}
