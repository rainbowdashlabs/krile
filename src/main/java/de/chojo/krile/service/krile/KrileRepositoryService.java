/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.service.krile;

import com.google.inject.Inject;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.Transactions;
import de.chojo.krile.data.access.RepositoryData;
import de.chojo.krile.data.dao.Repository;
import de.chojo.krile.data.dao.repository.RepositorySettings;
import de.chojo.krile.data.dao.repository.Source;
import de.chojo.krile.data.dao.repository.Visibility;
import de.chojo.krile.service.FieldErrors;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.tagimport.repo.RepoConfig;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Creates repositories that live on Krile and changes their settings.
 *
 * <p>
 * A namespace belongs to the owners of the repositories in it: the first repository claims it, and only an owner of
 * one of its repositories may create another one in it.
 */
public class KrileRepositoryService {
    public static final Pattern NAMESPACE = Pattern.compile("[a-z0-9-]{3,32}");
    public static final Pattern NAME = Pattern.compile("[a-z0-9-]{1,64}");
    public static final int MAX_DISPLAY_NAME = 100;
    public static final int MAX_DESCRIPTION = 1000;
    public static final int MAX_LANGUAGE = 32;
    public static final int MAX_CATEGORIES = 25;
    public static final int MAX_CATEGORY = 100;
    public static final int MAX_INVITE = 200;

    private final Configuration configuration;
    private final RepositoryData repositories;

    @Inject
    public KrileRepositoryService(Configuration configuration, RepositoryData repositories) {
        this.configuration = configuration;
        this.repositories = repositories;
    }

    /**
     * Creates a repository on Krile with its settings, in one transaction.
     *
     * @param creator the user who creates it and becomes an owner
     * @param input   the repository
     * @return the repository
     * @throws de.chojo.krile.service.InvalidFields if a field breaks its rules, a namespace of other owners and a
     *                                              name already used in the namespace included
     */
    public Repository create(long creator, NewKrileRepository input) {
        FieldErrors errors = new FieldErrors();
        String namespace = errors.matching("namespace", input.namespace(), NAMESPACE);
        String name = errors.matching("name", input.name(), NAME);
        if (input.settings() == null) throw FieldErrors.single("settings", FieldErrors.REQUIRED);
        RepositorySettings settings = settings(input.settings(), "settings.", creator, errors);
        errors.throwIfAny();
        String url = "%s/repositories/%s/%s/%s"
                .formatted(configuration.main().api().url(), Source.KRILE_PLATFORM, namespace, name);
        return Transactions.inTransaction(() -> {
            if (!repositories.claimNamespace(namespace, creator)) {
                throw FieldErrors.single("namespace", FieldErrors.TAKEN);
            }
            Repository repository = repositories
                    .createKrile(namespace, name, url)
                    .orElseThrow(() -> FieldErrors.single("name", FieldErrors.TAKEN));
            repository.meta().update(settings);
            repository.data().changed();
            return repository;
        });
    }

    /**
     * Replaces the settings of a repository on Krile.
     *
     * @param repository the repository
     * @param input      the settings
     * @throws de.chojo.krile.service.InvalidFields if a field breaks its rules
     */
    public void update(Repository repository, KrileRepositorySettings input) {
        FieldErrors errors = new FieldErrors();
        RepositorySettings settings = settings(input, "", null, errors);
        errors.throwIfAny();
        Transactions.inTransaction(() -> {
            repository.meta().update(settings);
            return null;
        });
    }

    /**
     * The repository if it lives on Krile.
     *
     * @param repository the repository
     * @return the repository
     * @throws Refusal {@link RefusalCode#NOT_FOUND} for a git repository, whose settings come from its
     *                 {@code krile.yml}
     */
    public static Repository requireKrile(Repository repository) {
        if (repository.source() != Source.KRILE) throw new Refusal(RefusalCode.NOT_FOUND);
        return repository;
    }

    private static RepositorySettings settings(
            KrileRepositorySettings input, String prefix, @Nullable Long creator, FieldErrors errors) {
        Visibility visibility = input.visibility();
        if (visibility == null) errors.add(prefix + "visibility", FieldErrors.REQUIRED);
        List<Long> owners = new ArrayList<>();
        for (int i = 0; i < input.owners().size(); i++) {
            Long owner = errors.snowflake(
                    FieldErrors.entry(prefix + "owners", i), input.owners().get(i));
            if (owner != null && !owners.contains(owner)) owners.add(owner);
        }
        if (creator != null && !owners.contains(creator)) owners.add(creator);
        if (owners.isEmpty()) errors.add(prefix + "owners", FieldErrors.REQUIRED);
        if (owners.size() > RepoConfig.MAX_OWNERS) errors.add(prefix + "owners", FieldErrors.TOO_MANY);
        return new RepositorySettings(
                errors.optional(prefix + "name", input.name(), MAX_DISPLAY_NAME),
                errors.optional(prefix + "description", input.description(), MAX_DESCRIPTION),
                visibility == null ? Visibility.UNLISTED : visibility,
                errors.optional(prefix + "language", input.language(), MAX_LANGUAGE),
                errors.snowflake(prefix + "guild", input.guild()),
                errors.httpsUrl(prefix + "invite", input.invite(), MAX_INVITE),
                errors.names(prefix + "categories", input.categories(), MAX_CATEGORIES, MAX_CATEGORY),
                List.copyOf(owners));
    }
}
