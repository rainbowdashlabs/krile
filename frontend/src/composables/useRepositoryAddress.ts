/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {identifierOf} from '~/util/browse'

/**
 * The identifier of the repository whose page is open, from the path of the page and its `path` query for a
 * repository in a directory.
 *
 * @returns the identifier, following the page
 */
export function useRepositoryAddress() {
    const route = useRoute()
    return computed(() => {
        const param = (name: string) => String(route.params[name] ?? '')
        const path = typeof route.query.path === 'string' ? route.query.path : null
        return identifierOf({platform: param('platform'), user: param('user'), repo: param('repo'), path})
    })
}
