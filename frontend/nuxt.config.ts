/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {KRILE_THEME} from './src/theme/krile'

/**
 * The web interface of Krile. Public pages render on the server so they can be indexed and previewed; the areas
 * behind a login render in the browser. Every `/api` request goes to the backend through
 * `server/middleware/backend-proxy.ts`, which reads the backend address at runtime.
 */
export default defineNuxtConfig({
    compatibilityDate: '2026-12-01',
    srcDir: 'src/',
    modules: ['@nuxtjs/i18n', '@rainbowdashlabs/rainbow-ui/nuxt'],
    runtimeConfig: {
        backendUrl: 'http://localhost:8080',
    },
    i18n: {
        strategy: 'no_prefix',
        defaultLocale: 'en',
        langDir: '.',
        restructureDir: 'src/i18n',
        locales: [
            {code: 'de', language: 'de-DE', name: 'Deutsch', file: 'de.ts'},
            {code: 'en', language: 'en', name: 'English', file: 'en.ts'},
        ],
        detectBrowserLanguage: {useCookie: true, cookieKey: 'i18n_locale', fallbackLocale: 'en'},
    },
    rainbowUi: {
        theme: {endpoint: '/api/v1/theme', policy: {}, themes: {krile: KRILE_THEME}},
    },
    routeRules: {
        '/manage/**': {ssr: false},
        '/owner/**': {ssr: false},
        '/admin/**': {ssr: false},
        '/editor': {ssr: false},
    },
    typescript: {strict: true},
    devtools: {enabled: false},
    vite: {server: {allowedHosts: ['.trycloudflare.com']}},
})
