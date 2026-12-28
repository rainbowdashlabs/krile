/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {AxiosError, AxiosHeaders} from 'axios'
import {describe, expect, it} from 'vitest'
import type {GuildDetail, ImportLine} from '~/api/types'
import {channelsOf, cooldownMinutes, moved, readImportLines, refusalCodeOf, stepIndex, switchableGuilds} from './manage'

/**
 * A stream that hands out the given chunks one by one.
 *
 * @param chunks the text chunks
 * @returns the stream
 */
function streamOf(...chunks: string[]): ReadableStream<Uint8Array> {
    const encoder = new TextEncoder()
    return new ReadableStream({
        start(controller) {
            for (const chunk of chunks) controller.enqueue(encoder.encode(chunk))
            controller.close()
        },
    })
}

describe('server management helpers', () => {
    it('read JSON lines split across chunks, including a last line without a newline', async () => {
        const lines: ImportLine[] = []
        await readImportLines(streamOf('{"step":"RESOL', 'VING"}\n\n{"step":"CLONING"}\n{"error":{"code":"x"}}'), line => lines.push(line))

        expect(lines).toEqual([{step: 'RESOLVING'}, {step: 'CLONING'}, {error: {code: 'x'}}])
    })

    it('place each import step in order', () => {
        expect(stepIndex('RESOLVING')).toBe(0)
        expect(stepIndex('ADDED')).toBe(3)
    })

    it('move one entry of a list without changing the original', () => {
        const items = ['a', 'b', 'c']
        expect(moved(items, 0, 2)).toEqual(['b', 'c', 'a'])
        expect(moved(items, 2, 0)).toEqual(['c', 'a', 'b'])
        expect(items).toEqual(['a', 'b', 'c'])
    })

    it('count the minutes of a running cooldown, rounded up', () => {
        const now = Date.parse('2026-01-01T10:00:00Z')
        expect(cooldownMinutes('2026-01-01T10:04:30Z', now)).toBe(5)
        expect(cooldownMinutes('2026-01-01T09:59:00Z', now)).toBeNull()
        expect(cooldownMinutes(null, now)).toBeNull()
    })

    it('read the code of a refused request only', () => {
        const response = {status: 429, statusText: '', headers: {}, config: {headers: new AxiosHeaders()}, data: {code: 'update-cooldown'}}
        expect(refusalCodeOf(new AxiosError('refused', '429', undefined, undefined, response))).toBe('update-cooldown')
        expect(refusalCodeOf(new AxiosError('down', '502', undefined, undefined, {...response, data: ''}))).toBeNull()
        expect(refusalCodeOf(new Error('other'))).toBeNull()
    })

    it('offer only guilds with Krile to the switcher and only known channel kinds to the picker', () => {
        expect(switchableGuilds([
            {id: '1', name: 'A', iconUrl: null, krile: true, invite: null},
            {id: '2', name: 'B', iconUrl: null, krile: false, invite: 'https://discord.com/invite'},
        ])).toEqual([{id: '1', name: 'A', iconUrl: null}])

        const guild: GuildDetail = {id: '1', name: 'A', iconUrl: null, reportChannel: null, channels: [
            {id: '5', name: 'Info', kind: 'CATEGORY', parent: null},
            {id: '6', name: 'news', kind: 'NEWS', parent: '5'},
            {id: '7', name: 'odd', kind: 'STRANGE', parent: null},
        ]}
        expect(channelsOf(guild).map(channel => channel.id)).toEqual(['5', '6'])
    })
})

describe('refusal texts', () => {
    it('explain a known code with its own text and any other with the general one', async () => {
        const {refusalTextKey} = await import('./manage')
        expect(refusalTextKey('update-cooldown')).toBe('manage.refusal.updateCooldown')
        expect(refusalTextKey('internal')).toBe('manage.refusal.failed')
        expect(refusalTextKey(null)).toBe('manage.refusal.failed')
    })
})

describe('server counts', () => {
    it('pick a text for none, one and many servers', async () => {
        const {serverCountKey} = await import('./manage')
        expect(serverCountKey(0)).toBe('owner.guildsNone')
        expect(serverCountKey(1)).toBe('owner.guildsOne')
        expect(serverCountKey(4)).toBe('owner.guildsMany')
    })

    it('shows the server count in the delete confirmation', async () => {
        const {deleteConfirmText} = await import('./manage')
        const t = (key: string, values?: Record<string, unknown>) => `${key}${values ? JSON.stringify(values) : ''}`
        const n = (value: number) => `#${value}`
        expect(deleteConfirmText(t, n, {identifier: 'github:krile/docs', guilds: 0}))
            .toBe('owner.deleteConfirmUnused{"repository":"github:krile/docs"}')
        expect(deleteConfirmText(t, n, {identifier: 'github:krile/docs', guilds: 3}))
            .toBe('owner.deleteConfirmUsed{"repository":"github:krile/docs","servers":"owner.guildsMany{\\"count\\":\\"#3\\"}"}')
    })

    it('steps back from a page that came back empty', async () => {
        const {pageAfterChange} = await import('./manage')
        expect(pageAfterChange(2, 0)).toBe(1)
        expect(pageAfterChange(2, 1)).toBe(2)
        expect(pageAfterChange(1, 0)).toBe(1)
    })
})
