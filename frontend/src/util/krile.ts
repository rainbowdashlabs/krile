/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {isAxiosError} from 'axios'
import {createTwoFilesPatch} from 'diff'
import type {
    ApiError, KrileRepositorySettings, KrileTagInput, ProposalKind, ProposalStatus, TagType,
} from '~/api/types'
import {refusalCodeOf, refusalTextKey} from './manage'

const FIELD_RULE_TEXTS: Readonly<Record<string, string>> = {
    'required': 'krile.field.required',
    'too-long': 'krile.field.tooLong',
    'too-many': 'krile.field.tooMany',
    'invalid-format': 'krile.field.invalidFormat',
    'duplicate': 'krile.field.duplicate',
    'taken': 'krile.field.taken',
    'unknown-tag': 'krile.field.unknownTag',
    'self': 'krile.field.self',
    'not-https': 'krile.field.notHttps',
    'invalid-embed': 'krile.field.invalidEmbed',
    'invalid-components': 'krile.field.invalidComponents',
    'immutable': 'krile.field.immutable',
    'needs-card': 'krile.field.needsCard',
    'not-with-image': 'krile.field.notWithImage',
    'steps': 'krile.field.steps',
    'variants': 'krile.field.variants',
    'not-with-variants': 'krile.field.notWithVariants',
    'unknown-variant': 'krile.field.unknownVariant',
    'text-only': 'krile.field.textOnly',
    'meta-line': 'krile.field.metaLine',
}

/**
 * The broken rule of each field, by the path of the field such as `name` or `aliases.2`.
 */
export type FieldErrors = Readonly<Record<string, string>>

/**
 * Whether an identifier names a repository that lives on Krile rather than in Git.
 *
 * @param identifier the identifier, such as `krile:docs/faq`
 * @returns true for a repository on Krile
 */
export function isKrileIdentifier(identifier: string): boolean {
    return identifier.startsWith('krile:')
}

/**
 * The settings of a new repository. The backend makes the creating user its owner.
 *
 * @returns the settings
 */
export function newSettings(): KrileRepositorySettings {
    return {
        name: null, description: null, visibility: 'UNLISTED', language: null, guild: null, invite: null,
        categories: [], owners: [],
    }
}

/**
 * An empty text tag.
 *
 * @returns the tag
 */
export function newTag(): KrileTagInput {
    return {
        id: '', name: '', aliases: [], categories: [], type: 'TEXT', image: null, enhanceMarkdown: true, related: [],
        content: '', layout: null, accent: null, images: [], thumbnail: null, steps: false,
        defaultVariant: null,
    }
}

/**
 * The broken rules a refused save listed, if it was refused for its fields.
 *
 * @param error what the request threw
 * @returns the broken rules, or null for any other failure
 */
export function fieldErrorsOf(error: unknown): FieldErrors | null {
    if (!isAxiosError(error)) return null
    const body = error.response?.data as Partial<ApiError> | undefined
    return body?.code === 'invalid-fields' && body.fields ? body.fields : null
}

/**
 * The broken rules of the fields below a path, by what follows the path, such as the entries of a list.
 *
 * @param errors the broken rules of a form
 * @param path the path, such as `settings.` or `aliases.`
 * @returns the broken rules below it
 */
export function errorsBelow(errors: FieldErrors, path: string): FieldErrors {
    return Object.fromEntries(Object.entries(errors)
        .filter(([field]) => field.startsWith(path))
        .map(([field, rule]) => [field.slice(path.length), rule]))
}

/**
 * The text key that explains a broken rule, with a general one for a rule the interface does not know.
 *
 * @param rule the id of the rule
 * @returns the text key
 */
export function fieldRuleKey(rule: string): string {
    return FIELD_RULE_TEXTS[rule] ?? 'krile.field.invalid'
}

/**
 * The text key for a number of pages, with the count as its `count` value.
 *
 * @param count how many pages
 * @returns the text key
 */
export function pageCountKey(count: number): string {
    return count === 1 ? 'krile.tag.pageOne' : 'krile.tag.pageMany'
}

