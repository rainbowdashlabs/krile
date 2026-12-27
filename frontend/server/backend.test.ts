/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {createServer, type IncomingMessage, type Server} from 'node:http'
import type {AddressInfo} from 'node:net'
import {createApp, defineEventHandler, toNodeListener} from 'h3'
import {afterEach, beforeEach, describe, expect, it} from 'vitest'
import {isBackendPath, proxyToBackend} from './backend'

function listen(server: Server): Promise<string> {
    return new Promise(resolve => server.listen(0, '127.0.0.1', () => {
        resolve(`http://127.0.0.1:${(server.address() as AddressInfo).port}`)
    }))
}

describe('proxyToBackend', () => {
    let backend: Server
    let proxy: Server
    let proxyUrl: string
    let received: IncomingMessage | null

    beforeEach(async () => {
        received = null
        backend = createServer((request, response) => {
            received = request
            response.writeHead(302, {
                'Location': 'https://discord.com/oauth2/authorize?client_id=1',
                'Set-Cookie': 'oauth_state=abc; Path=/; HttpOnly',
            })
            response.end()
        })
        const backendUrl = await listen(backend)
        const app = createApp().use(defineEventHandler(event => proxyToBackend(event, backendUrl)))
        proxy = createServer(toNodeListener(app))
        proxyUrl = await listen(proxy)
    })

    afterEach(() => {
        backend.close()
        proxy.close()
    })

    it('passes a redirect and its cookie to the browser', async () => {
        const response = await fetch(`${proxyUrl}/api/v1/auth/discord/start?state=%2F`, {redirect: 'manual'})

        expect(response.status).toBe(302)
        expect(response.headers.get('location')).toBe('https://discord.com/oauth2/authorize?client_id=1')
        expect(response.headers.get('set-cookie')).toContain('oauth_state=abc')
        expect(received?.url).toBe('/api/v1/auth/discord/start?state=%2F')
    })

    it('appends the address of the caller to the forwarded chain', async () => {
        await fetch(`${proxyUrl}/api/v1/auth/me`, {redirect: 'manual', headers: {'X-Forwarded-For': '203.0.113.7'}})

        expect(received?.headers['x-forwarded-for']).toBe('203.0.113.7, 127.0.0.1')
    })
})

describe('isBackendPath', () => {
    it.each(['/api/v1/theme', '/api/v1/auth/me'])('hands %s to the backend', path => {
        expect(isBackendPath(path)).toBe(true)
    })

    it.each(['/', '/api', '/apis', '/manage'])('leaves %s to the pages', path => {
        expect(isBackendPath(path)).toBe(false)
    })
})
