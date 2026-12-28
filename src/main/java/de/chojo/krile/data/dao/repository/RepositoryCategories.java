/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.data.dao.repository;

import de.chojo.krile.data.access.CategoryData;
import de.chojo.krile.data.dao.Category;
import de.chojo.krile.tagimport.exception.ParsingException;
import de.chojo.krile.tagimport.repo.RawRepository;
import org.intellij.lang.annotations.Language;

import java.util.List;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;

public class RepositoryCategories {
    private final Meta meta;
    private final CategoryData categories;

    public RepositoryCategories(Meta meta, CategoryData categories) {
        this.meta = meta;
        this.categories = categories;
    }

    /**
     * Updates the categories in the given repository based on the category names specified in the repository's configuration.
     *
     * @param repository The repository to update the categories in.
     * @throws ParsingException if there is an error parsing the repository's configuration.
     */
    public void updateCategories(RawRepository repository) throws ParsingException {
        update(repository.configuration().category());
    }

    /**
     * Replaces the categories of the repository.
     *
     * @param names the names of the categories, created if they are new
     */
    public void update(List<String> names) {
        query("DELETE FROM repository_category WHERE repository_id = ?")
                .single(call().bind(meta.repository().id()))
                .delete();
        for (String name : names) {
            categories.getOrCreate(name).ifPresent(category -> assign(category));
        }
    }

    /**
     * Assigns a category to a repository.
     *
     * @param category The category to be assigned.
     */
    public void assignCategory(Category category) {
        assign(category);
    }

    private void assign(Category category) {
        @Language("postgresql")
        var insert = """
                INSERT INTO repository_category(repository_id, category_id) VALUES(?,?)""";
        query(insert)
                .single(call().bind(meta.repository().id()).bind(category.id()))
                .insert();
    }

    /**
     * Retrieves all categories for the specified repository.
     *
     * @return A list of Category objects representing the categories.
     */
    public List<Category> all() {
        @Language("postgresql")
        var select = """
                SELECT id, category
                FROM repository_category rc
                         LEFT JOIN category c ON c.id = rc.category_id
                WHERE repository_id = ?""";
        return query(select)
                .single(call().bind(meta.repository().id()))
                .map(Category::build)
                .all();
    }
}