/**
 * The first broken rule of a list field, of the list itself or of one of its entries.
 *
 * @param errors the broken rules of a form
 * @param field the path of the list, such as `aliases`
 * @returns the rule and the position of the entry, or null when the list keeps every rule
 */
export function listError(errors: FieldErrors, field: string): { rule: string, entry: number | null } | null {
    const own = errors[field]
    if (own) return {rule: own, entry: null}
    const entries = Object.entries(errorsBelow(errors, field + '.'))
        .map(([index, rule]) => ({rule, entry: Number(index)}))
        .filter(entry => Number.isInteger(entry.entry))
        .sort((a, b) => a.entry - b.entry)
    return entries[0] ?? null
}

/**
 * The text that explains the first broken rule of a field, or of one of its entries for a list.
 *
 * @param t the translate function
 * @param errors the broken rules of a form
 * @param field the path of the field
 * @returns the text, or undefined when the field keeps every rule
 */
export function fieldMessage(
    t: (key: string, values?: Record<string, unknown>) => string, errors: FieldErrors, field: string,
): string | undefined {
    const broken = listError(errors, field)
    if (!broken) return undefined
    const message = t(fieldRuleKey(broken.rule))
    return broken.entry === null ? message : t('krile.field.entry', {entry: broken.entry + 1, message})
}

/**
 * A text and the values it takes.
 */
export interface FailureText {
    key: string
    values?: Record<string, unknown>
}

/**
 * What a form shows of a refused request. Broken rules go next to the fields; a broken rule of a field the form does not
 * show, and any other refusal, needs a text of its own as well.
 *
 * @param failure the error the request failed with
 * @param shown whether the form shows the field with the given path
 * @param label the name of a field as readers know it
 * @returns the broken rules to mark at the fields and the text to show beyond them, if any
 */
export function formFailure(
    failure: unknown, shown: (field: string) => boolean = () => true, label: (field: string) => string = field => field,
): { fields: FieldErrors, text: FailureText | null } {
    const fields = fieldErrorsOf(failure)
    if (!fields) return {fields: {}, text: {key: refusalTextKey(refusalCodeOf(failure))}}
    const hidden = [...new Set(Object.keys(fields).filter(field => !shown(field)).map(label))]
    if (hidden.length === 0) return {fields, text: null}
    return {fields, text: {key: 'krile.field.notShown', values: {fields: hidden.join(', ')}}}
}

const FIELD_LABELS: Readonly<Record<string, string>> = {
    image: 'krile.tag.image',
    enhanceMarkdown: 'krile.tag.enhanceMarkdown',
    layout: 'krile.tag.layout',
    accent: 'krile.tag.accent',
    images: 'krile.tag.images',
    thumbnail: 'krile.tag.thumbnail',
    steps: 'krile.tag.steps',
    defaultVariant: 'krile.tag.defaultVariant',
    owners: 'krile.owners.title',
}

/**
 * The text key of the label of a field a form may leave out, by the last part of its path that has a label, so a
 * part of an entry such as `images.2.url` is named by its list.
 *
 * @param field the path of the field, such as `settings.owners.0`
 * @returns the text key, or null when the field has no label of its own
 */
export function fieldLabelKey(field: string): string | null {
    const name = field.split('.').reverse().find(part => Object.hasOwn(FIELD_LABELS, part))
    return name ? FIELD_LABELS[name] ?? null : null
}

const SETTINGS_FIELDS = ['name', 'description', 'visibility', 'language', 'categories', 'guild', 'invite']
const TAG_FIELDS = ['id', 'name', 'aliases', 'categories', 'related', 'type', 'content']
const TEXT_TAG_FIELDS = [
    ...TAG_FIELDS, 'image', 'enhanceMarkdown', 'layout', 'accent', 'images', 'thumbnail', 'steps', 'defaultVariant',
]

function topField(path: string, prefix: string): string | null {
    if (!path.startsWith(prefix)) return null
    return path.slice(prefix.length).split('.')[0] ?? null
}

/**
 * Whether the settings form shows a field.
 *
 * @param prefix what precedes the names of the settings in the paths, such as `settings.`
 * @param owners whether the owners are shown next to the settings
 * @returns a check of a field path
 */
