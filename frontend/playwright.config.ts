/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {defineConfig, devices} from '@playwright/test'

/**
 * Smoke tests of the built web interface. The server runs without a backend; each test stubs the API requests the
 * browser makes. Browsers come from the nix shell of this directory.
 */
const port = Number(process.env.E2E_PORT ?? 3123)

export default defineConfig({
    testDir: './e2e',
    outputDir: './e2e/results',
    testMatch: /.*\.e2e\.ts/,
    use: {baseURL: `http://127.0.0.1:${port}`},
    projects: [{name: 'chromium', use: {...devices['Desktop Chrome']}}],
    webServer: {
        command: 'node .output/server/index.mjs',
        url: `http://127.0.0.1:${port}`,
        env: {PORT: String(port), HOST: '127.0.0.1', NUXT_BACKEND_URL: 'http://127.0.0.1:9'},
        reuseExistingServer: false,
    },
})
