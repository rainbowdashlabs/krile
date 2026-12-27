/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
/**
 * English texts of the web interface.
 */
export default {
    app: {
        name: 'Krile',
    },
    nav: {
        discover: 'Discover',
        manage: 'My servers',
        owner: 'My repositories',
        admin: 'Instance',
        login: 'Log in with Discord',
        main: 'Main navigation',
    },
    footer: {
        docs: 'Documentation',
        invite: 'Add to Discord',
        support: 'Support',
        privacy: 'Privacy',
        tos: 'Terms of service',
    },
    home: {
        title: 'Krile',
        subtitle: 'Tags for your Discord server, kept in a Git repository',
        intro: 'Krile serves tags from Git repositories on your Discord server. Browse public repositories, manage the repositories of your servers and the ones you own.',
        loginFailed: 'The login did not finish. Please try again.',
        invite: 'Add Krile to your server',
        search: 'Search repositories',
        popular: 'Most used',
        random: 'Something new',
        noRepositories: 'No public repositories yet.',
    },
    discover: {
        title: 'Discover',
        subtitle: 'Public repositories and their tags',
        repositories: 'Repositories',
        tags: 'Tags',
        name: 'Search by name',
        category: 'Category',
        language: 'Language',
        platform: 'Platform',
        user: 'User or organisation',
        any: 'Any',
        apply: 'Search',
        noResults: 'Nothing matches this search.',
        pages: 'Result pages',
    },
    manage: {
        title: 'My servers',
        subtitle: 'The servers you administrate',
        empty: 'Server management follows soon.',
    },
    owner: {
        title: 'My repositories',
        subtitle: 'The repositories you own',
        empty: 'Repository management follows soon.',
    },
    admin: {
        title: 'Instance',
        subtitle: 'Settings of this Krile instance',
        empty: 'Instance administration follows soon.',
    },
    error: {
        unavailable: 'Krile cannot be reached right now. Please try again in a moment.',
        notFound: 'Not found',
        notFoundHint: 'This page does not exist, or it was removed.',
        failed: 'Something went wrong',
        failedHint: 'This page could not be shown. Please try again in a moment.',
    },
    browse: {
        tags: 'Tags',
        views: 'Views',
        aliases: 'Aliases',
        loadFailed: 'This could not be loaded. Please try again in a moment.',
    },
    repository: {
        fallbackDescription: '{name}: tags for Discord, served by Krile',
        updated: 'Last update',
        never: 'Not yet',
        use: 'Use on your server',
        source: 'Open on {platform}',
        community: 'Community server',
        owners: 'Owners',
        searchTags: 'Search tags',
        noTags: 'No tags match.',
    },
    tag: {
        fallbackDescription: 'The tag {tag} from {repository}, served by Krile',
        invalidEmbed: 'The embed of this tag is not valid JSON.',
        pages: 'Pages of the tag',
        repository: 'Repository',
        id: 'Tag ID',
        categories: 'Categories',
        authors: 'Authors',
        related: 'Related tags',
        source: 'Edit in Git',
    },
}
