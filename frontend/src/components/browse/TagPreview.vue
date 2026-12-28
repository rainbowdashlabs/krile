<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {
  DiscordComponents,
  type Embed,
  parseComponents,
  parseEmbedMessage,
  type TopLevelComponent,
} from '@rainbowdashlabs/rainbow-ui/discord'
import type {TagType} from '~/api/types'
import {KRILE_ROW} from '~/util/tagContent'

/**
 * A tag as Krile posts it on Discord. A text tag shows its current page, with the pages to switch between when it
 * has several, and its image in an embed as the bot sends it. An embed tag shows the message its JSON describes, and a
 * components tag the Components V2 its JSON describes. With `withButtons`, a components tag also shows the row of
 * delete and info buttons Krile adds below it.
 */
const props = defineProps<{
  type: TagType
  /** The pages of a text tag, or the JSON of an embed or components tag as its only entry. */
  pages: readonly string[]
  image?: string | null
  /** The Discord look; `page` follows the page's dark mode. */
  theme?: 'page' | 'light' | 'dark'
  withButtons?: boolean
}>()

const {t} = useI18n()
const page = ref(1)
const author = computed(() => ({id: 'krile', name: t('app.name'), bot: true}))

const embedMessage = computed(() => props.type === 'EMBED' ? parseEmbedMessage(props.pages[0] ?? '') : null)

const componentsMessage = computed(() => props.type === 'COMPONENTS' ? parseComponents(props.pages[0] ?? '') : null)
const components = computed<TopLevelComponent[]>(() => {
  if (!componentsMessage.value?.ok) return []
  return props.withButtons ? [...componentsMessage.value.value, KRILE_ROW] : componentsMessage.value.value
})

const content = computed(() => {
  if (props.type === 'COMPONENTS') return ''
  if (props.type === 'EMBED') return embedMessage.value?.ok ? embedMessage.value.value.content ?? '' : ''
  return props.pages[page.value - 1] ?? ''
})

const embeds = computed<Embed[]>(() => {
  if (props.type === 'EMBED') return embedMessage.value?.ok ? embedMessage.value.value.embeds : []
  if (props.type === 'COMPONENTS') return []
  return props.image ? [{image: {url: props.image}}] : []
})

watch(() => props.pages, pages => {
  if (page.value > pages.length) page.value = 1
})
</script>

<template>
  <div class="space-y-3" data-testid="tag-preview">
    <DiscordSurface :theme="theme ?? 'page'">
      <DiscordMessage :author="author">
        <DiscordMarkdown v-if="content" :content="content"/>
        <DiscordEmbed v-for="(embed, index) in embeds" :key="index" :embed="embed"/>
        <ErrorContainer v-if="embedMessage && !embedMessage.ok">{{ t('tag.invalidEmbed') }}</ErrorContainer>
        <DiscordComponents v-if="componentsMessage?.ok" :components="components"/>
        <ErrorContainer v-else-if="componentsMessage">{{ t('tag.invalidComponents') }}</ErrorContainer>
      </DiscordMessage>
    </DiscordSurface>
    <Pagination
        v-if="type === 'TEXT' && pages.length > 1"
        v-model="page"
        :label="t('tag.pages')"
        :page-count="pages.length"
    />
  </div>
</template>
