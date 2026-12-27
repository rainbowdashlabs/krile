/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import type {GuildDetail} from '~/api/types'

/**
 * The guild a management page shows, from the address. A guild Krile is not in, or that the user may not manage,
 * shows the not found page.
 *
 * @returns the id of the guild and its details
 */
export async function useManagedGuild() {
    const route = useRoute()
    const guildId = computed(() => String(route.params.guildId))
    const {data: guild, error, refresh} = await useFetch<GuildDetail>(() => `/api/v1/guilds/${guildId.value}`)
    if (error.value) {
        throw createError({statusCode: error.value.statusCode === 404 ? 404 : 503, fatal: true})
    }
    return {guildId, guild, refresh}
}
