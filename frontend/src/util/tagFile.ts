/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import type {KrileTagInput, TagDetail} from '~/api/types'
import {type FieldErrors, newTag} from './krile'

const PAGE_BREAK = '\n<new_page>'
const MAX_RELATED = 25
const META_LINE = /^---$/m

/**
 * The markdown file of a tag as a git repository holds it: its meta between two lines of `---`, then its content,
 * with the keys in the order Krile's export writes them. Every value is written as JSON, which YAML reads as it is,
 * so names and aliases with any characters stay intact. An empty id or name is left out, so the import takes the file
 * name.
 *
 * @param tag the tag
 */
export function tagFile(tag: KrileTagInput): string {
    const meta: [string, unknown][] = []
    if (tag.id.trim()) meta.push(['id', tag.id])
    if (tag.name.trim()) meta.push(['tag', tag.name])
    if (tag.aliases.length) meta.push(['alias', tag.aliases])
    if (tag.categories.length) meta.push(['category', tag.categories])
    if (tag.image) meta.push(['image', tag.image])
    meta.push(['type', tag.type])
    if (tag.enhanceMarkdown === false) meta.push(['enhanceMarkdown', false])
    if (tag.related.length) meta.push(['related', tag.related])
    const lines = meta.map(([key, value]) => `${key}: ${JSON.stringify(value)}`)
    return `---\n${lines.join('\n')}\n---\n${tag.content}\n`
}

/**
 * A tag Krile shows, as the editor edits it. Krile keeps the pages of a text tag after enhancing its markdown and
 * splitting it, not the file they came from, so the pages are joined again and markdown is not enhanced a second
 * time: the tag then shows exactly as before. The import keeps the line break after a page marker and drops the one
 * before it, so the marker ends the previous line and the next page starts as it was stored. Embed and components
 * tags keep their JSON as it is.
 *
 * @param tag the tag as the repository's tag page shows it
 */
export function tagInputOf(tag: TagDetail): KrileTagInput {
    return {
        ...newTag(),
        id: tag.tagId,
        name: tag.tag,
        aliases: [...tag.aliases],
        categories: [...tag.categories],
        related: tag.related.map(related => related.tagId),
        type: tag.type,
        image: tag.type === 'TEXT' ? tag.image ?? null : null,
        enhanceMarkdown: tag.type === 'TEXT' ? false : true,
        content: tag.type === 'TEXT' ? tag.pages.join(PAGE_BREAK) : tag.pages[0] ?? '',
    }
}

/**
 * The rules of the git import a tag file breaks that only the file shows: a text tag with a line of only `---` ends
 * its meta there and loses the rest, and the import refuses a tag with more related tags than it takes. A repository
 * on Krile checks these when it saves; a file written for git is checked here.
 *
 * @param tag the tag
 * @returns the broken rule of each field
 */
export function fileErrors(tag: KrileTagInput): FieldErrors {
    const errors: Record<string, string> = {}
    if (tag.type === 'TEXT' && META_LINE.test(tag.content)) errors.content = 'meta-line'
    if (tag.related.length > MAX_RELATED) errors.related = 'too-many'
    return errors
}
