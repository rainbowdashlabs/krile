/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {expect, type Page, test} from '@playwright/test'

const SETTINGS = {
    name: 'Docs', description: 'Help', visibility: 'PUBLIC', language: 'English', guild: null, invite: null,
    categories: ['help'], owners: ['42'],
}
const REPOSITORY = {id: 7, identifier: 'krile:krile/docs', url: 'https://krile.example/repositories/krile/krile/docs', settings: SETTINGS}
const OWNED = {
    id: 7, identifier: 'krile:krile/docs', name: 'Docs', checked: null, updated: null, nextUpdate: null,
    commit: '', branch: '', status: null, guild: null, guilds: 0, token: false,
}
const INSTALL = {
    id: 'install', name: 'Install', aliases: [], categories: [], type: 'TEXT', image: null, enhanceMarkdown: true,
    related: [], content: 'Run the installer', layout: null, accent: null, images: [], thumbnail: null, steps: false, defaultVariant: null,
}
const ENTRY = {id: 'install', name: 'Install', type: 'TEXT', revision: 2, modified: '2026-12-01T10:00:00Z', deleted: false}
const REVISIONS = [
    {revision: 2, authorId: '42', authorName: 'Nora', created: '2026-12-01T10:00:00Z', deleted: false},
    {revision: 1, authorId: '42', authorName: 'Nora', created: '2026-11-30T10:00:00Z', deleted: false},
]

/**
 * Logs a repository owner in and stubs the Krile endpoints of one repository the way the backend serves them.
 *
 * @param page the page
 * @param onSave answers a tag save, by default with the next revision
 * @returns the requests that change something, by method, path and body, and how many previews were asked for
 */
async function asKrileOwner(page: Page, onSave?: () => {status: number, json: unknown}) {
    const changes: string[] = []
    const previews: string[] = []
    let deleted = false
    let settings: unknown = SETTINGS
    await page.route('**/api/v1/auth/me', route => route.fulfill({json: {id: '42', name: 'Nora', avatarUrl: null, botOwner: false}}))
    await page.route('**/api/v1/owned/repositories', route => route.fulfill({json: [OWNED]}))
    await page.route('**/api/v1/krile/repositories**', route => {
        const request = route.request()
        const path = new URL(request.url()).pathname
        const method = request.method()
        if (method !== 'GET' && !path.endsWith('/preview')) changes.push(`${method} ${path} ${request.postData() ?? ''}`)
        if (path.endsWith('/preview')) previews.push(request.postData() ?? '')
        if (path === '/api/v1/krile/repositories' && method === 'POST') {
            const body = request.postDataJSON() as {namespace: string}
            if (body.namespace === 'taken') {
                return route.fulfill({status: 400, json: {code: 'invalid-fields', fields: {namespace: 'taken', 'settings.invite': 'not-https'}}})
            }
            return route.fulfill({status: 201, json: {...REPOSITORY, settings}})
        }
        if (path.endsWith('/export')) {
            return route.fulfill({
                body: 'PK', contentType: 'application/zip',
                headers: {'content-disposition': 'attachment; filename="krile-docs.zip"'},
            })
        }
        if (path.endsWith('/tags/preview')) return route.fulfill({json: {pages: ['Page one', 'Page two']}})
        if (path.endsWith('/users/42')) return route.fulfill({json: {id: '42', name: 'Nora', avatarUrl: 'https://cdn.example/n.png'}})
        if (path.endsWith('/users/77')) return route.fulfill({json: {id: '77', name: 'Alex', avatarUrl: null}})
        if (path.includes('/users/')) return route.fulfill({status: 404, json: {code: 'not-found'}})
        if (path.endsWith('/revisions')) return route.fulfill({json: REVISIONS})
        if (/\/revisions\/\d+$/.test(path)) {
            const revision = Number(path.split('/').pop())
            return route.fulfill({json: {revision, tag: revision === 1 ? {...INSTALL, content: 'Old text'} : INSTALL}})
        }
        if (path.endsWith('/tags/install') && method === 'PUT') {
            return route.fulfill(onSave ? onSave() : {status: 200, json: {revision: 3, tag: INSTALL}})
        }
        if (path.endsWith('/tags/install') && method === 'DELETE') {
            deleted = true
            return route.fulfill({status: 204})
        }
        if (path.endsWith('/tags/install')) {
            return deleted ? route.fulfill({status: 404, json: {code: 'not-found'}}) : route.fulfill({json: {revision: 2, tag: INSTALL}})
        }
        if (path.endsWith('/tags') && method === 'POST') {
            const body = request.postDataJSON() as {id: string}
            return route.fulfill({status: 201, json: {revision: 1, tag: {...INSTALL, id: body.id}}})
        }
        if (path.endsWith('/tags')) return route.fulfill({json: [ENTRY]})
        if (path === '/api/v1/krile/repositories/7' && method === 'PUT') settings = request.postDataJSON()
        return route.fulfill({json: {...REPOSITORY, settings}})
    })
    return {changes, previews}
}

