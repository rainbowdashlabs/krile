/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {expect, type Page, test} from '@playwright/test'

const IDENTIFIER = 'krile:krile/handbook'
const INSTALL = {
    id: 'install', name: 'Install', aliases: [], categories: [], type: 'TEXT', image: null, enhanceMarkdown: true,
    related: [], content: 'Run the installer', layout: null, accent: null, images: [], thumbnail: null, steps: false, defaultVariant: null,
}
const ENTRY = {
    id: 3, repository: IDENTIFIER, tagId: 'install', baseRevision: 2, kind: 'UPDATE', message: 'Clearer wording',
    author: {id: '77', name: 'Alex', avatarUrl: null}, authorId: '77', status: 'OPEN', reviewMessage: null,
    created: '2026-12-02T10:00:00Z', closed: null,
}

/**
 * Logs a user in and stubs the endpoints proposals use, the way the backend serves them.
 *
 * @param page the page
 * @param onPropose answers a sent proposal, by default as stored
 * @returns the requests that change something, by method, path and body
 */
async function loggedIn(page: Page, onPropose?: () => {status: number, json: unknown}) {
    const changes: string[] = []
    let current = 3
    let status = 'OPEN'
    await page.route('**/api/v1/auth/me', route => route.fulfill({json: {id: '42', name: 'Nora', avatarUrl: null, botOwner: false}}))
    await page.route('**/api/v1/repository/tags**', route => route.fulfill({json: [{
        id: 14, tagId: 'install', tag: 'Install', repositoryId: 9, identifier: IDENTIFIER, repositoryName: 'Handbook',
        aliases: [], categories: [], views: 1,
    }]}))
    await page.route('**/api/v1/proposals**', route => {
        const request = route.request()
        const path = new URL(request.url()).pathname
        const method = request.method()
        if (method !== 'GET' && !path.endsWith('/preview')) changes.push(`${method} ${request.url()} ${request.postData() ?? ''}`)
        if (path.endsWith('/preview')) return route.fulfill({json: {pages: ['Page one']}})
        if (path.endsWith('/base')) return route.fulfill({json: {revision: 2, tag: INSTALL}})
        if (path.endsWith('/withdraw')) {
            status = 'WITHDRAWN'
            return route.fulfill({status: 204})
        }
        if (method === 'POST') return route.fulfill(onPropose ? onPropose() : {status: 201, json: ENTRY})
        return route.fulfill({json: [{...ENTRY, author: null, status}]})
    })
    await page.route('**/api/v1/krile/repositories/9**', route => {
        const request = route.request()
        const path = new URL(request.url()).pathname
        if (request.method() !== 'GET') {
            changes.push(`${request.method()} ${path} ${request.postData() ?? ''}`)
            if (path.endsWith('/accept') && current !== 3) {
                return route.fulfill({status: 409, json: {code: 'tag-changed'}})
            }
            return route.fulfill({status: 204})
        }
        if (path.endsWith('/proposals')) return route.fulfill({json: [ENTRY]})
        if (path.endsWith('/proposals/3')) {
            return route.fulfill({json: {
                proposal: ENTRY,
                proposed: {...INSTALL, content: 'Run the installer twice'},
                base: INSTALL,
                current: {revision: current, tag: {...INSTALL, content: 'Run the new installer'}},
            }})
        }
        return route.fulfill({json: {id: 9, identifier: IDENTIFIER, url: '', settings: {}}})
    })
    return {changes, saveElsewhere: () => current++}
}

test('a tag of a repository on Krile offers proposals instead of a Git link', async ({page}) => {
    await page.goto('/repositories/krile/krile/handbook/tags/install')

    await expect(page.getByTestId('tag-propose')).toBeVisible()
    await expect(page.getByTestId('tag-propose-delete')).toBeVisible()
    await expect(page.getByTestId('tag-source')).toHaveCount(0)

    await page.goto('/repositories/krile/krile/handbook')
    await expect(page.getByTestId('repository-propose')).toBeVisible()

    await page.goto('/repositories/github/krile/docs/tags/install')
    await expect(page.getByTestId('tag-source')).toBeVisible()
    await expect(page.getByTestId('tag-propose')).toHaveCount(0)
})

