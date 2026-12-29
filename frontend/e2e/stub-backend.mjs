/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {createServer} from 'node:http'
import process from 'node:process'

/**
 * A stand-in for the Krile backend while the smoke tests run. It serves the public pages' data, which the web
 * interface loads on the server where the browser's request stubs do not reach, and refuses everything else as a
 * backend without a session would.
 */

const repository = {
    id: 7,
    identifier: 'github:krile/docs',
    name: 'Krile docs',
    description: 'Tags about Krile itself.',
    language: 'English',
    categories: ['guide'],
    tags: 2,
    views: 1234,
    updated: '2026-12-01T10:00:00Z',
}
const unlisted = {...repository, id: 8, identifier: 'github:krile/secret', name: null, description: null, categories: []}

const tagEntry = {
    id: 11,
    tagId: 'install',
    tag: 'Install',
    repositoryId: 7,
    identifier: repository.identifier,
    repositoryName: repository.name,
    aliases: ['setup'],
    categories: ['guide'],
    views: 40,
}
const embedEntry = {...tagEntry, id: 12, tagId: 'welcome', tag: 'Welcome', aliases: [], views: 2}
const cardEntry = {...tagEntry, id: 14, tagId: 'card', tag: 'Card', aliases: [], views: 1}

const tags = {
    install: {
        ...tagEntry,
        listed: true,
        proposable: false,
        type: 'TEXT',
        pages: ['Run **krile** to install.', 'Then add a repository.'],
        image: null,
        images: [],
        thumbnail: null,
        layout: null,
        accent: null,
        steps: false,
        defaultVariant: null,
        variants: [],
        cards: {cards: [], variants: [], firstVariant: 0},
        authors: ['Nora'],
        related: [{tagId: 'welcome', tag: 'Welcome'}],
        link: 'https://github.com/krile/docs/blob/main/install.md',
    },
    welcome: {
        ...embedEntry,
        listed: true,
        proposable: false,
        type: 'EMBED',
        pages: [JSON.stringify({content: 'Hello', embeds: [{title: 'Welcome aboard', description: 'Glad you are here.'}]})],
        image: null,
        images: [],
        thumbnail: null,
        layout: null,
        accent: null,
        steps: false,
        defaultVariant: null,
        variants: [],
        cards: {cards: [], variants: [], firstVariant: 0},
        authors: [],
        related: [],
        link: 'https://github.com/krile/docs/blob/main/welcome.md',
    },
    card: {
        ...cardEntry,
        listed: false,
        proposable: false,
        type: 'COMPONENTS',
        pages: [JSON.stringify([{type: 17, components: [{type: 10, content: '## Getting started'}, {type: 1, components: [{type: 2, style: 5, label: 'Read the docs', url: 'https://docs.example'}]}]}])],
        image: null,
        images: [],
        thumbnail: null,
        layout: null,
        accent: null,
        steps: false,
        defaultVariant: null,
        variants: [],
        cards: {cards: [], variants: [], firstVariant: 0},
        authors: [],
        related: [],
        link: 'https://github.com/krile/docs/blob/main/card.md',
    },
}

const secretEntry = {...tagEntry, id: 13, tagId: 'hidden', tag: 'Hidden', identifier: unlisted.identifier, repositoryName: null}
const secretTag = {...tags.install, ...secretEntry, listed: false, related: []}

const onKrile = {...repository, id: 9, identifier: 'krile:krile/handbook', name: 'Handbook', tags: 1}
const onKrileEntry = {...tagEntry, id: 14, identifier: onKrile.identifier, repositoryId: 9, repositoryName: onKrile.name}
const onKrileTag = {...tags.install, ...onKrileEntry, proposable: true, related: [], link: 'https://krile.example/repositories/krile/krile/handbook/tags/install'}

function detail(entry, listed) {
    return {
        repository: entry,
        platform: 'github',
        link: `https://github.com/${entry.identifier.split(':')[1]}`,
        listed,
        proposable: entry.identifier.startsWith('krile:'),
        owners: [{id: '42', name: 'Nora', avatarUrl: 'https://cdn.example.com/avatar.png'}],
        invite: listed ? 'https://discord.gg/krile' : null,
    }
}

function page(entries, params) {
    return {entries, page: Number(params.get('page') ?? 0), size: Number(params.get('size') ?? 20), total: entries.length}
}

function route(url) {
    const params = url.searchParams
    const path = url.pathname
    if (path === '/api/v1/links') return [200, {docs: null, invite: 'https://discord.com/oauth2/authorize?client_id=1', support: null, privacy: null, tos: null}]
    if (path === '/api/v1/featured') return [200, {popular: [repository], random: [repository]}]
    if (path === '/api/v1/repositories') {
        const name = params.get('name')?.toLowerCase()
        return [200, page(name && !repository.name.toLowerCase().includes(name) ? [] : [repository], params)]
    }
    const identifier = params.get('identifier')
    if (path === '/api/v1/repository') {
        if (identifier === repository.identifier) return [200, detail(repository, true)]
        if (identifier === unlisted.identifier) return [200, detail(unlisted, false)]
        if (identifier === onKrile.identifier) return [200, detail(onKrile, true)]
        if (identifier === 'github:krile/broken') return [500, {code: 'internal'}]
        return [404, {code: 'not-found'}]
    }
    if (path === '/api/v1/repository/tags') {
        if (identifier === unlisted.identifier) return [200, [secretEntry]]
        if (identifier === onKrile.identifier) return [200, [onKrileEntry]]
        const search = params.get('search')?.toLowerCase()
        return [200, [tagEntry, embedEntry].filter(tag => !search || tag.tag.toLowerCase().includes(search))]
    }
    if (path === '/api/v1/repository/tag') {
        if (identifier === unlisted.identifier && params.get('tag') === 'hidden') return [200, secretTag]
        if (identifier === onKrile.identifier) return params.get('tag') === 'install' ? [200, onKrileTag] : [404, {code: 'not-found'}]
        const tag = identifier === repository.identifier ? tags[params.get('tag') ?? ''] : undefined
        return tag ? [200, tag] : [404, {code: 'not-found'}]
    }
    if (path === '/api/v1/tags') return [200, page([tagEntry, embedEntry], params)]
    if (path.startsWith('/api/v1/suggestions/')) return [200, path.endsWith('language') ? ['English'] : ['guide']]
    if (path === '/api/v1/auth/me') return [401, {code: 'unauthorized'}]
    return [404, {code: 'not-found'}]
}

createServer((request, response) => {
    const [status, body] = route(new URL(request.url ?? '/', 'http://localhost'))
    response.writeHead(status, {'content-type': 'application/json'})
    response.end(JSON.stringify(body))
}).listen(Number(process.env.STUB_PORT ?? 3124), '127.0.0.1')
