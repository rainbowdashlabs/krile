/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
/**
 * German texts of the web interface.
 */
export default {
    app: {
        name: 'Krile',
    },
    nav: {
        discover: 'Entdecken',
        manage: 'Meine Server',
        owner: 'Meine Repositories',
        admin: 'Instanz',
        login: 'Mit Discord anmelden',
        main: 'Hauptnavigation',
    },
    footer: {
        docs: 'Dokumentation',
        invite: 'Zu Discord hinzufügen',
        support: 'Support',
        privacy: 'Datenschutz',
        tos: 'Nutzungsbedingungen',
    },
    home: {
        title: 'Krile',
        subtitle: 'Tags für deinen Discord-Server, gepflegt in einem Git-Repository',
        intro: 'Krile stellt Tags aus Git-Repositories auf deinem Discord-Server bereit. Stöbere in öffentlichen Repositories und verwalte die Repositories deiner Server und deine eigenen.',
        loginFailed: 'Die Anmeldung wurde nicht abgeschlossen. Bitte versuche es noch einmal.',
        invite: 'Krile zu deinem Server hinzufügen',
        search: 'Repositories durchsuchen',
        popular: 'Am meisten genutzt',
        random: 'Etwas Neues',
        noRepositories: 'Noch keine öffentlichen Repositories.',
    },
    discover: {
        title: 'Entdecken',
        subtitle: 'Öffentliche Repositories und ihre Tags',
        repositories: 'Repositories',
        tags: 'Tags',
        name: 'Nach Namen suchen',
        category: 'Kategorie',
        language: 'Sprache',
        platform: 'Plattform',
        user: 'Nutzer oder Organisation',
        any: 'Alle',
        apply: 'Suchen',
        noResults: 'Zu dieser Suche passt nichts.',
        pages: 'Ergebnisseiten',
    },
    manage: {
        title: 'Meine Server',
        subtitle: 'Die Server, die du administrierst',
        empty: 'Die Verwaltung der Server folgt bald.',
    },
    owner: {
        title: 'Meine Repositories',
        subtitle: 'Die Repositories, die dir gehören',
        empty: 'Die Verwaltung der Repositories folgt bald.',
    },
    admin: {
        title: 'Instanz',
        subtitle: 'Einstellungen dieser Krile-Instanz',
        empty: 'Die Verwaltung der Instanz folgt bald.',
    },
    error: {
        unavailable: 'Krile ist gerade nicht erreichbar. Bitte versuche es gleich noch einmal.',
        notFound: 'Nicht gefunden',
        notFoundHint: 'Diese Seite gibt es nicht, oder sie wurde entfernt.',
        failed: 'Etwas ist schiefgelaufen',
        failedHint: 'Diese Seite konnte nicht angezeigt werden. Bitte versuche es gleich noch einmal.',
    },
    browse: {
        tags: 'Tags',
        views: 'Aufrufe',
        aliases: 'Aliase',
        loadFailed: 'Das konnte nicht geladen werden. Bitte versuche es gleich noch einmal.',
    },
    repository: {
        fallbackDescription: '{name}: Tags für Discord, bereitgestellt von Krile',
        updated: 'Letzte Aktualisierung',
        never: 'Noch nicht',
        use: 'Auf deinem Server nutzen',
        source: 'Auf {platform} öffnen',
        community: 'Community-Server',
        owners: 'Besitzer',
        searchTags: 'Tags durchsuchen',
        noTags: 'Keine Tags passen.',
    },
    tag: {
        fallbackDescription: 'Der Tag {tag} aus {repository}, bereitgestellt von Krile',
        invalidEmbed: 'Das Embed dieses Tags ist kein gültiges JSON.',
        pages: 'Seiten des Tags',
        repository: 'Repository',
        id: 'Tag-ID',
        categories: 'Kategorien',
        authors: 'Autoren',
        related: 'Verwandte Tags',
        source: 'In Git bearbeiten',
    },
}
