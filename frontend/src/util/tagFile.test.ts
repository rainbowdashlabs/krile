/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {describe, expect, it} from 'vitest'
import type {TagDetail} from '~/api/types'
import {newTag} from './krile'
import {fileErrors, tagFile, tagInputOf} from './tagFile'

const DETAIL: TagDetail = {
    tagId: 'install', tag: 'Install: "quick"', identifier: 'github:krile/docs', repositoryName: 'Docs', listed: true,
    proposable: false, type: 'TEXT', pages: ['One', 'Two'], image: 'https://cdn.example/a.png', images: [], thumbnail: null,
    aliases: ['setup'],
    categories: ['start'], authors: ['Nora'], related: [{tagId: 'faq', tag: 'FAQ'}], views: 3, link: 'https://example',
    layout: null, accent: null, steps: false, defaultVariant: null, variants: [], cards: {cards: [], variants: [], firstVariant: 0},
}

describe('tagFile', () => {
    it('writes the meta in the order of the export, quoted, then the content', () => {
        expect(tagFile(tagInputOf(DETAIL))).toBe([
            '---',
            'id: "install"',
            'tag: "Install: \\"quick\\""',
            'alias: ["setup"]',
            'category: ["start"]',
            'image: "https://cdn.example/a.png"',
            'type: "TEXT"',
            'enhanceMarkdown: false',
            'related: ["faq"]',
            '---',
            'One',
            '<new_page>Two',
            '',
        ].join('\n'))
    })

    it('leaves out what is empty or the default', () => {
        expect(tagFile({...newTag(), type: 'EMBED', content: '{"embeds": []}'}))
            .toBe('---\ntype: "EMBED"\n---\n{"embeds": []}\n')
    })
})

/**
 * Splits text into pages the way Krile's import does: at each page marker, dropping empty pieces at the end as Java's
 * {@code String.split} does, then line by line as {@code String.lines()} reads it, which drops a final line break.
 */
function importedPages(content: string): string[] {
    const pieces = content.split('<new_page>')
    while (pieces.length > 1 && pieces.at(-1) === '') pieces.pop()
    return pieces.map(page => {
        const lines = page.split('\n')
        if (lines.at(-1) === '') lines.pop()
        return lines.join('\n')
    })
}

describe('tagInputOf', () => {
    it('joins the pages of a text tag so the import splits them as they were', () => {
        const pages = ['First', '\nSecond starts with a line break', 'Third ends with one\n\n', 'Last']

        expect(importedPages(tagInputOf({...DETAIL, pages}).content)).toEqual(pages)
    })

    it('keeps the JSON of an embed or components tag and drops the image', () => {
        const input = tagInputOf({...DETAIL, type: 'COMPONENTS', pages: ['[{"type": 10, "content": "Hi"}]']})

        expect(input).toMatchObject({type: 'COMPONENTS', content: '[{"type": 10, "content": "Hi"}]', image: null, enhanceMarkdown: true})
    })
})

describe('fileErrors', () => {
    it('marks a line of only --- in a text tag and too many related tags', () => {
        expect(fileErrors({...newTag(), content: 'Above\n---\nBelow'})).toEqual({content: 'meta-line'})
        expect(fileErrors({...newTag(), content: 'A --- inline\n----'})).toEqual({})
        expect(fileErrors({...newTag(), type: 'EMBED', content: '{}'})).toEqual({})
        expect(fileErrors({...newTag(), related: Array.from({length: 26}, (_, index) => `tag${index}`)}))
            .toEqual({related: 'too-many'})
    })
})

describe('cards in the tag file', () => {
    const CARD: TagDetail = {
        ...DETAIL, image: null, layout: 'CARD', accent: '#7f5af0', steps: false, defaultVariant: 'Linux',
        images: [{url: 'https://cdn.example/one.png', description: null}, {url: 'https://cdn.example/two.png', description: 'Two'}],
        thumbnail: 'https://cdn.example/logo.png', pages: ['Pick yours.'],
        variants: [{name: 'Windows', content: 'Run the installer.'}, {name: 'Linux', content: 'Run the script.'}],
    }

    it('writes the card keys after the related tags, in the order of the export', () => {
        const meta = tagFile(tagInputOf(CARD)).split('---')[1]
        expect(meta).toContain([
            'related: ["faq"]',
            'layout: "card"',
            'accent: "#7f5af0"',
            'images: ["https://cdn.example/one.png",{"url":"https://cdn.example/two.png","description":"Two"}]',
            'thumbnail: "https://cdn.example/logo.png"',
            'default: "Linux"',
        ].join('\n'))
    })

    it('gives a tag with variants its introduction and markers back', () => {
        expect(tagInputOf(CARD).content).toBe([
            'Pick yours.',
            '<variant name="Windows">', 'Run the installer.', '</variant>',
            '<variant name="Linux">', 'Run the script.', '</variant>',
        ].join('\n'))
    })

    it('writes steps of a tutorial', () => {
        expect(tagFile(tagInputOf({...DETAIL, layout: 'CARD', steps: true}))).toContain('steps: true')
    })
})
