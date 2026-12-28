/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {describe, expect, it} from 'vitest'
import {convertContent} from './tagContent'

describe('convertContent', () => {
    it('turns text into an embed description and its pages into separated text displays', () => {
        expect(convertContent('TEXT', 'EMBED', 'Install it.')).toEqual({
            content: JSON.stringify({embeds: [{description: 'Install it.'}]}),
            image: null,
            complete: true,
        })
        expect(JSON.parse(convertContent('TEXT', 'COMPONENTS', 'One<new_page>Two').content)).toEqual([
            {type: 10, content: 'One'},
            {type: 14, divider: true, spacing: 1},
            {type: 10, content: 'Two'},
        ])
    })

    it('turns an embed into a container and keeps title, text, fields, colour and image', () => {
        const embed = JSON.stringify({embeds: [{
            title: 'Install', description: 'Run it.', color: 255,
            fields: [{name: 'Java', value: '25'}], image: {url: 'https://cdn.example/a.png'},
        }]})

        const converted = convertContent('EMBED', 'COMPONENTS', embed)

        expect(converted.complete).toBe(true)
        expect(JSON.parse(converted.content)).toEqual([{
            type: 17,
            accent_color: 255,
            components: [
                {type: 10, content: '## Install\nRun it.\n\n**Java**\n25'},
                {type: 12, items: [{media: {url: 'https://cdn.example/a.png'}}]},
            ],
        }])
    })

    it('reports what has no place in the other type', () => {
        expect(convertContent('EMBED', 'TEXT', JSON.stringify({embeds: [{description: 'Hi', footer: {text: 'f'}}]})))
            .toEqual({content: 'Hi', image: null, complete: false})
        expect(convertContent('EMBED', 'TEXT', JSON.stringify({embeds: [{description: 'Hi', color: 1}]})).complete)
            .toBe(false)
        const withButton = JSON.stringify([
            {type: 10, content: 'Hi'},
            {type: 1, components: [{type: 2, style: 5, label: 'Docs', url: 'https://docs.example'}]},
        ])
        expect(convertContent('COMPONENTS', 'TEXT', withButton)).toEqual({content: 'Hi', image: null, complete: false})
    })

    it('turns text displays back into text and embeds without losing anything', () => {
        const texts = JSON.stringify([{type: 10, content: 'One'}, {type: 14}, {type: 10, content: 'Two'}])

        expect(convertContent('COMPONENTS', 'TEXT', texts)).toEqual({content: 'One\n<new_page>\nTwo', image: null, complete: true})
        expect(JSON.parse(convertContent('COMPONENTS', 'EMBED', texts).content))
            .toEqual({embeds: [{description: 'One'}, {description: 'Two'}]})
    })

    it('counts every piece components can not keep elsewhere as lost', () => {
        const lost = [
            [{type: 9, components: [{type: 10, content: 'Hi'}], accessory: {type: 11, media: {url: 'https://cdn.example/t.png'}}}],
            [{type: 12, items: [{media: {url: 'https://cdn.example/a.png'}}, {media: {url: 'https://cdn.example/b.png'}}]}],
            [{type: 12, items: [{media: {url: 'https://cdn.example/a.png'}, description: 'A'}]}],
            [{type: 17, spoiler: true, components: [{type: 10, content: 'Hi'}]}],
            [{type: 17, components: [
                {type: 12, items: [{media: {url: 'https://cdn.example/a.png'}}]},
                {type: 12, items: [{media: {url: 'https://cdn.example/b.png'}}]},
            ]}],
        ]

        for (const components of lost) {
            expect(convertContent('COMPONENTS', 'EMBED', JSON.stringify(components)).complete).toBe(false)
        }
        expect(convertContent('COMPONENTS', 'TEXT', 'not json')).toEqual({content: '', image: null, complete: false})
    })

    it('counts inline fields and more than one image going to text as lost', () => {
        const inline = JSON.stringify({embeds: [{fields: [{name: 'A', value: 'B', inline: true}]}]})
        const images = JSON.stringify({embeds: [
            {description: 'One', image: {url: 'https://cdn.example/a.png'}},
            {description: 'Two', image: {url: 'https://cdn.example/b.png'}},
        ]})

        expect(convertContent('EMBED', 'COMPONENTS', inline).complete).toBe(false)
        expect(convertContent('EMBED', 'TEXT', images)).toEqual({
            content: 'One\n<new_page>\nTwo', image: 'https://cdn.example/a.png', complete: false,
        })
    })

    it('keeps text displays without a separator between them on one page', () => {
        const texts = JSON.stringify([{type: 10, content: 'One'}, {type: 10, content: 'Two'}, {type: 14}, {type: 10, content: 'Three'}])

        expect(convertContent('COMPONENTS', 'TEXT', texts))
            .toEqual({content: 'One\n\nTwo\n<new_page>\nThree', image: null, complete: true})
    })

    it('carries the image of a text tag over and back', () => {
        const embed = convertContent('TEXT', 'EMBED', 'Look', 'https://cdn.example/a.png')

        expect(JSON.parse(embed.content)).toEqual({embeds: [{description: 'Look', image: {url: 'https://cdn.example/a.png'}}]})
        expect(convertContent('EMBED', 'TEXT', embed.content))
            .toEqual({content: 'Look', image: 'https://cdn.example/a.png', complete: true})
    })

    it('converts nothing from content that can not be read, and empty content freely', () => {
        expect(convertContent('EMBED', 'TEXT', 'not json')).toEqual({content: '', image: null, complete: false})
        expect(convertContent('COMPONENTS', 'EMBED', '  ')).toEqual({content: '', image: null, complete: true})
        expect(convertContent('TEXT', 'TEXT', 'Same')).toEqual({content: 'Same', image: null, complete: true})
    })
})
