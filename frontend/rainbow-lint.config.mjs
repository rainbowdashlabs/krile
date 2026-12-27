/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
/**
 * The script linters of the kit for the web interface.
 */
export default {
    sources: [{path: 'src', extensions: ['.ts', '.vue']}, {path: 'server', extensions: ['.ts']}],
    icons: {plugins: ['src/plugins/icons.ts'], sources: [{path: 'src', extensions: ['.ts', '.vue']}]},
    headers: true,
    standalone: true,
    apiTypes: {spec: '../src/main/resources/api/openapi.json', target: 'src/api/schema.ts', banner: '/*\n *     SPDX-License-Identifier: AGPL-3.0-only\n *\n *     Copyright (C) RainbowDashLabs and Contributor\n */'},
}
