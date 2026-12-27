/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {CLIENT_HEADER, createClient} from '~/api/client'
import type {ApiError, ImportLine} from '~/api/types'
import {readImportLines} from '~/util/manage'

const INTERNAL: ApiError = {code: 'internal'}

/**
 * A progress line that ends an add with an error, as the backend writes one.
 *
 * @param error the error
 * @returns the line
 */
function failedLine(error: ApiError): ImportLine {
    return {step: null, repository: null, error}
}

/**
 * The client for the server management pages. A request that finds the session gone starts the login again and
 * comes back to the current page.
 *
 * @returns the HTTP client and the streaming add of a repository
 */
export function useManageApi() {
    const {login} = useSession()
    const route = useRoute()
    const client = createClient(() => login(route.fullPath))

    /**
     * Adds a repository and hands on each progress line. A refusal before the first line arrives as an error line too.
     *
     * @param guildId the guild
     * @param source the URL or identifier of the repository
     * @param onLine receives each line
     */
    async function addRepository(guildId: string, source: string, onLine: (line: ImportLine) => void): Promise<void> {
        const response = await fetch(`/api/v1/guilds/${guildId}/repositories`, {
            method: 'POST',
            headers: {...CLIENT_HEADER, 'Content-Type': 'application/json'},
            body: JSON.stringify({source}),
        })
        if (response.status === 401) {
            login(route.fullPath)
            onLine(failedLine({code: 'unauthorized'}))
            return
        }
        if (!response.ok || !response.body) {
            const error = await response.json().catch(() => null) as ApiError | null
            onLine(failedLine(typeof error?.code === 'string' ? error : INTERNAL))
            return
        }
        await readImportLines(response.body, onLine)
    }

    return {client, addRepository}
}
