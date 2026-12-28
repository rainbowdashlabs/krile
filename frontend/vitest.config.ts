/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import vue from '@vitejs/plugin-vue'
import {defineConfig} from 'vitest/config'

/**
 * Unit tests of the modules that need no Nuxt app.
 */
export default defineConfig({
    plugins: [vue()],
    test: {
        include: ['src/**/*.test.ts', 'server/**/*.test.ts'],
        environment: 'node',
    },
})