test('a repository on Krile links to its editor instead of update and token', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner')

    const card = page.getByTestId('owned-repository')
    await expect(card.getByTestId('owned-edit')).toBeVisible()
    await expect(card.getByTestId('owned-update')).toHaveCount(0)
    await expect(card.getByTestId('owned-token-create')).toHaveCount(0)
    await card.getByTestId('owned-edit').click()
    await expect(page).toHaveURL(/\/owner\/krile\/7$/)
    await expect(page.getByTestId('krile-tag-entry')).toContainText('Install')
    await expect(page.getByTestId('krile-owner')).toContainText('You')
})

test('creating a repository shows refused fields next to them and opens the editor once it exists', async ({page}) => {
    const {changes} = await asKrileOwner(page)
    await page.goto('/owner/new')

    await page.getByTestId('krile-new-namespace').fill('taken')
    await page.getByTestId('krile-new-name').fill('docs')
    await expect(page.getByTestId('krile-new-identifier')).toContainText('krile:taken/docs')
    await page.getByTestId('krile-new-create').click()
    await expect(page.getByTestId('krile-new')).toContainText('This is taken already.')
    await expect(page.getByTestId('krile-new')).toContainText('This needs an https address.')

    await page.getByTestId('krile-new-namespace').fill('krile')
    await page.getByTestId('krile-new-create').click()
    await expect(page).toHaveURL(/\/owner\/krile\/7$/)
    expect(changes.at(-1)).toContain('"namespace":"krile"')
})

test('a tag shows its pages, saves from its revision and offers the latest one when someone saved in between', async ({page}) => {
    let conflict = false
    const {changes} = await asKrileOwner(page, () => conflict
        ? {status: 409, json: {code: 'tag-changed'}}
        : {status: 200, json: {revision: 3, tag: INSTALL}})
    await page.goto('/owner/krile/7/tags/install')

    await expect(page.getByTestId('tag-preview')).toContainText('Page one')
    await expect(page.getByTestId('krile-tag-form')).toContainText('2 pages')
    await expect(page.getByTestId('krile-tag-id')).toBeDisabled()

    await page.getByTestId('krile-tag-name').fill('Installing')
    await page.getByTestId('krile-tag-save').click()
    await expect.poll(() => changes.at(-1)).toContain('"baseRevision":2')
    expect(changes.at(-1)).toContain('"name":"Installing"')

    conflict = true
    await page.getByTestId('krile-tag-save').click()
    await expect(page.getByTestId('krile-tag-changed')).toBeVisible()
    await page.getByTestId('krile-tag-reload').click()
    await expect(page.getByTestId('krile-tag-changed')).toHaveCount(0)
})

test('the history compares a revision with the one before and restores it', async ({page}) => {
    const {changes} = await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/install')

    const older = page.getByTestId('krile-revision').nth(1)
    await older.getByRole('button', {name: /Revision 1/}).click()
    await expect(older.getByTestId('krile-revision-diff')).toContainText('Old text')
    await page.getByTestId('krile-revision').first().getByRole('button', {name: /Revision 2/}).click()
    await expect(page.getByTestId('krile-revision-diff')).toContainText('Run the installer')

    await older.getByTestId('krile-revision-restore').click()
    await expect.poll(() => changes.at(-1)).toContain('POST /api/v1/krile/repositories/7/tags/install/revisions/1/restore')
})

test('owners are added by a known id, the last one stays, and leaving asks first', async ({page}) => {
    const {changes} = await asKrileOwner(page)
    await page.goto('/owner/krile/7')

    const owners = page.getByTestId('krile-owners')
    await expect(page.getByTestId('krile-owner')).toContainText('You')
    await expect(page.getByTestId('krile-owner').getByRole('button')).toBeDisabled()

    for (const [id, text] of [['abc', 'This has the wrong form.'], ['42', 'This is listed twice.'], ['99', 'No Discord user has this id.']]) {
        await page.getByTestId('krile-owner-id').fill(id)
        await page.getByTestId('krile-owner-add').click()
        await expect(owners).toContainText(text)
    }
    await page.getByTestId('krile-owner-id').fill('77')
    await page.getByTestId('krile-owner-add').click()
    await expect(page.getByTestId('krile-owner')).toHaveCount(2)
    await expect(owners).toContainText('Alex')

    await page.getByTestId('krile-settings-name').fill('Guides')
    await page.getByTestId('krile-settings-save').click()
    await expect.poll(() => changes.at(-1)).toContain('PUT /api/v1/krile/repositories/7')
    expect(changes.at(-1)).toContain('"name":"Guides"')
    expect(changes.at(-1)).toContain('"owners":["42","77"]')

    await page.getByTestId('krile-owner').first().getByRole('button').click()
    await page.getByTestId('krile-owner-leave-confirm').click()
    await expect(page.getByTestId('krile-owner')).toHaveCount(1)
    await page.getByTestId('krile-settings-save').click()
    await expect(page).toHaveURL(/\/owner$/)
    expect(changes.at(-1)).toContain('"owners":["77"]')
})