export function settingsFieldShown(prefix = '', owners = false): (field: string) => boolean {
    const fields = owners ? [...SETTINGS_FIELDS, 'owners'] : SETTINGS_FIELDS
    return field => fields.includes(topField(field, prefix) ?? '')
}

/**
 * Whether the tag form shows a field, which depends on the type of the tag.
 *
 * @param type the type of the tag
 * @returns a check of a field path
 */
export function tagFieldShown(type: TagType): (field: string) => boolean {
    const fields = type === 'TEXT' ? TEXT_TAG_FIELDS : TAG_FIELDS
    return field => fields.includes(topField(field, '') ?? '')
}

/**
 * A tag as plain lines, its settings first and its content last, so two revisions can be compared line by line.
 *
 * @param tag the tag
 * @returns the lines
 */
export function tagText(tag: KrileTagInput): string {
    const list = (values: readonly string[]) => values.length ? values.join(', ') : '-'
    return [
        'id: ' + tag.id,
        'name: ' + tag.name,
        'aliases: ' + list(tag.aliases),
        'categories: ' + list(tag.categories),
        'related: ' + list(tag.related),
        'type: ' + tag.type,
        'image: ' + (tag.image ?? '-'),
        'enhanceMarkdown: ' + String(tag.enhanceMarkdown ?? true),
        'layout: ' + (tag.layout ?? '-'),
        'accent: ' + (tag.accent ?? '-'),
        'images: ' + list(tag.images.map(image => image.description ? `${image.url} (${image.description})` : image.url)),
        'thumbnail: ' + (tag.thumbnail ?? '-'),
        'steps: ' + String(tag.steps ?? false),
        'defaultVariant: ' + (tag.defaultVariant ?? '-'),
        '',
        tag.content,
        '',
    ].join('\n')
}

/**
 * The changes from one revision of a tag to another, as the patch `DiffView` shows.
 *
 * @param before the earlier revision, or null when the tag was new
 * @param after the later revision, or null when the tag is deleted
 * @returns the patch
 */
export function tagPatch(before: KrileTagInput | null, after: KrileTagInput | null): string {
    return createTwoFilesPatch(
        'before', 'after', before ? tagText(before) : '', after ? tagText(after) : '', '', '', {context: 3})
}

/**
 * Whether the proposal form shows a field: its message, and the tag's fields below `tag.` as the tag form shows them.
 *
 * @param type the type of the proposed tag
 * @returns a check of a field path
 */
export function proposalFieldShown(type: TagType): (field: string) => boolean {
    const tagShown = tagFieldShown(type)
    return field => field === 'message' || (field.startsWith('tag.') && tagShown(field.slice('tag.'.length)))
}

const PROPOSAL_KIND_TEXTS: Readonly<Record<ProposalKind, string>> = {
    CREATE: 'proposals.kind.create',
    UPDATE: 'proposals.kind.update',
    DELETE: 'proposals.kind.delete',
}

const PROPOSAL_STATUS_TEXTS: Readonly<Record<ProposalStatus, string>> = {
    OPEN: 'proposals.status.open',
    ACCEPTED: 'proposals.status.accepted',
    REJECTED: 'proposals.status.rejected',
    WITHDRAWN: 'proposals.status.withdrawn',
}

/**
 * The text key naming what a proposal does, with the tag as its `tag` value.
 *
 * @param kind what the proposal does
 * @returns the text key
 */
export function proposalKindKey(kind: ProposalKind): string {
    return PROPOSAL_KIND_TEXTS[kind]
}

/**
 * The text key naming where a proposal stands.
 *
 * @param status where it stands
 * @returns the text key
 */
export function proposalStatusKey(status: ProposalStatus): string {
    return PROPOSAL_STATUS_TEXTS[status]
}

/**
 * The address of the page that proposes a change to a tag of a repository on Krile.
 *
 * @param identifier the identifier of the repository
 * @param kind what the proposal does
 * @param tag the id of the tag to change or delete
 * @returns the address
 */
export function proposalRoute(identifier: string, kind: ProposalKind, tag?: string): string {
    const query = new URLSearchParams({identifier, kind})
    if (tag) query.set('tag', tag)
    return `/owner/proposals/new?${query.toString()}`
}
