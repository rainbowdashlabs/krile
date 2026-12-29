/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

const FENCE = /^\s*```[^`]*$/
const OPEN = /^\s*<variant\s+name\s*=\s*"([^"]*)"\s*>\s*$/

/**
 * The names of the variants a text marks with `<variant name="…">` lines, in their order, as the backend reads them:
 * lines inside code blocks are no markers. Whether the markers keep every rule is left to the backend's check.
 *
 * @param content the markdown of a text tag
 * @returns the names, without duplicates and blank names
 */
export function variantNames(content: string): string[] {
    const names: string[] = []
    let code = false
    for (const line of content.split('\n')) {
        if (FENCE.test(line)) {
            code = !code
            continue
        }
        if (code) continue
        const name = OPEN.exec(line)?.[1]?.trim()
        if (name && !names.some(known => known.toLowerCase() === name.toLowerCase())) names.push(name)
    }
    return names
}
