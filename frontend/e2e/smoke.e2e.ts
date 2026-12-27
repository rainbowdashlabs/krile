/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {expect, test} from '@playwright/test'

test('a protected page sends visitors to the Discord login and back', async ({page}) => {
    await page.route('**/api/v1/auth/me', route => route.fulfill({status: 401, json: {code: 'unauthorized'}}))
    let login: URL | null = null
    await page.route('**/api/v1/auth/discord/start**', route => {
        login = new URL(route.request().url())
        return route.fulfill({status: 200, body: 'login'})
    })

    await page.goto('/manage')

    await expect.poll(() => login?.searchParams.get('state')).toBe('/manage')
})

test('a logged-in user sees their account', async ({page}) => {
    await page.route('**/api/v1/auth/me', route => route.fulfill({
        json: {id: '42', name: 'Nora', avatarUrl: 'https://cdn.example.com/avatar.png', botOwner: false},
    }))
    await page.route('**/api/v1/guilds', route => route.fulfill({json: []}))

    await page.goto('/manage')

    await expect(page.getByText('Krile sees no server where you are an administrator.', {exact: false})).toBeVisible()
    await expect(page.getByTestId('account-menu-trigger')).toBeVisible()
    await expect(page.getByTestId('login')).toHaveCount(0)
})

test('an unreachable backend shows an error instead of a login', async ({page}) => {
    await page.route('**/api/v1/auth/me', route => route.fulfill({status: 502, body: ''}))
    let loginStarted = false
    await page.route('**/api/v1/auth/discord/start**', route => {
        loginStarted = true
        return route.fulfill({status: 200, body: 'login'})
    })

    await page.goto('/manage')

    await expect(page.getByTestId('error-hint')).toHaveText('Krile cannot be reached right now. Please try again in a moment.')
    expect(loginStarted).toBe(false)
})

test('the language can be switched', async ({page}) => {
    await page.route('**/api/v1/auth/me', route => route.fulfill({status: 401, json: {code: 'unauthorized'}}))
    await page.goto('/')
    await expect(page.getByTestId('login')).toHaveText('Log in with Discord')

    await page.getByTestId('locale-switcher-trigger').click()
    await page.getByTestId('locale-de').click()

    await expect(page.getByTestId('login')).toHaveText('Mit Discord anmelden')
})

test('a failed login is shown on the start page', async ({page}) => {
    await page.goto('/?login=failed')

    await expect(page.getByTestId('login-failed')).toBeVisible()
})
