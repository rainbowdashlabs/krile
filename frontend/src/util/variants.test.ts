/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {describe, expect, it} from 'vitest'
import {variantNames} from './variants'

describe('variantNames', () => {
    it('lists the variants in their order', () => {
        expect(variantNames('Intro\n<variant name="Windows">\nA\n</variant>\n<variant name=" Linux ">\nB\n</variant>'))
            .toEqual(['Windows', 'Linux'])
    })

    it('leaves out markers in code blocks, blank names and names given twice', () => {
        expect(variantNames('```md\n<variant name="Shown">\n```\n<variant name="">\n<variant name="A">\n<variant name="a">'))
            .toEqual(['A'])
    })
})
