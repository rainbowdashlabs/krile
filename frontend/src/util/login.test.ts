/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {describe, expect, it} from 'vitest'
import {areaOf, loginUrl, mayEnter} from './login'

describe('loginUrl', () => {
    it('returns to the page the login started on', () => {
        expect(loginUrl('/manage/123?tab=tags')).toBe('/api/v1/auth/discord/start?state=%2Fmanage%2F123%3Ftab%3Dtags')
    })

    it('drops the marker of a failed login from the return path', () => {
        expect(loginUrl('/?login=failed')).toBe('/api/v1/auth/discord/start?state=%2F')
        expect(loginUrl('/manage?tab=tags&login=failed#top')).toBe('/api/v1/auth/discord/start?state=%2Fmanage%3Ftab%3Dtags%23top')
    })

    it.each(['https://evil.example.com', '//evil.example.com', '/\\evil.example.com', '/.//evil.example.com', ''])(
        'returns %j to the start page',
        next => expect(loginUrl(next)).toBe('/api/v1/auth/discord/start?state=%2F'),
    )
})

describe('areaOf', () => {
    it.each([
        ['/manage', 'manage'],
        ['/manage/123', 'manage'],
        ['/owner', 'owner'],
        ['/admin/sessions', 'admin'],
    ])('places %s in %s', (path, area) => expect(areaOf(path)).toBe(area))

    it.each(['/', '/discover', '/managed', '/administration'])('leaves %s public', path => expect(areaOf(path)).toBeNull())
})

describe('mayEnter', () => {
    const user = {botOwner: false}
    const owner = {botOwner: true}

    it('lets every logged-in user manage their servers and repositories', () => {
        expect(mayEnter('manage', user)).toBe(true)
        expect(mayEnter('owner', user)).toBe(true)
    })

    it('keeps the instance to its owners', () => {
        expect(mayEnter('admin', user)).toBe(false)
        expect(mayEnter('admin', owner)).toBe(true)
    })

    it('keeps visitors out', () => {
        expect(mayEnter('manage', null)).toBe(false)
    })
})