test('a new tag opens under its id once saved', async ({page}) => {
    const {changes} = await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/new')

    await page.getByTestId('krile-tag-id').fill('faq')
    await page.getByTestId('krile-tag-name').fill('FAQ')
    await page.getByTestId('krile-tag-content').locator('textarea').fill('Answers')
    await page.getByTestId('krile-tag-save').click()

    await expect(page).toHaveURL(/\/owner\/krile\/7\/tags\/faq$/)
    expect(changes.at(-1)).toContain('POST /api/v1/krile/repositories/7/tags')
})

test('components the backend refuses show its reason while typing', async ({page}) => {
    await asKrileOwner(page)
    const checks: string[] = []
    await page.route(url => url.pathname === '/api/v1/preview', route => {
        checks.push(route.request().postData() ?? '')
        return route.fulfill({json: {
            pages: [], message: null, errors: {content: 'invalid-components'}, detail: 'components[0] has type 3',
        }})
    })
    await page.goto('/owner/krile/7/tags/new')

    await page.getByTestId('krile-tag-type').selectOption('COMPONENTS')
    await page.getByRole('tab', {name: 'JSON'}).click()
    await page.getByTestId('json-panel').fill('[{"type": 1, "components": [{"type": 3}]}]')

    await expect(page.getByText('Discord would refuse these components, or Krile can not show them.')).toBeVisible()
    await expect(page.getByTestId('krile-tag-content-detail')).toHaveText('components[0] has type 3')
    expect(checks.at(-1)).toContain('"COMPONENTS"')
})

test('an embed is previewed at once, without the repository preview', async ({page}) => {
    const {previews} = await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/new')

    await page.getByTestId('krile-tag-type').selectOption('EMBED')
    await page.getByRole('tab', {name: 'JSON'}).click()
    await page.getByTestId('json-panel').fill('{"embeds": [{"title": "Card"}]}')

    await expect(page.getByTestId('tag-preview')).toContainText('Card')
    expect(previews.filter(body => body.includes('"EMBED"'))).toEqual([])
})

test('an embed is written as blocks', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/new')

    await page.getByTestId('krile-tag-type').selectOption('EMBED')
    await page.getByTestId('embed-add').click()
    await page.getByTestId('embed-editor').locator('textarea').last().fill('Written in blocks')

    await expect(page.getByTestId('tag-preview')).toContainText('Written in blocks')
})

test('switching the type keeps the text', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/new')
    await page.getByTestId('krile-tag-content').locator('textarea').fill('Install it.')

    await page.getByTestId('krile-tag-type').selectOption('COMPONENTS')

    await expect(page.getByTestId('krile-tag-type-pending')).toHaveCount(0)
    await expect(page.getByTestId('tag-preview')).toContainText('Install it.')
    await expect(page.getByTestId('tag-preview').getByText('❔')).toBeVisible()
    await expect(page.getByTestId('tag-preview').getByText('🗑️')).toBeVisible()
})

test('switching the type asks before something is dropped', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/new')
    await page.getByTestId('krile-tag-type').selectOption('EMBED')
    await page.getByRole('tab', {name: 'JSON'}).click()
    await page.getByTestId('json-panel').fill('{"embeds": [{"description": "Kept", "footer": {"text": "Dropped"}}]}')
    await expect(page.getByTestId('tag-preview')).toContainText('Dropped')

    await page.getByTestId('krile-tag-type').selectOption('TEXT')
    await page.getByTestId('krile-tag-type-keep').click()
    await expect(page.getByTestId('krile-tag-type')).toHaveValue('EMBED')
    await expect(page.getByTestId('tag-preview')).toContainText('Dropped')

    await page.getByTestId('krile-tag-type').selectOption('TEXT')
    await page.getByTestId('krile-tag-type-confirm').click()
    await expect(page.getByTestId('krile-tag-type')).toHaveValue('TEXT')
    await expect(page.getByTestId('krile-tag-content').locator('textarea')).toHaveValue('Kept')
})

async function withTag(page: Page, id: string, type: string, content: string) {
    await page.route(`**/api/v1/krile/repositories/7/tags/${id}`, route => route.fulfill({
        json: {revision: 1, tag: {...INSTALL, id, name: id, type, content, image: null}},
    }))
}

