/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {expect, type Page, test} from '@playwright/test'

const DOCS = {
    id: 1, identifier: 'github:krile/docs', name: 'Docs', checked: null, updated: null, nextUpdate: null,
    commit: '0123456789abcdef', branch: 'main', status: 'krile.yml is invalid',
    guild: {id: '10', name: 'Krile Lounge', reportChannel: 'updates', canPost: true}, guilds: 3, token: true,
}
const FAQ = {
    id: 2, identifier: 'github:krile/faq', name: 'FAQ', checked: null, updated: null, nextUpdate: null,
    commit: null, branch: null, status: null, guild: null, guilds: 0, token: false,
}

/**
 * Logs a repository owner in and stubs the owner endpoints the way the backend serves them.
 *
 * @param page the page
 * @returns the requests that change something, by method and path
 */
async function asOwner(page: Page) {
    const changes: string[] = []
    await page.route('**/api/v1/auth/me', route => route.fulfill({json: {id: '42', name: 'Nora', avatarUrl: null, botOwner: false}}))
    await page.route('**/api/v1/owned/repositories**', route => {
        const request = route.request()
        const path = new URL(request.url()).pathname
        if (request.method() === 'GET') return route.fulfill({json: [DOCS, FAQ]})
        changes.push(`${request.method()} ${path}`)
        if (path.endsWith('/token') && request.method() === 'POST') {
            return route.fulfill({status: 201, json: {token: 'secret-token', url: 'https://krile.example/api/v1/repositories/2/refresh'}})
        }
        if (path.endsWith('/update')) return route.fulfill({status: 202, body: ''})
        return route.fulfill({status: 204})
    })
    return changes
}

test('the owner sees the state of each repository, a failing one with its reason', async ({page}) => {
    await asOwner(page)
    await page.goto('/owner')

    const cards = page.getByTestId('owned-repository')
    await expect(cards).toHaveCount(2)
    await expect(cards.first().getByTestId('owned-status')).toContainText('krile.yml is invalid')
    await expect(cards.first().getByTestId('owned-reports')).toContainText('#updates on Krile Lounge')
    await expect(cards.nth(1).getByTestId('owned-reports')).toContainText('No server set.')
})

test('a token is shown once and an update is queued', async ({page}) => {
    const changes = await asOwner(page)
    await page.goto('/owner')

    await page.getByTestId('owned-token-create').nth(1).click()
    await expect(page.getByTestId('token-modal')).toContainText('secret-token')
    await page.getByTestId('token-done').click()
    await expect(page.getByTestId('token-modal')).toHaveCount(0)

    await page.getByTestId('owned-update').first().click()
    await expect(page.getByTestId('owned-update').first()).toBeDisabled()
    await expect.poll(() => changes).toEqual(['POST /api/v1/owned/repositories/2/token', 'POST /api/v1/owned/repositories/1/update'])
})

test('the delete confirmation shows how many servers use the repository', async ({page}) => {
    const changes = await asOwner(page)
    await page.goto('/owner')

    await page.getByTestId('owned-delete').first().click()
    await expect(page.getByRole('dialog')).toContainText('It is used on 3 servers')
    await page.getByTestId('owned-delete-confirm').click()

    await expect.poll(() => changes).toContain('DELETE /api/v1/owned/repositories/1')
})
