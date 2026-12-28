/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import type {ChannelKind, DiscordChannel, DiscordGuild} from '@rainbowdashlabs/rainbow-ui/discord'
import {isAxiosError} from 'axios'
import type {ApiError, GuildDetail, GuildEntry, ImportLine, ImportStep} from '~/api/types'

/** The steps of adding a repository, in the order the backend reports them. */
export const IMPORT_STEPS: readonly ImportStep[] = ['RESOLVING', 'CLONING', 'PARSING', 'ADDED']

const CHANNEL_KINDS: readonly ChannelKind[] = ['TEXT', 'NEWS', 'CATEGORY']

/**
 * The position of an import step in the progress bar.
 *
 * @param step the step the backend reported last
 * @returns its index in {@link IMPORT_STEPS}
 */
export function stepIndex(step: ImportStep): number {
    return Math.max(0, IMPORT_STEPS.indexOf(step))
}

/**
 * Reads a stream of JSON lines and hands each parsed line on, including a last line without a newline.
 *
 * @param stream the response body
 * @param onLine receives each line
 */
export async function readImportLines(stream: ReadableStream<Uint8Array>, onLine: (line: ImportLine) => void): Promise<void> {
    const reader = stream.getReader()
    const decoder = new TextDecoder()
    let buffer = ''
    for (;;) {
        const {done, value} = await reader.read()
        buffer += decoder.decode(value, {stream: !done})
        const lines = buffer.split('\n')
        buffer = done ? '' : lines.pop() ?? ''
        for (const line of lines) {
            if (line.trim() !== '') onLine(JSON.parse(line) as ImportLine)
        }
        if (done) return
    }
}

/**
 * A list with one entry moved, as a drag in the list shows it.
 *
 * @param items the list
 * @param from the index the entry leaves
 * @param to the index it lands on
 * @returns a new list
 */
export function moved<T>(items: readonly T[], from: number, to: number): T[] {
    const result = [...items]
    const [entry] = result.splice(from, 1)
    if (entry !== undefined) result.splice(to, 0, entry)
    return result
}

/**
 * The minutes left until a repository may be updated again, rounded up.
 *
 * @param nextUpdate the time the cooldown ends, if one runs
 * @param now the current time
 * @returns the minutes, or null when an update is possible now
 */
export function cooldownMinutes(nextUpdate: string | null | undefined, now: number): number | null {
    if (!nextUpdate) return null
    const left = Date.parse(nextUpdate) - now
    return left > 0 ? Math.ceil(left / 60_000) : null
}

/**
 * The stable code of a refused request, if the backend refused it with one.
 *
 * @param error what a request threw
 * @returns the code, or null for any other failure
 */
export function refusalCodeOf(error: unknown): string | null {
    if (!isAxiosError(error)) return null
    const body = error.response?.data as Partial<ApiError> | undefined
    return typeof body?.code === 'string' ? body.code : null
}

/**
 * The guilds Krile is in, for the guild switcher.
 *
 * @param guilds the guilds the user administrates
 * @returns the guilds with Krile
 */
export function switchableGuilds(guilds: readonly GuildEntry[]): DiscordGuild[] {
    return guilds.filter(guild => guild.krile).map(guild => ({id: guild.id, name: guild.name, iconUrl: guild.iconUrl}))
}

/**
 * The channels of a guild for the channel picker. A kind the picker does not know is left out.
 *
 * @param guild the guild
 * @returns the channels
 */
export function channelsOf(guild: GuildDetail): DiscordChannel[] {
    return guild.channels
        .filter(channel => (CHANNEL_KINDS as readonly string[]).includes(channel.kind))
        .map(channel => ({id: channel.id, name: channel.name, kind: channel.kind as ChannelKind, parent: channel.parent}))
}

const REFUSAL_TEXTS: Readonly<Record<string, string>> = {
    'identifier-invalid': 'manage.refusal.identifierInvalid',
    'source-url-invalid': 'manage.refusal.sourceUrlInvalid',
    'source-unknown': 'manage.refusal.sourceUnknown',
    'repository-parsing': 'manage.refusal.repositoryParsing',
    'repository-import': 'manage.refusal.repositoryImport',
    'repository-not-added': 'manage.refusal.repositoryNotAdded',
    'repository-current': 'manage.refusal.repositoryCurrent',
    'update-cooldown': 'manage.refusal.updateCooldown',
    'report-channel-permissions': 'manage.refusal.reportChannelPermissions',
    'not-found': 'manage.refusal.notFound',
    'api-disabled': 'manage.refusal.apiDisabled',
    'token-none': 'manage.refusal.tokenNone',
    'invalid-fields': 'manage.refusal.invalidFields',
    'tag-changed': 'manage.refusal.tagChanged',
    'rate-limited': 'manage.refusal.rateLimited',
    'proposal-limit': 'manage.refusal.proposalLimit',
    'proposal-closed': 'manage.refusal.proposalClosed',
}

/**
 * The text key that explains a refusal to the user, with a general one for a code without its own.
 *
 * @param code the code of the refusal, if there was one
 * @returns the text key
 */
export function refusalTextKey(code: string | null): string {
    return (code && REFUSAL_TEXTS[code]) || 'manage.refusal.failed'
}

/**
 * The text key for a number of servers, with the count as its `count` value.
 *
 * @param count how many servers
 * @returns the text key
 */
export function serverCountKey(count: number): string {
    if (count === 0) return 'owner.guildsNone'
    return count === 1 ? 'owner.guildsOne' : 'owner.guildsMany'
}

/**
 * The confirmation text for deleting a repository, with the number of servers that lose its tags.
 *
 * @param t the translate function
 * @param n the number format function
 * @param repository the repository to delete
 * @returns the text
 */
export function deleteConfirmText(
    t: (key: string, values?: Record<string, unknown>) => string,
    n: (value: number) => string,
    repository: {identifier: string, guilds: number},
): string {
    if (repository.guilds === 0) return t('owner.deleteConfirmUnused', {repository: repository.identifier})
    const servers = t(serverCountKey(repository.guilds), {count: n(repository.guilds)})
    return t('owner.deleteConfirmUsed', {repository: repository.identifier, servers})
}

/**
 * The page to show after the list changed: the one before when the current page came back empty.
 *
 * @param page the current page, counted from 1
 * @param entries the entries the current page now holds
 * @returns the page to show
 */
export function pageAfterChange(page: number, entries: number): number {
    return entries === 0 && page > 1 ? page - 1 : page
}
