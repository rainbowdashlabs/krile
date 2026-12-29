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
import type {Cards, TagType} from '~/api/types'
import {KRILE_ROW} from '~/util/tagContent'

/**
 * A tag as Krile posts it on Discord. A text tag shows its current page, with the pages to switch between when it
 * has several, and its image in an embed as the bot sends it. An embed tag shows the message its JSON describes, and a
 * components tag the Components V2 its JSON describes. With `withButtons`, a components tag also shows the row of
 * delete and info buttons Krile adds below it.
 *
 * <p>A text tag shown as a card comes with its cards, as Krile builds them: one per page or step, with the pages to
 * switch between, or one per variant, with the variants to pick from, starting at the one the tag shows first.
 */
const props = defineProps<{
  type: TagType
  /** The pages of a text tag, or the JSON of an embed or components tag as its only entry. */
  pages: readonly string[]
  image?: string | null
  /** The Discord look; `page` follows the page's dark mode. */
  theme?: 'page' | 'light' | 'dark'
  withButtons?: boolean
  /** The cards of a text tag shown as a card; empty or left out for a plain tag. */
  cards?: Cards | null
}>()

const {t} = useI18n()
const page = ref(1)
const variant = ref(0)
const author = computed(() => ({id: 'krile', name: t('app.name'), bot: true}))

const shownCards = computed(() => props.type === 'TEXT' && props.cards?.cards.length ? props.cards : null)
const cardIndex = computed(() => shownCards.value?.variants.length ? variant.value : page.value - 1)
const cardMessage = computed(() => shownCards.value
    ? parseComponents(shownCards.value.cards[cardIndex.value] ?? shownCards.value.cards[0] ?? '')
    : null)
const cardPages = computed(() => shownCards.value && !shownCards.value.variants.length ? shownCards.value.cards.length : 0)

const embedMessage = computed(() => props.type === 'EMBED' ? parseEmbedMessage(props.pages[0] ?? '') : null)

const componentsMessage = computed(() => props.type === 'COMPONENTS' ? parseComponents(props.pages[0] ?? '') : null)
const components = computed<TopLevelComponent[]>(() => {
  if (!componentsMessage.value?.ok) return []
  return props.withButtons ? [...componentsMessage.value.value, KRILE_ROW] : componentsMessage.value.value
})

const content = computed(() => {
  if (props.type === 'COMPONENTS' || shownCards.value) return ''
  if (props.type === 'EMBED') return embedMessage.value?.ok ? embedMessage.value.value.content ?? '' : ''
  return props.pages[page.value - 1] ?? ''
})

const embeds = computed<Embed[]>(() => {
  if (props.type === 'EMBED') return embedMessage.value?.ok ? embedMessage.value.value.embeds : []
  if (props.type === 'COMPONENTS' || shownCards.value) return []
  return props.image ? [{image: {url: props.image}}] : []
})

watch(() => props.pages, pages => {
  if (page.value > pages.length) page.value = 1
})

watch(() => props.cards?.cards.length, count => {
  if (count && page.value > count) page.value = 1
})

watch(() => [props.cards?.variants.join('\n'), props.cards?.firstVariant], () => {
  variant.value = props.cards?.firstVariant ?? 0
}, {immediate: true})
</script>

<template>
  <div class="space-y-3" data-testid="tag-preview">
    <DiscordSurface :theme="theme ?? 'page'">
      <DiscordMessage :author="author">
        <DiscordMarkdown v-if="content" :content="content"/>
        <DiscordEmbed v-for="(embed, index) in embeds" :key="index" :embed="embed"/>
        <ErrorContainer v-if="embedMessage && !embedMessage.ok">{{ t('tag.invalidEmbed') }}</ErrorContainer>
        <DiscordComponents v-if="cardMessage?.ok" :components="cardMessage.value"/>
        <DiscordComponents v-if="componentsMessage?.ok" :components="components"/>
        <ErrorContainer v-else-if="componentsMessage">{{ t('tag.invalidComponents') }}</ErrorContainer>
      </DiscordMessage>
    </DiscordSurface>
    <LabelledField v-if="shownCards?.variants.length" :label="t('tag.variant')">
      <SelectInput v-model="variant" data-testid="tag-preview-variant">
        <option v-for="(name, index) in shownCards.variants" :key="name" :value="index">{{ name }}</option>
      </SelectInput>
    </LabelledField>
    <Pagination
        v-else-if="type === 'TEXT' && (cardPages || pages.length) > 1"
        v-model="page"
        :label="t('tag.pages')"
        :page-count="cardPages || pages.length"
    />
  </div>
</template>
