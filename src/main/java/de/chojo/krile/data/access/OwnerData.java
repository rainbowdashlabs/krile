/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.access;

import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

import static de.chojo.krile.data.access.ManageData.instant;
import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

/**
 * The repositories a user owns, as the web interface lists them for their owners.
 */
public class OwnerData {
    /**
     * The repositories a user is an owner of, a failing one first, then by identifier.
     *
     * @param userId id of the user
     * @return the repositories
     */
    public List<OwnedRepositoryEntry> owned(long userId) {
        @Language("postgresql")
        var select = """
                SELECT r.id,
                       r.identifier,
                       rm.name,
                       extract(EPOCH FROM d.checked)::BIGINT                                          AS checked_epoch,
                       extract(EPOCH FROM d.updated)::BIGINT                                          AS updated_epoch,
                       d.commit,
                       d.branch,
                       d.status,
                       rm.guild_id,
                       gs.report_channel,
                       (SELECT count(*) FROM guild_repository gr WHERE gr.repository_id = r.id)::INTEGER AS guilds,
                       EXISTS(SELECT 1 FROM repository_token rt WHERE rt.repository_id = r.id)        AS token
                FROM repository_owner ro
                         JOIN repository r ON r.id = ro.repository_id
                         LEFT JOIN repository_meta rm ON rm.repository_id = r.id
                         LEFT JOIN repository_data d ON d.repository_id = r.id
                         LEFT JOIN guild_settings gs ON gs.guild_id = rm.guild_id
                WHERE ro.user_id = ?
                ORDER BY d.status IS NULL, lower(r.identifier)""";
        return query(select)
                .single(call().bind(userId))
                .map(row -> new OwnedRepositoryEntry(
                        row.getInt("id"),
                        row.getString("identifier"),
                        row.getString("name"),
                        instant(row, "checked_epoch"),
                        instant(row, "updated_epoch"),
                        row.getString("commit"),
                        row.getString("branch"),
                        row.getString("status"),
                        row.getObject("guild_id", Long.class),
                        row.getObject("report_channel", Long.class),
                        row.getInt("guilds"),
                        row.getBoolean("token")))
                .all();
    }

    /**
     * A repository as its owner sees it.
     *
     * @param id            id of the repository
     * @param identifier    identifier of the repository
     * @param name          display name from its meta, if it has one
     * @param checked       when Krile last checked it for changes
     * @param updated       when Krile last took over a change
     * @param commit        the commit Krile serves
     * @param branch        the branch Krile follows
     * @param status        why the last update failed, null when it worked
     * @param guildId       the guild the repository reports to, from its {@code krile.yml}
     * @param reportChannel the channel that guild set for reports
     * @param guilds        how many guilds use the repository
     * @param token         whether a token for update requests exists
     */
    public record OwnedRepositoryEntry(
            int id,
            String identifier,
            @Nullable String name,
            @Nullable Instant checked,
            @Nullable Instant updated,
            @Nullable String commit,
            @Nullable String branch,
            @Nullable String status,
            @Nullable Long guildId,
            @Nullable Long reportChannel,
            int guilds,
            boolean token) {}
}
