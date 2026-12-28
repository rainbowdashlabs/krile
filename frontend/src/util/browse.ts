/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

import type {TagDetail} from '~/api/types'

/**
 * What the directory searches for.
 */
export type SearchKind = 'repositories' | 'tags'

/**
 * The filters of a search as the address holds them. Pages are counted from 1, as the reader sees them.
 */
export interface SearchState {
    kind: SearchKind
    name: string
    category: string
    language: string
    platform: string
    user: string
    page: number
}

/**
 * The filters each kind of search offers beyond the name.
 */
export const FILTERS: Record<SearchKind, readonly ('category' | 'language' | 'platform' | 'user')[]> = {
    repositories: ['category', 'language', 'platform', 'user'],
    tags: ['category', 'language'],
}

/**
 * Entries per page of a search.
 */
export const PAGE_SIZE = 20

type QueryValue = string | null | (string | null)[] | undefined

function text(value: QueryValue): string {
    const first = Array.isArray(value) ? value[0] : value
    return typeof first === 'string' ? first.trim() : ''
}

/**
 * Reads the search from the query of the address. Unknown or broken values fall back to an empty filter and the
 * first page.
 *
 * @param query the query of the address
 * @returns the search
 */
export function searchOf(query: Record<string, QueryValue>): SearchState {
    const page = Number.parseInt(text(query.page), 10)
    return {
        kind: text(query.kind) === 'tags' ? 'tags' : 'repositories',
        name: text(query.name),
        category: text(query.category),
        language: text(query.language),
        platform: text(query.platform),
        user: text(query.user),
        page: Number.isInteger(page) && page > 0 ? page : 1,
    }
}

/**
 * The query of the address for a search; empty filters, the first page and repositories as the kind are left out,
 * so the plain directory has a plain address.
 *
 * @param search the search
 * @returns the query
 */
export function queryOf(search: SearchState): Record<string, string> {
    const query: Record<string, string> = {}
    if (search.kind === 'tags') query.kind = 'tags'
    if (search.name) query.name = search.name
    for (const filter of FILTERS[search.kind]) {
        if (search[filter]) query[filter] = search[filter]
    }
    if (search.page > 1) query.page = String(search.page)
    return query
}

/**
 * The parameters the API takes for a search; its pages are counted from 0.
 *
 * @param search the search
 * @returns the parameters
 */
export function apiParamsOf(search: SearchState): Record<string, string> {
    const params = queryOf({...search, page: 1})
    delete params.kind
    return {...params, page: String(search.page - 1), size: String(PAGE_SIZE)}
}

/**
 * The number of pages a search result spans.
 *
 * @param total the entries of all pages
 * @returns the pages, at least one
 */
export function pageCountOf(total: number): number {
    return Math.max(1, Math.ceil(total / PAGE_SIZE))
}

/**
 * The name a repository is shown with: its display name, or its identifier when it sets none.
 *
 * @param repository the repository
 * @param repository.name display name
 * @param repository.identifier identifier
 * @returns the name
 */
export function repositoryTitle(repository: {name?: string | null, identifier: string}): string {
    return repository.name?.trim() || repository.identifier
}

/**
 * The picture that stands for a tag: the image of a plain tag, or the first image of a card's gallery or its thumbnail.
 *
 * @param tag the tag
 * @returns the address of the picture, or null when the tag has none
 */
export function tagImage(tag: Pick<TagDetail, 'image' | 'images' | 'thumbnail'>): string | null {
    return tag.image ?? tag.images[0]?.url ?? tag.thumbnail ?? null
}

/**
 * Shortens a text for the description of a link preview, at a word where possible.
 *
 * @param text the text
 * @param max the most characters
 * @returns the shortened text
 */
export function previewText(text: string, max = 160): string {
    const flat = text.replace(/\s+/g, ' ').trim()
    if (flat.length <= max) return flat
    const cut = flat.slice(0, max - 1)
    const space = cut.lastIndexOf(' ')
    return `${(space > max / 2 ? cut.slice(0, space) : cut).trimEnd()}…`
}

/**
 * A repository identifier taken apart, as the backend reads it: `platform:user/repo`, with `//path` for a repository
 * in a directory of its Git repository.
 */
export interface IdentifierParts {
    platform: string
    user: string
    repo: string
    path: string | null
}

/**
 * Takes an identifier apart.
 *
 * @param identifier the identifier
 * @returns its parts, or null when it is not one
 */
export function identifierParts(identifier: string): IdentifierParts | null {
    const [identity = '', path = null] = identifier.split(/\/\/(.*)/s, 2)
    const match = /^([^:/]+)[:/]([^:/]+)[:/](.+)$/s.exec(identity)
    if (!match) return null
    const [, platform = '', user = '', repo = ''] = match
    return {platform: platform.toLowerCase(), user, repo, path: path?.replace(/^\//, '') || null}
}

/**
 * Puts an identifier together from the address of a repository page.
 *
 * @param parts the parts
 * @returns the identifier
 */
export function identifierOf(parts: IdentifierParts): string {
    const base = `${parts.platform.toLowerCase()}:${parts.user}/${parts.repo}`
    return parts.path ? `${base}//${parts.path}` : base
}

/**
 * The page of a repository. The repository's directory, if it has one, goes into the query, so the path of the page
 * keeps a fixed shape.
 *
 * @param identifier identifier of the repository
 * @returns the page
 */
export function repositoryRoute(identifier: string) {
    const parts = identifierParts(identifier)
    if (!parts) return {path: '/discover'}
    return {
        name: 'repositories-platform-user-repo',
        params: {platform: parts.platform, user: parts.user, repo: parts.repo},
        query: parts.path ? {path: parts.path} : {},
    }
}

/**
 * The editor for tags kept in git, opened on a tag as Krile shows it.
 *
 * @param identifier identifier of its repository
 * @param tagId      id of the tag within the repository
 * @returns the page
 */
export function editorRoute(identifier: string, tagId: string) {
    return {path: '/editor', query: {repository: identifier, tag: tagId}}
}

/**
 * The page of a tag.
 *
 * @param identifier identifier of its repository
 * @param tagId      id of the tag within the repository
 * @returns the page
 */
export function tagRoute(identifier: string, tagId: string) {
    const parts = identifierParts(identifier)
    if (!parts) return {path: '/discover'}
    return {
        name: 'repositories-platform-user-repo-tags-tag',
        params: {platform: parts.platform, user: parts.user, repo: parts.repo, tag: tagId},
        query: parts.path ? {path: parts.path} : {},
    }
}

/**
 * Removes the markdown of Discord messages from a text, for places that show it as plain text, such as link previews.
 *
 * @param text the markdown
 * @returns the text without its markup
 */
export function plainText(text: string): string {
    return text
        .replace(/```[^\n]*\n?([\s\S]*?)```/g, '$1')
        .replace(/!?\[([^\]]*)\]\([^)]*\)/g, '$1')
        .replace(/<a?:(\w+):\d+>/g, ':$1:')
        .replace(/^\s*(?:#{1,3}|-#|>{1,3})\s+/gm, '')
        .replace(/^\s*[-*]\s+/gm, '')
        .replace(/(\*\*|__|~~|\|\||\*|_|`)(.+?)\1/g, '$2')
        .replace(/[`*]/g, '')
}

/**
 * The status a public page fails with when its data does not load. An address the backend refuses or does not know
 * leads nowhere; anything else means the backend could not answer.
 *
 * @param status status of the backend's answer, if there was one
 * @returns the status of the page
 */
export function pageFailureStatus(status?: number): 404 | 502 {
    return status === 400 || status === 404 ? 404 : 502
}
