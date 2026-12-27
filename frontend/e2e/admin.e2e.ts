/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {expect, type Page, test} from '@playwright/test'

const BROKEN = {
    id: 3, identifier: 'github:krile/hidden', name: null, listed: false, checked: null, updated: null,
    nextUpdate: null, status: 'krile.yml is invalid', guilds: 0, tags: 0, views: 0,
}
const DOCS = {
    id: 1, identifier: 'github:krile/docs', name: 'Docs', listed: true, checked: null, updated: null,
    nextUpdate: '2999-01-01T00:00:00Z', status: null, guilds: 2, tags: 14, views: 1234,
}

/**
 * Logs a bot owner in and stubs the admin endpoints the way the backend serves them.
 *
 * @param page the page
 * @param botOwner whether the logged-in user owns the bot
 * @returns the requests that change something, by method and path, and the searches sent
 */
async function asBotOwner(page: Page, botOwner = true) {
    const changes: string[] = []
    const searches: string[] = []
    await page.route('**/api/v1/auth/me', route => route.fulfill({json: {id: '42', name: 'Nora', avatarUrl: null, botOwner}}))
    await page.route('**/api/v1/admin/overview', route => route.fulfill({json: {repositories: 3, failing: 1, guilds: 12, sessions: 4}}))
    await page.route('**/api/v1/admin/repositories**', route => {
        const request = route.request()
        const url = new URL(request.url())
        if (request.method() === 'GET') {
            searches.push(url.searchParams.get('search') ?? '')
            const entries = url.searchParams.get('search') === 'docs' ? [DOCS] : [BROKEN, DOCS]
            return route.fulfill({json: {entries, page: 0, size: 25, total: entries.length}})
        }
        changes.push(`${request.method()} ${url.pathname}`)
        if (url.pathname.endsWith('/update')) return route.fulfill({status: 202, body: ''})
        return route.fulfill({status: 204})
    })
    return {changes, searches}
}

test('a bot owner sees the totals and every repository, failing ones first', async ({page}) => {
    await asBotOwner(page)
    await page.goto('/admin')

    await expect(page.getByTestId('admin-total-failing')).toHaveText('1')
    await expect(page.getByTestId('admin-total-sessions')).toHaveText('4')
    const cards = page.getByTestId('admin-repository')
    await expect(cards).toHaveCount(2)
    await expect(cards.first().getByTestId('admin-status')).toContainText('krile.yml is invalid')
    await expect(cards.first()).toContainText('Not listed')
    await expect(cards.nth(1).getByTestId('admin-views')).toHaveText('1,234')
})

test('a forced update ignores the cooldown and a repository is deleted after confirming', async ({page}) => {
    const {changes} = await asBotOwner(page)
    await page.goto('/admin')

    const update = page.getByTestId('admin-update').nth(1)
    await expect(update).toBeEnabled()
    await update.click()
    await expect(update).toBeDisabled()

    await page.getByTestId('admin-delete').nth(1).click()
    await expect(page.getByRole('dialog')).toContainText('It is used on 2 servers')
    await page.getByTestId('admin-delete-confirm').click()

    await expect.poll(() => changes).toEqual(['POST /api/v1/admin/repositories/1/update', 'DELETE /api/v1/admin/repositories/1'])
})

test('the search narrows the list', async ({page}) => {
    const {searches} = await asBotOwner(page)
    await page.goto('/admin')

    await page.getByTestId('admin-search').locator('input').fill('docs')
    await expect(page.getByTestId('admin-repository')).toHaveCount(1)
    expect(searches).toContain('docs')
})

test('users who do not own the bot are sent to the start page', async ({page}) => {
    await asBotOwner(page, false)
    await page.goto('/admin')

    await expect(page).toHaveURL(/\/$/)
})

test('deleting the only repository of the last page returns to the page before', async ({page}) => {
    let deleted = false
    await page.route('**/api/v1/auth/me', route => route.fulfill({json: {id: '42', name: 'Nora', avatarUrl: null, botOwner: true}}))
    await page.route('**/api/v1/admin/overview', route => route.fulfill({json: {repositories: 26, failing: 0, guilds: 1, sessions: 1}}))
    await page.route('**/api/v1/admin/repositories**', route => {
        const request = route.request()
        if (request.method() === 'DELETE') {
            deleted = true
            return route.fulfill({status: 204})
        }
        const index = Number(new URL(request.url()).searchParams.get('page') ?? '0')
        if (index === 0) return route.fulfill({json: {entries: [DOCS], page: 0, size: 25, total: deleted ? 25 : 26}})
        return route.fulfill({json: {entries: deleted ? [] : [BROKEN], page: index, size: 25, total: deleted ? 0 : 26}})
    })
    await page.goto('/admin')

    await page.getByRole('button', {name: 'Page 2', exact: true}).click()
    await expect(page.getByTestId('admin-status')).toBeVisible()
    await page.getByTestId('admin-delete').click()
    await page.getByTestId('admin-delete-confirm').click()

    await expect(page.getByTestId('admin-usage')).toHaveText('2 servers')
})
