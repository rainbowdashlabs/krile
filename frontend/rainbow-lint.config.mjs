/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
/**
 * The script linters of the kit for the web interface.
 */
export default {
    sources: [{path: 'src', extensions: ['.ts', '.vue']}, {path: 'server', extensions: ['.ts']}, {path: 'scripts', extensions: ['.mjs']}],
    icons: {plugins: ['src/plugins/icons.ts'], sources: [{path: 'src', extensions: ['.ts', '.vue']}]},
    headers: true,
    standalone: true,
}