test('opening a components tag changes nothing, and discarding puts its blocks back', async ({page}) => {
    await asKrileOwner(page)
    await withTag(page, 'card', 'COMPONENTS', JSON.stringify([{type: 10, content: 'Stored text'}]))
    await page.goto('/owner/krile/7/tags/card')

    await expect(page.getByTestId('tag-preview')).toContainText('Stored text')
    await expect(page.getByTestId('krile-tag-discard')).toHaveCount(0)
    await page.getByRole('tab', {name: 'JSON'}).click()
    await page.getByTestId('json-panel').fill('[{"type": 10, "content": "Changed text"}]')
    await expect(page.getByTestId('tag-preview')).toContainText('Changed text')

    await page.getByTestId('krile-tag-discard').click()

    await expect(page.getByTestId('tag-preview')).toContainText('Stored text')
    await expect(page.getByTestId('json-panel')).toHaveValue(/Stored text/)
})

test('content that can not be read is shown as it is until it reads again', async ({page}) => {
    await asKrileOwner(page)
    await withTag(page, 'broken', 'EMBED', '{"embeds": [')
    await page.goto('/owner/krile/7/tags/broken')

    await expect(page.getByTestId('krile-tag-content-unreadable')).toBeVisible()
    await expect(page.getByTestId('krile-tag-content')).toHaveValue('{"embeds": [')
    await page.getByTestId('krile-tag-content').fill('{"embeds": [{"title": "Fixed"}]}')

    await expect(page.getByTestId('embed-editor')).toBeVisible()
    await expect(page.getByTestId('tag-preview')).toContainText('Fixed')
})

test('emptied components switch to an empty embed', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/new')
    await page.getByTestId('krile-tag-type').selectOption('COMPONENTS')
    await page.getByRole('tab', {name: 'JSON'}).click()
    await page.getByTestId('json-panel').fill('[{"type": 10, "content": "Gone"}]')
    await page.getByTestId('json-panel').fill('[]')

    await page.getByTestId('krile-tag-type').selectOption('EMBED')

    await expect(page.getByTestId('embed-editor')).toBeVisible()
    await expect(page.getByTestId('krile-tag-content-unreadable')).toHaveCount(0)
})

test('a confirmed switch converts the edits made while the form asked', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/new')
    await page.getByTestId('krile-tag-type').selectOption('EMBED')
    await page.getByRole('tab', {name: 'JSON'}).click()
    await page.getByTestId('json-panel').fill('{"embeds": [{"description": "First", "footer": {"text": "f"}}]}')
    await page.getByTestId('krile-tag-type').selectOption('TEXT')

    await page.getByTestId('json-panel').fill('{"embeds": [{"description": "Later", "footer": {"text": "f"}}]}')
    await page.getByTestId('krile-tag-type-confirm').click()

    await expect(page.getByTestId('krile-tag-content').locator('textarea')).toHaveValue('Later')
})

test('the preview switches between light and dark Discord', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/install')
    const surface = page.getByTestId('tag-preview').locator('.rui-discord-page, .rui-discord-dark, .rui-discord-light').first()
    await expect(surface).toHaveClass(/rui-discord-page/)

    const dark = await page.getByTestId('krile-tag-preview-dark').getAttribute('aria-checked')
    await page.getByTestId('krile-tag-preview-dark').click()

    await expect(surface).toHaveClass(dark === 'true' ? /rui-discord-light/ : /rui-discord-dark/)
})

test('a deleted tag shows its history to restore it from', async ({page}) => {
    const {changes} = await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/install')

    await page.getByTestId('krile-tag-delete').click()
    await page.getByTestId('krile-tag-delete-confirm').click()

    await expect(page.getByTestId('krile-tag-gone')).toBeVisible()
    await expect(page.getByTestId('krile-revision-restore').first()).toBeEnabled()
    expect(changes).toContain('DELETE /api/v1/krile/repositories/7/tags/install ')
})

test('restoring waits until unsaved changes are saved or dropped', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner/krile/7/tags/install')

    await expect(page.getByTestId('krile-revision-restore')).toBeEnabled()
    await page.getByTestId('krile-tag-name').fill('Changed')
    await expect(page.getByTestId('krile-revision-restore')).toBeDisabled()
    await expect(page.getByTestId('krile-history-unsaved')).toBeVisible()
    await page.getByTestId('krile-tag-discard').click()
    await expect(page.getByTestId('krile-tag-name')).toHaveValue('Install')
    await expect(page.getByTestId('krile-revision-restore')).toBeEnabled()
})

test('an owner downloads the repository as git files', async ({page}) => {
    await asKrileOwner(page)
    await page.goto('/owner/krile/7')

    const download = page.waitForEvent('download')
    await page.getByTestId('krile-export').click()

    expect((await download).suggestedFilename()).toBe('krile-docs.zip')
})
