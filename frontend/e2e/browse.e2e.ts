/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {expect, test} from '@playwright/test'

test.beforeEach(async ({page}) => {
    await page.route('**/api/v1/auth/me', route => route.fulfill({status: 401, json: {code: 'unauthorized'}}))
})

test('the start page shows the invite and public repositories', async ({page}) => {
    await page.goto('/')

    await expect(page.getByTestId('invite')).toHaveAttribute('href', 'https://discord.com/oauth2/authorize?client_id=1')
    await expect(page.getByTestId('popular').getByTestId('repository-card')).toHaveText(/Krile docs/)

    await page.getByTestId('home-search').locator('input').fill('docs')
    await page.getByTestId('home-search').locator('input').press('Enter')

    await expect(page).toHaveURL(/\/discover\?name=docs$/)
    await expect(page.getByTestId('discover-results').getByTestId('repository-card')).toHaveCount(1)
})

test('the directory searches repositories and tags', async ({page}) => {
    await page.goto('/discover?name=nothing')
    await expect(page.getByText('Nothing matches this search.')).toBeVisible()

    await page.getByRole('tab', {name: 'Tags'}).click()

    await expect(page).toHaveURL(/kind=tags/)
    await expect(page.getByTestId('discover-results').getByTestId('tag-card')).toHaveCount(2)
})

test('a repository page shows its facts and searches its tags', async ({page}) => {
    await page.goto('/repositories/github/krile/docs')

    await expect(page).toHaveTitle('Krile docs · Krile')
    await expect(page.locator('meta[property="og:description"]')).toHaveAttribute('content', 'Tags about Krile itself.')
    await expect(page.getByTestId('repository-owner')).toHaveText('Nora')
    await expect(page.getByTestId('use-repository')).toHaveAttribute('href', '/manage?repository=github:krile/docs')
    await expect(page.getByTestId('repository-tag-list').getByTestId('tag-card')).toHaveCount(2)

    await page.getByTestId('repository-tag-search').locator('input').fill('wel')

    await expect(page.getByTestId('repository-tag-list').getByTestId('tag-card')).toHaveText([/Welcome/])
})

test('an unlisted repository and its tags open but are not indexed', async ({page}) => {
    await page.goto('/repositories/github/krile/secret')

    await expect(page).toHaveTitle('github:krile/secret · Krile')
    await expect(page.locator('meta[name="robots"]')).toHaveAttribute('content', 'noindex')

    await page.getByTestId('repository-tag-list').getByTestId('tag-card').click()

    await expect(page).toHaveURL(/\/repositories\/github\/krile\/secret\/tags\/hidden$/)
    await expect(page.locator('meta[name="robots"]')).toHaveAttribute('content', 'noindex')
})

test('a text tag shows its pages and links its source', async ({page}) => {
    await page.goto('/repositories/github/krile/docs/tags/install')

    await expect(page).toHaveTitle('Install · Krile')
    await expect(page.locator('meta[property="og:title"]')).toHaveAttribute('content', 'Install · Krile docs')
    await expect(page.locator('meta[property="og:description"]')).toHaveAttribute('content', 'Run krile to install.')
    const preview = page.getByTestId('tag-preview')
    await expect(preview).toContainText('Run krile to install.')
    await preview.getByRole('button', {name: '2'}).click()
    await expect(preview).toContainText('Then add a repository.')
    await expect(page.getByTestId('tag-source')).toHaveAttribute('href', 'https://github.com/krile/docs/blob/main/install.md')

    await page.getByTestId('tag-related').getByRole('link', {name: 'Welcome'}).click()

    await expect(page).toHaveURL(/\/repositories\/github\/krile\/docs\/tags\/welcome$/)
    await expect(page.getByTestId('tag-preview')).toContainText('Welcome aboard')
})

test('an unknown repository shows the not found page', async ({page}) => {
    const response = await page.goto('/repositories/github/krile/unknown')

    expect(response?.status()).toBe(404)
    await expect(page.getByTestId('error-hint')).toHaveText('This page does not exist, or it was removed.')
})

test('a failing backend shows that Krile cannot be reached, in the reader\'s language', async ({page}) => {
    await page.context().addCookies([{name: 'i18n_locale', value: 'de', url: test.info().project.use.baseURL ?? ''}])

    const response = await page.goto('/repositories/github/krile/broken')

    expect(response?.status()).toBe(502)
    await expect(page.getByTestId('error-hint')).toHaveText('Krile ist gerade nicht erreichbar. Bitte versuche es gleich noch einmal.')
})

test('a link past the last page returns to the first one', async ({page}) => {
    await page.goto('/discover?name=nothing&page=3')

    await expect(page).toHaveURL(/\/discover\?name=nothing$/)
})

test('a components tag shows its components', async ({page}) => {
    await page.goto('/repositories/github/krile/docs/tags/card')

    const preview = page.getByTestId('tag-preview')
    await expect(preview).toContainText('Getting started')
    await expect(preview.getByRole('link', {name: 'Read the docs'})).toBeVisible()
})
