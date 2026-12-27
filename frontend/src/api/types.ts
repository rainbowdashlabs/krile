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