test('a proposed change starts from the latest revision and goes to the list of proposals', async ({page}) => {
    const {changes} = await loggedIn(page)
    await page.goto(`/owner/proposals/new?identifier=${encodeURIComponent(IDENTIFIER)}&kind=UPDATE&tag=install`)

    await expect(page.getByTestId('krile-tag-id')).toBeDisabled()
    await expect(page.getByTestId('tag-preview')).toContainText('Page one')
    await page.getByTestId('krile-tag-name').fill('Installing')
    await page.getByTestId('proposal-message').fill('Clearer wording')
    await page.getByTestId('proposal-send').click()

    await expect(page).toHaveURL(/\/owner\/proposals$/)
    const sent = changes.at(-1) ?? ''
    expect(decodeURIComponent(sent)).toContain('identifier=krile:krile/handbook')
    expect(sent).toContain('"kind":"UPDATE"')
    expect(sent).toContain('"baseRevision":2')
    expect(sent).toContain('"name":"Installing"')
    expect(sent).toContain('"message":"Clearer wording"')
    await expect(page.getByTestId('proposal-entry')).toContainText('Change to install')
})

test('a proposal from an old revision offers the latest one', async ({page}) => {
    await loggedIn(page, () => ({status: 409, json: {code: 'tag-changed'}}))
    await page.goto(`/owner/proposals/new?identifier=${encodeURIComponent(IDENTIFIER)}&kind=UPDATE&tag=install`)

    await expect(page.getByTestId('krile-tag-id')).toBeDisabled()
    await page.getByTestId('proposal-send').click()
    await expect(page.getByTestId('proposal-changed')).toBeVisible()
    await page.getByTestId('proposal-reload').click()
    await expect(page.getByTestId('proposal-changed')).toHaveCount(0)
})

test('the author withdraws an open proposal, which moves to the finished ones', async ({page}) => {
    const {changes} = await loggedIn(page)
    await page.goto('/owner/proposals')

    await expect(page.getByTestId('proposal-group-open').getByTestId('proposal-status')).toHaveText('Open')
    await expect(page.getByTestId('proposal-group-finished')).toHaveCount(0)
    await page.getByTestId('proposal-withdraw').click()
    await page.getByTestId('proposal-withdraw-confirm').click()

    await expect.poll(() => changes.at(-1)).toContain('/api/v1/proposals/3/withdraw')
    await expect(page.getByTestId('proposal-group-finished').getByTestId('proposal-status')).toHaveText('Withdrawn')
    await expect(page.getByTestId('proposal-group-open')).toHaveCount(0)
    await expect(page.getByTestId('proposal-withdraw')).toHaveCount(0)
})

test('an owner reviews a proposal against the tag as it is now and accepts it', async ({page}) => {
    const {changes} = await loggedIn(page)
    await page.goto('/owner/krile/9/proposals')

    await expect(page.getByTestId('proposal-review-entry')).toContainText('by Alex')
    await page.getByTestId('proposal-review-entry').getByRole('link').click()
    await expect(page).toHaveURL(/\/owner\/krile\/9\/proposals\/3$/)
    await expect(page.getByTestId('proposal-review-message')).toHaveText('Clearer wording')
    await expect(page.getByTestId('proposal-review-diff')).toContainText('Run the installer twice')
    await expect(page.getByTestId('proposal-review-changed')).toContainText('revision 3')

    await page.getByTestId('proposal-accept').click()
    await expect(page).toHaveURL(/\/owner\/krile\/9\/proposals$/)
    expect(changes.at(-1)).toContain('/proposals/3/accept {"revision":3}')
})

test('an owner rejects a proposal with a message to its author', async ({page}) => {
    const {changes} = await loggedIn(page)
    await page.goto('/owner/krile/9/proposals/3')

    await page.getByTestId('proposal-reject').click()
    await page.getByTestId('proposal-reject-message').fill('Not needed')
    await page.getByTestId('proposal-reject-confirm').click()

    await expect(page).toHaveURL(/\/owner\/krile\/9\/proposals$/)
    expect(changes.at(-1)).toContain('/proposals/3/reject {"message":"Not needed"}')
})

test('a proposed new tag whose id was taken since can only be rejected', async ({page}) => {
    await loggedIn(page)
    await page.route('**/api/v1/krile/repositories/9/proposals/4', route => route.fulfill({json: {
        proposal: {...ENTRY, id: 4, kind: 'CREATE', baseRevision: null},
        proposed: INSTALL,
        base: null,
        current: {revision: 1, tag: {...INSTALL, content: 'Owner text'}},
    }}))
    await page.goto('/owner/krile/9/proposals/4')

    await expect(page.getByTestId('proposal-review-taken')).toBeVisible()
    await expect(page.getByTestId('proposal-accept')).toBeDisabled()
    await expect(page.getByTestId('proposal-reject')).toBeEnabled()
})
