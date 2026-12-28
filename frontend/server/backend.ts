/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {getRequestHeader, getRequestIP, type H3Event, proxyRequest} from 'h3'

/**
 * Whether a request belongs to the backend.
 *
 * @param path the path of the request
 * @returns true for every path below `/api/`
 */
export function isBackendPath(path: string): boolean {
    return path.startsWith('/api/')
}

/**
 * Hands a request to the backend. A redirect is passed to the browser instead of followed, because the Discord login
 * has to reach the browser; cookies pass both ways. The address the request came from is appended to
 * `X-Forwarded-For`, so the backend sees the chain of addresses the request passed.
 *
 * @param event      the request
 * @param backendUrl the address of the backend
 * @returns the response of the backend
 */
export function proxyToBackend(event: H3Event, backendUrl: string) {
    const forwardedFor = [getRequestHeader(event, 'x-forwarded-for'), getRequestIP(event)]
        .filter(address => address)
        .join(', ')
    return proxyRequest(event, `${backendUrl}${event.path}`, {
        fetchOptions: {redirect: 'manual'},
        headers: forwardedFor ? {'x-forwarded-for': forwardedFor} : {},
    })
}
