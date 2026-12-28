/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {describe, expect, it} from 'vitest'
import de from './de'
import en from './en'

const HTML = /<\/?[\w\s="/.':;#-]+>/

function texts(messages: unknown, path = ''): [string, string][] {
    if (typeof messages === 'string') return [[path, messages]]
    if (messages === null || typeof messages !== 'object') return []
    return Object.entries(messages).flatMap(([key, value]) => texts(value, path ? `${path}.${key}` : key))
}

describe.each([['de', de], ['en', en]])('the %s texts', (_, messages) => {
    it('hold nothing vue-i18n reads as HTML, which would drop the whole language', () => {
        expect(texts(messages).filter(([, text]) => HTML.test(text)).map(([path]) => path)).toEqual([])
    })
})
