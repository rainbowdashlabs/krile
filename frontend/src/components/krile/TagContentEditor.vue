<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {
  type ComponentKind,
  type EmbedMessage,
  parseComponents,
  parseEmbedMessage,
  type TopLevelComponent,
} from '@rainbowdashlabs/rainbow-ui/discord'
import {countComponents} from '@rainbowdashlabs/rainbow-ui/discord'
import type {TagType} from '~/api/types'
import {KRILE_ROW} from '~/util/tagContent'

/**
 * The content of an embed or components tag, edited as blocks or as JSON with rainbow-ui's editors, and held as the
 * JSON Krile stores. Only what Krile can show is offered: every block of an embed, and of Components V2 everything but
 * interactive buttons, selects and files. The components of Krile's own row, and of the related tags menu when the tag
 * has related tags, count against Discord's limit. Content that can not be read, such as JSON from before, is shown as
 * it is until it reads again, so nothing is overwritten unseen. Empty blocks leave the content empty.
 *
 * <p>The editors keep blocks that are not complete yet, which reading the stored JSON again would drop, so the content
 * is only read again when it changes from outside the editor, and only an edit in the editor writes it.
 */
const props = defineProps<{
  type: Exclude<TagType, 'TEXT'>
  /** Whether the tag has related tags, which Krile adds a menu for. */
  related: boolean
  error?: string
  /** The reason the backend gives for refusing the content. */
  detail?: string | null
  disabled?: boolean
}>()

const content = defineModel<string>({required: true})

const {t} = useI18n()

const KINDS: readonly ComponentKind[] = ['container', 'textDisplay', 'section', 'thumbnail', 'mediaGallery', 'separator', 'actionRow', 'linkButton']
const RELATED_MENU = 2

const reserved = computed(() => countComponents([KRILE_ROW]) + (props.related ? RELATED_MENU : 0))

function readEmbeds(text: string): EmbedMessage | null {
  if (!text.trim()) return {embeds: []}
  const read = parseEmbedMessage(text)
  return read.ok ? read.value : null
}

function readComponents(text: string): TopLevelComponent[] | null {
  if (!text.trim()) return []
  const read = parseComponents(text)
  return read.ok ? read.value : null
}

function written(value: EmbedMessage | TopLevelComponent[]): string {
  if (Array.isArray(value)) return value.length ? JSON.stringify(value) : ''
  return value.embeds.length || value.content ? JSON.stringify(value) : ''
}

const embeds = shallowRef<EmbedMessage | null>(null)
const components = shallowRef<TopLevelComponent[] | null>(null)
let ownContent: string | null = null

watch([content, () => props.type], ([text, type], previous) => {
  if (text === ownContent && type === previous?.[1]) return
  ownContent = null
  embeds.value = type === 'EMBED' ? readEmbeds(text) : null
  components.value = type === 'COMPONENTS' ? readComponents(text) : null
}, {immediate: true})

function edited(value: EmbedMessage | TopLevelComponent[]) {
  if (Array.isArray(value)) components.value = value
  else embeds.value = value
  ownContent = written(value)
  content.value = ownContent
}

const unreadable = computed(() => props.type === 'EMBED' ? embeds.value === null : components.value === null)
</script>

<template>
  <LabelledField :label="t(type === 'EMBED' ? 'krile.tag.embedContent' : 'krile.tag.componentsContent')" :error="error">
    <fieldset :disabled="disabled" class="contents" data-testid="krile-tag-content-editor">
      <template v-if="unreadable">
        <InfoContainer data-testid="krile-tag-content-unreadable">{{ t('krile.tag.contentUnreadable') }}</InfoContainer>
        <TextAreaInput v-model="content" :rows="16" class="font-mono" data-testid="krile-tag-content"/>
      </template>
      <EmbedEditor v-else-if="embeds" :disabled="disabled" :model-value="embeds" @update:model-value="edited"/>
      <ComponentsEditor v-else-if="components" :disabled="disabled" :model-value="components" :allowed="KINDS" :reserved="reserved" @update:model-value="edited"/>
    </fieldset>
    <MutedText v-if="detail" size="sm" class="font-mono" data-testid="krile-tag-content-detail">{{ detail }}</MutedText>
  </LabelledField>
</template>
