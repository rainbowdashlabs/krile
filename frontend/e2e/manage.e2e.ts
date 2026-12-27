/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {expect, type Page, test} from '@playwright/test'

const GUILD = {id: '10', name: 'Krile Lounge', iconUrl: null, reportChannel: null, channels: [
    {id: '5', name: 'Info', kind: 'CATEGORY', parent: null},
    {id: '6', name: 'updates', kind: 'TEXT', parent: '5'},
]}

const DOCS = {id: 1, identifier: 'github:krile/docs', name: 'Docs', priority: 2, tags: 3, checked: null, updated: null, nextUpdate: null, status: null}
const FAQ = {id: 2, identifier: 'github:krile/faq', name: 'FAQ', priority: 1, tags: 1, checked: null, updated: null, nextUpdate: null, status: null}

/**
 * Logs a user in and stubs the guild endpoints the way the backend serves them.
 *
 * @param page the page
 * @returns the requests that change something, by method and path
 */
async function asAdmin(page: Page) {
    const changes: string[] = []
    const bodies: Record<string, unknown> = {}
    await page.route('**/api/v1/auth/me', route => route.fulfill({json: {id: '42', name: 'Nora', avatarUrl: null, botOwner: false}}))
    await page.route('**/api/v1/guilds', route => route.fulfill({json: [
        {id: '10', name: 'Krile Lounge', iconUrl: null, krile: true, invite: null},
        {id: '20', name: 'Elsewhere', iconUrl: null, krile: false, invite: 'https://discord.com/oauth2/authorize?guild_id=20'},
    ]}))
    await page.route('**/api/v1/guilds/10', route => route.fulfill({json: GUILD}))
    await page.route('**/api/v1/guilds/10/**', route => {
        const request = route.request()
        const path = new URL(request.url()).pathname
        if (request.method() !== 'GET') {
            changes.push(`${request.method()} ${path}`)
            bodies[`${request.method()} ${path}`] = request.postDataJSON() as unknown
        }
        if (path.endsWith('/repositories') && request.method() === 'GET') return route.fulfill({json: [DOCS, FAQ]})
        if (path.endsWith('/repositories') && request.method() === 'POST') {
            const lines = [{step: 'RESOLVING'}, {step: 'CLONING'}, {repository: {...FAQ, id: 3, identifier: 'github:krile/new'}}]
            return route.fulfill({contentType: 'application/x-ndjson', body: lines.map(line => JSON.stringify(line)).join('\n')})
        }
        if (path.endsWith('/update')) return route.fulfill({status: 429, json: {code: 'update-cooldown'}})
        return route.fulfill({status: 204})
    })
    return {changes, bodies}
}

test('the server list opens a server with Krile and offers the invite for one without', async ({page}) => {
    await asAdmin(page)
    await page.goto('/manage?repository=github:krile/docs')

    await expect(page.getByTestId('invite-20')).toHaveAttribute('href', 'https://discord.com/oauth2/authorize?guild_id=20')
    await page.getByTestId('manage-10').click()

    await expect(page).toHaveURL(/\/manage\/10\?repository=github(:|%3A)krile(\/|%2F)docs/)
    await expect(page.getByTestId('add-source')).toHaveValue('github:krile/docs')
})

test('the repositories of a server can be added, updated and removed', async ({page}) => {
    const {changes} = await asAdmin(page)
    await page.goto('/manage/10')

    await expect(page.getByTestId('managed-repository')).toHaveCount(2)
    await page.getByTestId('add-source').fill('https://github.com/krile/new')
    await page.getByTestId('add-submit').click()
    await expect(page.getByText('The repository was added.')).toBeVisible()

    await page.getByTestId('update-repository').first().click()
    await expect(page.getByText('This repository was updated a short time ago.', {exact: false})).toBeVisible()

    await page.getByTestId('remove-repository').first().click()
    await page.getByRole('dialog').getByRole('button', {name: /delete|remove/i}).click()
    await expect.poll(() => changes).toContain('DELETE /api/v1/guilds/10/repositories/1')
    expect(changes).toContain('POST /api/v1/guilds/10/repositories')
})

test('the repositories of a server are reordered', async ({page}) => {
    const {bodies} = await asAdmin(page)
    await page.goto('/manage/10')

    await page.getByRole('button', {name: 'Move down'}).first().click()

    await expect.poll(() => bodies['PUT /api/v1/guilds/10/repositories/order']).toEqual({repositories: [2, 1]})
    await expect(page.getByTestId('managed-repository').first()).toContainText('FAQ')
})

test('the report channel is set and switched off', async ({page}) => {
    const {changes, bodies} = await asAdmin(page)
    await page.goto('/manage/10/reports')

    await page.getByRole('button', {name: 'Post no reports'}).click()
    await page.getByRole('option', {name: /updates/}).click()
    await page.getByTestId('report-save').click()
    await expect.poll(() => bodies['PUT /api/v1/guilds/10/report-channel']).toEqual({channelId: '6'})

    await page.getByRole('button', {name: /updates/}).click()
    await page.getByRole('option', {name: 'Post no reports'}).click()
    await page.getByTestId('report-save').click()
    await expect.poll(() => changes).toContain('DELETE /api/v1/guilds/10/report-channel')
})
