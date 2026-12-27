/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository.tags;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The related tags of one tag, resolved against the tags of its repository.
 *
 * @param ids      database ids of the related tags, in the listed order without duplicates
 * @param warnings listed ids that were left out
 */
public record RelatedResolution(List<Integer> ids, List<RelatedTagWarning> warnings) {
    /**
     * Resolves the related ids a tag lists.
     *
     * @param tagId   id of the listing tag
     * @param related listed ids of related tags
     * @param tags    database ids of the repository's tags by their tag id
     * @return the resolved ids and the ids left out
     */
    public static RelatedResolution resolve(String tagId, List<String> related, Map<String, Integer> tags) {
        Set<Integer> ids = new LinkedHashSet<>();
        List<RelatedTagWarning> warnings = new ArrayList<>();
        for (String relatedId : related) {
            if (relatedId.equals(tagId)) {
                warnings.add(new RelatedTagWarning(tagId, relatedId, RelatedTagWarning.Reason.SELF));
                continue;
            }
            Integer id = tags.get(relatedId);
            if (id == null) {
                warnings.add(new RelatedTagWarning(tagId, relatedId, RelatedTagWarning.Reason.UNKNOWN));
                continue;
            }
            ids.add(id);
        }
        return new RelatedResolution(List.copyOf(ids), List.copyOf(warnings));
    }
}
