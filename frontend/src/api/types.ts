/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import type {components} from './schema'

/**
 * The logged-in user.
 */
export type Me = components['schemas']['Me']

/**
 * The links of the footer.
 */
export type FooterLinks = components['schemas']['FooterLinks']

/**
 * A repository in a list.
 */
export type RepositoryEntry = components['schemas']['RepositoryEntry']

/**
 * One page of a repository search.
 */
export type RepositoryPage = components['schemas']['RepositoryPage']

/**
 * The repositories the start page shows.
 */
export type Featured = components['schemas']['Featured']

/**
 * One repository with its owners and links.
 */
export type RepositoryDetail = components['schemas']['RepositoryDetail']

/**
 * A tag in a list.
 */
export type TagEntry = components['schemas']['TagEntry']

/**
 * One page of a tag search.
 */
export type TagPage = components['schemas']['TagPage']

/**
 * One tag with its pages and metadata.
 */
export type TagDetail = components['schemas']['TagDetail']

/**
 * A refused request, with its stable code.
 */
export type ApiError = components['schemas']['ApiError']

/**
 * A guild the user administrates, with an invite where Krile is missing.
 */
export type GuildEntry = components['schemas']['GuildEntry']

/**
 * A guild with its channels and report channel.
 */
export type GuildDetail = components['schemas']['GuildDetail']

/**
 * A repository of a guild, with its priority and update state.
 */
export type ManagedRepository = components['schemas']['ManagedRepository']

/**
 * A step of adding a repository.
 */
export type ImportStep = components['schemas']['ImportStep']

/**
 * One line of the progress of adding a repository.
 */
export type ImportLine = components['schemas']['ImportLine']

/**
 * A tag a guild uses, with its views there.
 */
export type UsedTagEntry = components['schemas']['UsedTagEntry']

/**
 * A tag name or alias of a guild, and whether `/tag` serves it.
 */
export type GuildTagEntry = components['schemas']['GuildTagEntry']

/**
 * A repository as its owner sees it.
 */
export type OwnedRepository = components['schemas']['OwnedRepository']

/**
 * The guild a repository reports update problems to.
 */
export type ReportGuild = components['schemas']['ReportGuild']

/**
 * A token for update requests, shown once after it was created.
 */
export type CreatedToken = components['schemas']['CreatedToken']

/**
 * The totals of the instance, for the bot owners.
 */
export type AdminOverview = components['schemas']['Overview']

/**
 * A repository of the instance as the bot owners see it.
 */
export type AdminRepository = components['schemas']['AdminRepository']

/**
 * One page of the repositories of the instance.
 */
export type AdminRepositoryPage = components['schemas']['AdminRepositoryPage']
