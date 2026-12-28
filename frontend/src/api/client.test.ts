/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import type {AxiosAdapter} from 'axios'
import {describe, expect, it, vi} from 'vitest'
import {createClient} from './client'

function answering(status: number): AxiosAdapter {
    return async config => {
        const response = {data: {}, status, statusText: '', headers: {}, config}
        if (status >= 400) {
            throw Object.assign(new Error(String(status)), {isAxiosError: true, response, config})
        }
        return response
    }
}

describe('createClient', () => {
    it('sends the client header with every request', async () => {
        const client = createClient(() => undefined)
        let sent: unknown
        client.defaults.adapter = async config => {
            sent = config.headers['X-Krile-Client']
            return answering(204)(config)
        }

        await client.post('/api/v1/auth/logout')

        expect(sent).toBe('web')
    })

    it('reports a refused session', async () => {
        const unauthorized = vi.fn()
        const client = createClient(unauthorized)
        client.defaults.adapter = answering(401)

        await expect(client.get('/api/v1/auth/me')).rejects.toThrow()

        expect(unauthorized).toHaveBeenCalledOnce()
    })

    it('leaves other failures to the caller', async () => {
        const unauthorized = vi.fn()
        const client = createClient(unauthorized)
        client.defaults.adapter = answering(404)

        await expect(client.get('/api/v1/missing')).rejects.toThrow()

        expect(unauthorized).not.toHaveBeenCalled()
    })
})
