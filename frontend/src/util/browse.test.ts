/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {describe, expect, it} from 'vitest'
import {
    apiParamsOf,
    identifierOf,
    identifierParts,
    pageCountOf,
    pageFailureStatus,
    plainText,
    previewText,
    queryOf,
    repositoryRoute,
    repositoryTitle,
    searchOf,
    tagImage,
    tagRoute,
} from './browse'

describe('searchOf', () => {
    it('reads the filters of the address', () => {
        expect(searchOf({kind: 'tags', name: ' install ', category: 'guide', page: '3'})).toEqual({
            kind: 'tags',
            name: 'install',
            category: 'guide',
            language: '',
            platform: '',
            user: '',
            page: 3,
        })
    })

    it.each([['0'], ['-2'], ['first'], [undefined]])('starts on the first page for %s', page => {
        expect(searchOf({page}).page).toBe(1)
    })

    it('searches repositories unless the address asks for tags', () => {
        expect(searchOf({kind: 'users'}).kind).toBe('repositories')
        expect(searchOf({kind: ['tags', 'repositories']}).kind).toBe('tags')
    })
})

describe('queryOf', () => {
    it('leaves defaults out of the address', () => {
        expect(queryOf(searchOf({}))).toEqual({})
    })

    it('keeps only the filters of the kind', () => {
        expect(queryOf(searchOf({kind: 'tags', name: 'faq', platform: 'github', language: 'English', page: '2'})))
            .toEqual({kind: 'tags', name: 'faq', language: 'English', page: '2'})
    })
})

describe('apiParamsOf', () => {
    it('counts pages from 0 and asks for one page', () => {
        expect(apiParamsOf(searchOf({name: 'docs', user: 'krile', page: '2'})))
            .toEqual({name: 'docs', user: 'krile', page: '1', size: '20'})
    })
})

describe('pageCountOf', () => {
    it.each([[0, 1], [20, 1], [21, 2], [100, 5]])('spans %i entries over %i pages', (total, pages) => {
        expect(pageCountOf(total)).toBe(pages)
    })
})

describe('repositoryTitle', () => {
    it('falls back to the identifier', () => {
        expect(repositoryTitle({name: 'Docs', identifier: 'github:krile/docs'})).toBe('Docs')
        expect(repositoryTitle({name: ' ', identifier: 'github:krile/docs'})).toBe('github:krile/docs')
        expect(repositoryTitle({name: null, identifier: 'github:krile/docs'})).toBe('github:krile/docs')
    })
})

describe('previewText', () => {
    it('keeps short texts and flattens whitespace', () => {
        expect(previewText('Line one\n\nline   two')).toBe('Line one line two')
    })

    it('cuts long texts at a word', () => {
        expect(previewText('alpha beta gamma delta', 12)).toBe('alpha beta…')
    })
})

describe('identifiers', () => {
    it.each([
        ['github:krile/docs', {platform: 'github', user: 'krile', repo: 'docs', path: null}],
        ['GitHub:krile/docs//tags/en', {platform: 'github', user: 'krile', repo: 'docs', path: 'tags/en'}],
        ['gitlab:group/sub/repo', {platform: 'gitlab', user: 'group', repo: 'sub/repo', path: null}],
    ])('takes %s apart and back', (identifier, parts) => {
        expect(identifierParts(identifier)).toEqual(parts)
        expect(identifierOf(parts)).toBe(identifier.replace('GitHub', 'github'))
    })

    it('refuses what is not an identifier', () => {
        expect(identifierParts('nonsense')).toBeNull()
    })

    it('puts the directory of a repository into the query', () => {
        expect(repositoryRoute('github:krile/docs//tags')).toEqual({
            name: 'repositories-platform-user-repo',
            params: {platform: 'github', user: 'krile', repo: 'docs'},
            query: {path: 'tags'},
        })
        expect(tagRoute('github:krile/docs', 'docs/faq')).toMatchObject({params: {tag: 'docs/faq'}})
    })
})

describe('plainText', () => {
    it('removes markdown', () => {
        expect(plainText('# Install\nRun **krile** with `npm`.\n> [Docs](https://example.com) ~~old~~ ||secret||'))
            .toBe('Install\nRun krile with npm.\nDocs old secret')
    })
})

describe('pageFailureStatus', () => {
    it.each([[400, 404], [404, 404], [500, 502], [undefined, 502]])('maps %s to %i', (status, page) => {
        expect(pageFailureStatus(status)).toBe(page)
    })
})

describe('tagImage', () => {
    it('takes the image, then the first of the gallery, then the thumbnail', () => {
        const one = {url: 'https://example.com/one.png', description: null}
        expect(tagImage({image: 'https://example.com/plain.png', images: [], thumbnail: null})).toBe('https://example.com/plain.png')
        expect(tagImage({image: null, images: [one], thumbnail: 'https://example.com/logo.png'})).toBe(one.url)
        expect(tagImage({image: null, images: [], thumbnail: 'https://example.com/logo.png'})).toBe('https://example.com/logo.png')
        expect(tagImage({image: null, images: [], thumbnail: null})).toBeNull()
    })
})
