/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {expect, type Page, test} from '@playwright/test'

async function anonymous(page: Page) {
    const checks: string[] = []
    await page.route('**/api/v1/auth/me', route => route.fulfill({status: 401, json: {code: 'unauthorized'}}))
    await page.route(url => url.pathname === '/api/v1/preview', route => {
        const body = route.request().postData() ?? ''
        checks.push(body)
        const input = route.request().postDataJSON() as {type: string, content: string}
        return route.fulfill({json: {
            pages: input.type === 'TEXT' ? input.content.split('<new_page>') : [],
            message: null, errors: {}, detail: null,
        }})
    })
    return checks
}

test('a tag is written without logging in and copied as a tag file', async ({page, context}) => {
    await context.grantPermissions(['clipboard-read', 'clipboard-write'])
    const checks = await anonymous(page)
    await page.goto('/editor')

    await page.getByTestId('krile-tag-id').fill('faq')
    await page.getByTestId('krile-tag-content').locator('textarea').fill('Ask here.<new_page>Or there.')

    await expect(page.getByTestId('tag-preview')).toContainText('Ask here.')
    expect(checks.at(-1)).toContain('"TEXT"')
    await expect(page.getByTestId('editor-file')).toContainText('id: "faq"')
    await page.getByTestId('editor-copy').click()
    await expect(page.getByText('faq.md was copied.')).toBeVisible()
    expect(await page.evaluate(() => navigator.clipboard.readText())).toBe('---\nid: "faq"\ntype: "TEXT"\n---\nAsk here.<new_page>Or there.\n')
})

test('a git tag opens in the editor as Krile shows it', async ({page}) => {
    await anonymous(page)
    await page.goto('/repositories/github/krile/docs/tags/install')

    await page.getByTestId('tag-open-editor').click()

    await expect(page).toHaveURL(/\/editor\?repository=github(:|%3A)krile(\/|%2F)docs&tag=install$/)
    await expect(page.getByTestId('krile-tag-name')).toHaveValue('Install')
    await expect(page.getByTestId('krile-tag-content').locator('textarea'))
        .toHaveValue('Run **krile** to install.\n<new_page>Then add a repository.')
    await expect(page.getByTestId('editor-file')).toContainText('enhanceMarkdown: false')
    await expect(page.getByTestId('editor-file')).toContainText('related: ["welcome"]')
})

test('the editor marks what the import of the file would drop', async ({page}) => {
    await anonymous(page)
    await page.goto('/editor')

    await page.getByTestId('krile-tag-content').locator('textarea').fill('Above\n---\nBelow')

    await expect(page.getByText('A line of only --- ends the meta in a tag file')).toBeVisible()
})

test('an opened tag is left for a new one from the header', async ({page}) => {
    await anonymous(page)
    await page.goto('/editor?repository=github:krile/docs&tag=install')
    await expect(page.getByTestId('krile-tag-name')).toHaveValue('Install')
    await expect(page.locator('meta[name="robots"]')).toHaveAttribute('content', 'noindex')

    await page.getByRole('navigation', {name: 'Main navigation'}).getByRole('link', {name: 'Editor'}).click()

    await expect(page).toHaveURL(/\/editor$/)
    await expect(page.getByTestId('krile-tag-name')).toHaveValue('')
})

test('a tag that can not be loaded leaves an empty editor', async ({page}) => {
    await anonymous(page)
    await page.goto('/editor?repository=github:krile/docs&tag=unknown')

    await expect(page.getByTestId('editor-load-failed')).toBeVisible()
    await expect(page.getByTestId('krile-tag-form')).toBeVisible()
})
