/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {
    ButtonStyle,
    ComponentType,
    type ContentComponent,
    type Embed,
    type EmbedMessage,
    parseComponents,
    parseEmbedMessage,
    type TopLevelComponent,
} from '@rainbowdashlabs/rainbow-ui/discord'
import type {TagType} from '~/api/types'

/**
 * The content of a tag in another type, and whether nothing was lost on the way.
 */
export interface Conversion {
    content: string
    /** The image of a text tag, which only that type has. */
    image: string | null
    complete: boolean
}

const PAGE_BREAK = '<new_page>'
const PAGE_JOIN = `\n${PAGE_BREAK}`

/**
 * The row of delete and info buttons Krile adds below a tag it posts.
 */
export const KRILE_ROW: TopLevelComponent = {
    type: ComponentType.ACTION_ROW,
    components: [
        {type: ComponentType.BUTTON, style: ButtonStyle.SECONDARY, custom_id: 'delete', emoji: {name: '🗑️'}},
        {type: ComponentType.BUTTON, style: ButtonStyle.SECONDARY, custom_id: 'tag_info', emoji: {name: '❔'}},
    ],
}
const SEPARATOR: ContentComponent = {type: ComponentType.SEPARATOR, divider: true, spacing: 1}

/**
 * Converts the content of a tag to another type, keeping what the other type can hold: text becomes the description of
 * an embed or text displays separated where a page broke, an embed becomes a container, and components become text or
 * an embed. Text displays next to each other stay one page; a separator starts the next one. The image of a text tag
 * goes with its first page, and the first image becomes the image of a text tag. A conversion can break a limit of
 * the other type, such as more pages than a message holds embeds; the check of the content shows that.
 * Anything the other type has no place for is dropped, and `complete` is false then, so the form can ask before
 * switching. Content that can not be read converts to nothing, which counts as a loss unless it was empty.
 *
 * @param from    the type the content has
 * @param to      the type it should get
 * @param content the content
 * @param image   the image of a text tag
 */
export function convertContent(from: TagType, to: TagType, content: string, image: string | null = null): Conversion {
    if (from === to) return {content, image, complete: true}
    if (!content.trim() && !image) return {content: '', image: null, complete: true}
    const read = readContent(from, content, image)
    if (!read) return {content: '', image: null, complete: false}
    const written = writeContent(to, read.parts)
    return {...written, complete: read.complete && written.complete}
}

interface Part {
    title?: string
    text?: string
    color?: number
    image?: string
}

function readContent(type: TagType, content: string, image: string | null): {parts: Part[], complete: boolean} | null {
    if (type === 'TEXT') {
        const parts: Part[] = content.split(PAGE_BREAK).map(text => ({text: text.trim() || undefined}))
        if (image) parts[0] = {...parts[0], image}
        return {parts, complete: true}
    }
    if (type === 'EMBED') {
        const message = parseEmbedMessage(content)
        if (!message.ok) return null
        return readEmbeds(message.value)
    }
    const components = parseComponents(content)
    if (!components.ok) return null
    return readComponents(components.value)
}

function readEmbeds(message: EmbedMessage): {parts: Part[], complete: boolean} {
    const parts: Part[] = message.content ? [{text: message.content}] : []
    let complete = true
    for (const embed of message.embeds) {
        const fields = (embed.fields ?? []).map(field => `**${field.name}**\n${field.value}`)
        if (embed.fields?.some(field => field.inline)) complete = false
        parts.push({
            title: embed.title,
            text: [embed.description, ...fields].filter(Boolean).join('\n\n') || undefined,
            color: embed.color,
            image: embed.image?.url,
        })
        if (embed.author || embed.footer || embed.timestamp || embed.thumbnail || embed.url) complete = false
    }
    return {parts, complete}
}

function readComponents(components: readonly TopLevelComponent[]): {parts: Part[], complete: boolean} {
    const parts: Part[] = []
    let complete = true
    let joinsText = false
    for (const component of components) {
        const last = parts.at(-1)
        if (component.type === ComponentType.TEXT_DISPLAY && joinsText && last) {
            last.text = [last.text, component.content].filter(Boolean).join('\n\n')
            continue
        }
        joinsText = component.type === ComponentType.TEXT_DISPLAY
        if (component.type === ComponentType.CONTAINER) {
            const inner = readComponents(component.components)
            const texts = inner.parts.map(part => part.text).filter(Boolean)
            parts.push({
                text: texts.join('\n\n') || undefined,
                color: component.accent_color ?? undefined,
                image: inner.parts.find(part => part.image)?.image,
            })
            complete &&= inner.complete && !component.spoiler && inner.parts.filter(part => part.image).length <= 1
        } else if (component.type === ComponentType.TEXT_DISPLAY) {
            parts.push({text: component.content})
        } else if (component.type === ComponentType.MEDIA_GALLERY) {
            parts.push({image: component.items[0]?.media.url})
            complete &&= component.items.length === 1 && !component.items.some(item => item.description || item.spoiler)
        } else if (component.type !== ComponentType.SEPARATOR) {
            complete = false
        }
    }
    return {parts, complete}
}

function writeContent(type: TagType, parts: readonly Part[]): Conversion {
    if (type === 'TEXT') {
        const texts = parts.map(part => [part.title ? `## ${part.title}` : '', part.text ?? ''].filter(Boolean).join('\n'))
        const images = parts.filter(part => part.image)
        return {
            content: texts.filter(Boolean).join(PAGE_JOIN),
            image: images[0]?.image ?? null,
            complete: images.length <= 1 && parts.every(part => part.color === undefined),
        }
    }
    if (type === 'EMBED') {
        const embeds: Embed[] = parts.map(part => ({
            ...(part.title ? {title: part.title} : {}),
            ...(part.text ? {description: part.text} : {}),
            ...(part.color !== undefined ? {color: part.color} : {}),
            ...(part.image ? {image: {url: part.image}} : {}),
        })).filter(embed => Object.keys(embed).length > 0)
        return {content: JSON.stringify({embeds}), image: null, complete: true}
    }
    const components: TopLevelComponent[] = []
    for (const part of parts) {
        const inner: ContentComponent[] = []
        const text = [part.title ? `## ${part.title}` : '', part.text ?? ''].filter(Boolean).join('\n')
        if (text) inner.push({type: ComponentType.TEXT_DISPLAY, content: text})
        if (part.image) inner.push({type: ComponentType.MEDIA_GALLERY, items: [{media: {url: part.image}}]})
        if (!inner.length) continue
        if (part.color !== undefined || part.image) {
            components.push({type: ComponentType.CONTAINER, components: inner, ...(part.color !== undefined ? {accent_color: part.color} : {})})
        } else {
            if (components.length) components.push(SEPARATOR)
            components.push(...inner)
        }
    }
    return {content: JSON.stringify(components), image: null, complete: true}
}
