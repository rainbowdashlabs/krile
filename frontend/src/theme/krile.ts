/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import type {ThemeDefinition} from '@rainbowdashlabs/rainbow-ui/theme'

/**
 * Krile's own theme: crimson as the main colour, royal blue beside it, dark gold for highlights,
 * on warm white in light mode and deep navy in dark mode. Error is an orange red so it does not
 * read as the main colour.
 */
export const KRILE_THEME: ThemeDefinition = {
    label: 'Krile',
    colors: {
        light: {
            primary: '#B3202A',
            primaryAccent: '#7E1219',
            secondary: '#1F4FA3',
            secondaryAccent: '#133578',
            info: '#A8841F',
            infoAccent: '#7F6114',
            success: '#2E8B57',
            error: '#D9541E',
        },
        dark: {
            primary: '#E0434C',
            primaryAccent: '#B3202A',
            secondary: '#4F7FD6',
            secondaryAccent: '#2F5DB0',
            info: '#C9A33A',
            infoAccent: '#A8841F',
            success: '#40B070',
            error: '#FF7A45',
        },
        bgLight: '#F7F5F0',
        bgLightAccent: '#E3DED3',
        bgDark: '#141B2D',
        bgDarkAccent: '#0D1322',
    },
    supportedFeels: ['ROUNDED', 'CORNERS'],
}
