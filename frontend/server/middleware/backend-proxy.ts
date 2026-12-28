/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {defineEventHandler} from 'h3'
import {useRuntimeConfig} from '#imports'
import {isBackendPath, proxyToBackend} from '../backend'

/**
 * Hands every `/api` request to the backend at the address of the runtime config (`NUXT_BACKEND_URL`), so the session
 * cookie stays on this origin and the backend is never exposed. Every other request carries on to the pages.
 */
export default defineEventHandler(event => {
    if (!isBackendPath(event.path)) return
    return proxyToBackend(event, useRuntimeConfig(event).backendUrl)
})
