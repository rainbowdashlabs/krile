/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
/**
 * Address that starts a Discord login.
 */
export const LOGIN_START = '/api/v1/auth/discord/start'

/**
 * The areas behind a login and who may enter them.
 */
export type Area = 'manage' | 'owner' | 'admin'

const AREAS: Area[] = ['manage', 'owner', 'admin']

/**
 * The address that starts a login and returns to a frontend path afterwards.
 *
 * @param next the path to return to; anything that is not a path on this site returns to the start page, and the
 *             marker of a failed login is dropped, so a login that succeeds does not show it again
 * @returns the address of the login
 */
export function loginUrl(next: string): string {
    const path = isLocal(next) ? withoutLoginMarker(next) : '/'
    return `${LOGIN_START}?state=${encodeURIComponent(isLocal(path) ? path : '/')}`
}

function isLocal(path: string): boolean {
    return path.startsWith('/') && !path.startsWith('//') && !path.startsWith('/\\')
}

function withoutLoginMarker(path: string): string {
    const url = new URL(path, 'http://krile.invalid')
    url.searchParams.delete('login')
    return url.pathname + url.search + url.hash
}

/**
 * The protected area a path belongs to.
 *
 * @param path the path of a page
 * @returns the area, or null for a public page
 */
export function areaOf(path: string): Area | null {
    return AREAS.find(area => path === `/${area}` || path.startsWith(`/${area}/`)) ?? null
}

/**
 * Whether a user may enter an area. Every logged-in user enters their servers and repositories; the instance is for
 * its owners.
 *
 * @param area the area
 * @param user the logged-in user, or null
 * @returns true when the user may enter
 */
export function mayEnter(area: Area, user: {botOwner: boolean} | null): boolean {
    if (!user) return false
    return area !== 'admin' || user.botOwner
}
