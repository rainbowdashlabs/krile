/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {defineConfig, devices} from '@playwright/test'

/**
 * Smoke tests of the built web interface. A stand-in backend serves the data of the public pages, which load on the
 * server; each test stubs the requests the browser makes beyond that. Browsers come from the repository's nix shell, or
 * on CI from `playwright install`. The HTML report goes to `e2e/report`.
 */
const port = Number(process.env.E2E_PORT ?? 3123)
const backendPort = Number(process.env.E2E_BACKEND_PORT ?? 3124)

export default defineConfig({
    testDir: './e2e',
    outputDir: './e2e/results',
    reporter: [['list'], ['html', {outputFolder: './e2e/report', open: 'never'}]],
    testMatch: /.*\.e2e\.ts/,
    forbidOnly: !!process.env.CI,
    use: {baseURL: `http://127.0.0.1:${port}`},
    projects: [{name: 'chromium', use: {...devices['Desktop Chrome']}}],
    webServer: [
        {
            command: 'node e2e/stub-backend.mjs',
            port: backendPort,
            env: {STUB_PORT: String(backendPort)},
            reuseExistingServer: false,
        },
        {
            command: 'node .output/server/index.mjs',
            url: `http://127.0.0.1:${port}`,
            env: {PORT: String(port), HOST: '127.0.0.1', NUXT_BACKEND_URL: `http://127.0.0.1:${backendPort}`},
            reuseExistingServer: false,
        },
    ],
})
