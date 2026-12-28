/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import axios, {type AxiosError, type AxiosInstance} from 'axios'

/**
 * Header every request of the web interface carries. The backend requires it for requests that change something with
 * a session, which a page on another site cannot send with the cookie.
 */
export const CLIENT_HEADER = {'X-Krile-Client': 'web'}

/**
 * Creates the client the browser reaches the backend with. The session travels in an httpOnly cookie, so the client
 * holds no token; a 401 response goes to `onUnauthorized`.
 *
 * @param onUnauthorized called when the backend refuses the session
 * @returns the client
 */
export function createClient(onUnauthorized: (error: AxiosError) => void): AxiosInstance {
    const client = axios.create({baseURL: '/', headers: CLIENT_HEADER})
    client.interceptors.response.use(
        response => response,
        (error: AxiosError) => {
            if (error.response?.status === 401) onUnauthorized(error)
            return Promise.reject(error)
        },
    )
    return client
}
