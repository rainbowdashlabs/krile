/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {areaOf, loginUrl, mayEnter} from '~/util/login'

/**
 * Keeps the areas behind a login closed: a visitor without a session goes to the Discord login and returns to the
 * page afterwards; a logged-in user without access to the area goes to the start page. When the backend cannot be
 * reached, the page shows an error instead of starting a login.
 */
export default defineNuxtRouteMiddleware(async to => {
    if (import.meta.server) return
    const area = areaOf(to.path)
    if (!area) return
    const {user, load} = useSession()
    const state = await load()
    if (state === 'unavailable') {
        return abortNavigation(createError({statusCode: 503, statusMessage: useNuxtApp().$i18n.t('error.unavailable')}))
    }
    if (state === 'none') return navigateTo(loginUrl(to.fullPath), {external: true})
    if (!mayEnter(area, user.value)) return navigateTo('/')
})
