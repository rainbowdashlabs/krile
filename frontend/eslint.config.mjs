/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {rainbowEslint} from '@rainbowdashlabs/rainbow-ui/lint'

/**
 * Lint of the web interface: the kit's preset with the two catalogues and the API below the views.
 */
export default await rainbowEslint({
    catalogues: {de: 'src/i18n/de.ts', en: 'src/i18n/en.ts'},
    layers: [{layer: 'api', above: ['components', 'layouts', 'pages']}],
    ignores: ['.nuxt/**', '.output/**', 'src/api/schema.d.ts', 'e2e/results/**', 'playwright-report/**'],
})
