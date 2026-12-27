<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {type Embed, parseEmbedMessage} from '@rainbowdashlabs/rainbow-ui/discord'
import type {TagDetail} from '~/api/types'

/**
 * A tag as Krile posts it on Discord. A text tag shows its current page, with the pages to switch between when it
 * has several, and its image in an embed as the bot sends it. An embed tag shows the message its JSON describes.
 */
const props = defineProps<{
  tag: TagDetail
}>()

const {t} = useI18n()
const page = ref(1)
const author = computed(() => ({id: 'krile', name: t('app.name'), bot: true}))

const embedMessage = computed(() => props.tag.type === 'EMBED' ? parseEmbedMessage(props.tag.pages[0] ?? '') : null)

const content = computed(() => {
  if (props.tag.type === 'EMBED') return embedMessage.value?.ok ? embedMessage.value.value.content ?? '' : ''
  return props.tag.pages[page.value - 1] ?? ''
})

const embeds = computed<Embed[]>(() => {
  if (props.tag.type === 'EMBED') return embedMessage.value?.ok ? embedMessage.value.value.embeds : []
  return props.tag.image ? [{image: {url: props.tag.image}}] : []
})

watch(() => [props.tag.identifier, props.tag.tagId], () => {
  page.value = 1
})
</script>

<template>
  <div class="space-y-3" data-testid="tag-preview">
    <DiscordSurface>
      <DiscordMessage :author="author">
        <DiscordMarkdown v-if="content" :content="content"/>
        <DiscordEmbed v-for="(embed, index) in embeds" :key="index" :embed="embed"/>
        <ErrorContainer v-if="embedMessage && !embedMessage.ok">{{ t('tag.invalidEmbed') }}</ErrorContainer>
      </DiscordMessage>
    </DiscordSurface>
    <Pagination
        v-if="tag.type === 'TEXT' && tag.pages.length > 1"
        v-model="page"
        :label="t('tag.pages')"
        :page-count="tag.pages.length"
    />
  </div>
</template>
