/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {type AxiosInstance, isAxiosError} from 'axios'
import {createClient} from '~/api/client'
import type {Me} from '~/api/types'
import {loginUrl} from '~/util/login'

/**
 * What loading the session found: a user, no session, or a backend that could not be reached.
 */
export type SessionState = 'user' | 'none' | 'unavailable'

/**
 * The login of the browser. The user is loaded from `/api/v1/auth/me` once; only a 401 means there is no session, so
 * a backend that fails does not send a logged-in user through the login again, and the next load tries once more.
 * Loads that overlap share one request. State is held per request with `useState` and loaded in the browser only.
 */
export function useSession() {
    const user = useState<Me | null>('useSession.user', () => null)
    const ready = useState<boolean>('useSession.ready', () => false)
    const pending = useState<Promise<SessionState> | null>('useSession.pending', () => null)

    function api(): AxiosInstance {
        return createClient(() => {
            user.value = null
        })
    }

    async function fetchUser(): Promise<SessionState> {
        try {
            user.value = (await api().get<Me>('/api/v1/auth/me')).data
            ready.value = true
            return 'user'
        } catch (error) {
            if (!isAxiosError(error) || error.response?.status !== 401) return 'unavailable'
            user.value = null
            ready.value = true
            return 'none'
        } finally {
            pending.value = null
        }
    }

    function load(): Promise<SessionState> {
        if (import.meta.server) return Promise.resolve('none')
        if (ready.value) return Promise.resolve(user.value ? 'user' : 'none')
        pending.value ??= fetchUser()
        return pending.value
    }

    function login(next: string): void {
        window.location.assign(loginUrl(next))
    }

    async function logout(): Promise<void> {
        await api().post('/api/v1/auth/logout').catch(() => undefined)
        user.value = null
        await navigateTo('/')
    }

    return {user: readonly(user), ready: readonly(ready), api, load, login, logout}
}
