<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {useTheme} from '@rainbowdashlabs/rainbow-ui'
import {useDebounceFn} from '@vueuse/core'
import type {Cards, KrileTagEntry, KrileTagInput, KrileTagPreview, TagType} from '~/api/types'
import {type FieldErrors, fieldMessage, pageCountKey} from '~/util/krile'
import {convertContent} from '~/util/tagContent'
import {variantNames} from '~/util/variants'

/**
 * The fields of a tag on Krile with a preview of it as Discord shows it. The backend checks the tag for the preview as
 * a save would, so a text tag shows the very pages Discord gets, and no preview while a rule is broken. An embed or
 * components tag is edited as blocks or as JSON, shows what it holds at once, and the backend checks it while it is
 * written; a components tag is shown with the row of buttons Krile adds. Only the answer to the latest preview request
 * is shown.
 *
 * <p>Without a repository, as in the editor for tags kept in git, every type is checked by the public preview, and
 * related tags are typed as ids instead of picked from the repository's tags.
 *
 * <p>Switching the type converts what the other type can hold, and asks first when something would be dropped; the
 * content is converted as it is when the switch is confirmed, with the edits made while the form asked. The
 * preview follows the page's dark mode until the Discord look is switched on the preview itself.
 *
 * <p>A text tag can be a card, with an accent colour, a gallery, a thumbnail, steps and variants; the preview then
 * shows the cards as the bot builds them. Variants are written in the content with their markers, and the form lists
 * the variants it finds to pick the one shown first.
 */
const props = defineProps<{
  /** Where the preview of the tag is requested, which checks it for the repository it belongs to; none without one. */
  previewPath?: string
  errors: FieldErrors
  /** The other tags of the repository, for the related tags; none without a repository. */
  tags?: readonly Pick<KrileTagEntry, 'id' | 'name' | 'deleted'>[]
  /** Whether the id is fixed, as it is once the tag exists. */
  idLocked?: boolean
  disabled?: boolean
}>()

const tag = defineModel<KrileTagInput>({required: true})

const {t, locale} = useI18n()
const {client} = useManageApi()

function field<K extends keyof KrileTagInput>(key: K) {
  return computed({
    get: () => tag.value[key],
    set: (value: KrileTagInput[K]) => {
      tag.value = {...tag.value, [key]: value}
    },
  })
}

const id = field('id')
const name = field('name')
const aliases = field('aliases')
const categories = field('categories')
const related = field('related')
const pendingType = ref<TagType | null>(null)

function convertTo(value: TagType) {
  return convertContent(tag.value.type, value, tag.value.content, tag.value.image ?? null)
}

function switchType(value: TagType) {
  const conversion = convertTo(value)
  pendingType.value = null
  const text = value === 'TEXT'
  tag.value = {
    ...tag.value,
    type: value,
    content: conversion.content,
    image: text ? conversion.image : null,
    layout: text ? tag.value.layout : null,
    accent: text ? tag.value.accent : null,
    images: text ? tag.value.images : [],
    thumbnail: text ? tag.value.thumbnail : null,
    steps: text ? tag.value.steps : false,
    defaultVariant: text ? tag.value.defaultVariant : null,
  }
}

const type = computed(() => tag.value.type)
const selectedType = computed({
  get: () => pendingType.value ?? tag.value.type,
  set: (value: TagType) => {
    if (value === tag.value.type) {
      pendingType.value = null
      return
    }
    if (convertTo(value).complete) switchType(value)
    else pendingType.value = value
  },
})

const {dark: pageDark} = useTheme()
const chosenDark = ref<boolean | null>(null)
const previewDark = computed({
  get: () => chosenDark.value ?? pageDark.value,
  set: (value: boolean) => {
    chosenDark.value = value
  },
})
const previewTheme = computed(() => chosenDark.value === null ? 'page' : chosenDark.value ? 'dark' : 'light')
const content = field('content')
const enhanceMarkdown = computed({
  get: () => tag.value.enhanceMarkdown ?? true,
  set: (value: boolean) => {
    tag.value = {...tag.value, enhanceMarkdown: value}
  },
})
const image = computed({
  get: () => tag.value.image ?? '',
  set: (value: string) => {
    tag.value = {...tag.value, image: value.trim() ? value : null}
  },
})

const card = computed({
  get: () => tag.value.layout === 'CARD',
  set: (value: boolean) => {
    tag.value = {...tag.value, layout: value ? 'CARD' : null}
  },
})
const accent = computed({
  get: () => tag.value.accent ?? '',
  set: (value: string) => {
    tag.value = {...tag.value, accent: value.trim() ? value.trim() : null}
  },
})
const accentPicker = computed({
  get: () => /^#[0-9a-f]{6}$/i.test(accent.value) ? accent.value : '#5865f2',
  set: (value: string) => {
    accent.value = value
  },
})
const images = field('images')
const thumbnail = computed({
  get: () => tag.value.thumbnail ?? '',
  set: (value: string) => {
    tag.value = {...tag.value, thumbnail: value.trim() || null}
  },
})
const steps = computed({
  get: () => tag.value.steps ?? false,
  set: (value: boolean) => {
    tag.value = {...tag.value, steps: value}
  },
})
const defaultVariant = computed({
  get: () => tag.value.defaultVariant ?? '',
  set: (value: string) => {
    tag.value = {...tag.value, defaultVariant: value || null}
  },
})
const variants = computed(() => tag.value.type === 'TEXT' ? variantNames(tag.value.content) : [])

const relatedOptions = computed(() => (props.tags ?? [])
    .filter(entry => !entry.deleted && entry.id !== tag.value.id)
    .map(entry => ({value: entry.id, label: entry.name === entry.id ? entry.id : `${entry.name} (${entry.id})`})))

const TYPES: Readonly<Record<TagType, string>> = {
  TEXT: 'krile.tag.text',
  EMBED: 'krile.tag.embed',
  COMPONENTS: 'krile.tag.components',
}

const pages = ref<string[] | null>(null)
const cards = ref<Cards | null>(null)
let latestPreview = 0

const refreshPreview = useDebounceFn(async (input: KrileTagInput) => {
  const request = ++latestPreview
  if (input.type !== 'TEXT') {
    pages.value = input.content.trim() ? [input.content] : null
    cards.value = null
    return
  }
  if (!props.previewPath) return
  try {
    const {data} = await client.post<KrileTagPreview>(props.previewPath, input, {params: {language: locale.value}})
    if (request !== latestPreview) return
    pages.value = data.pages
    cards.value = data.cards
  } catch {
    if (request !== latestPreview) return
    pages.value = null
    cards.value = null
  }
}, 400)

watch(tag, input => {
  void refreshPreview(input)
}, {immediate: true, deep: true})

const {checked} = useTagCheck(() => (tag.value.type === 'TEXT' && props.previewPath) || !tag.value.content.trim()
    ? null
    : {
        type: tag.value.type,
        content: tag.value.content,
        enhanceMarkdown: tag.value.enhanceMarkdown ?? true,
        related: tag.value.related.length > 0,
        ...(tag.value.type === 'TEXT'
          ? {
              image: tag.value.image,
              layout: tag.value.layout,
              accent: tag.value.accent,
              images: tag.value.images,
              thumbnail: tag.value.thumbnail,
              steps: tag.value.steps,
              defaultVariant: tag.value.defaultVariant,
            }
          : {}),
      })

const shownPages = computed(() => {
  if (props.previewPath || tag.value.type !== 'TEXT') return pages.value
  const result = checked.value
  return result?.pages.length && !Object.keys(result.errors).length ? result.pages : null
})

const shownCards = computed(() => props.previewPath ? cards.value : checked.value?.cards ?? null)

/**
 * The broken rules to mark: those of the last save, and those of the public check while it runs, which it does for
 * every tag without a repository and for embed and components tags with one.
 */
const shownErrors = computed<FieldErrors>(() => ({...checked.value?.errors, ...props.errors}))

function error(path: string): string | undefined {
  return fieldMessage(t, shownErrors.value, path)
}

const contentError = computed(() => error('content'))
const blockType = computed(() => tag.value.type === 'TEXT' ? null : tag.value.type)
const contentDetail = computed(() => props.errors.content ? null : checked.value?.detail ?? null)
</script>

<template>
  <div class="grid gap-6 lg:grid-cols-2" data-testid="krile-tag-form">
    <div class="space-y-4">
      <LabelledField :label="t('krile.tag.id')" :help="idLocked ? undefined : t('krile.tag.idHelp')" :error="error('id')">
        <TextInput v-model="id" :disabled="disabled || idLocked" autocomplete="off" data-testid="krile-tag-id"/>
      </LabelledField>
      <LabelledField :label="t('krile.tag.name')" :error="error('name')">
        <TextInput v-model="name" :disabled="disabled" data-testid="krile-tag-name"/>
      </LabelledField>
      <LabelledField :label="t('krile.tag.aliases')" hint :error="error('aliases')">
        <TagPicker v-model="aliases" :disabled="disabled"/>
      </LabelledField>
      <LabelledField :label="t('krile.tag.categories')" hint :error="error('categories')">
        <TagPicker v-model="categories" :disabled="disabled"/>
      </LabelledField>
      <fieldset :disabled="disabled" class="contents">
        <LabelledField :label="t('krile.tag.related')" hint :help="t('krile.tag.relatedHelp')" :error="error('related')">
          <MultiSelectInput v-if="tags" v-model="related" :options="relatedOptions" :placeholder="t('krile.tag.relatedPick')"/>
          <TagPicker v-else v-model="related" :placeholder="t('krile.tag.relatedPick')"/>
        </LabelledField>
      </fieldset>
      <LabelledField :label="t('krile.tag.type')" :error="error('type')">
        <SelectInput v-model="selectedType" :disabled="disabled" data-testid="krile-tag-type">
          <option v-for="(key, value) in TYPES" :key="value" :value="value">{{ t(key) }}</option>
        </SelectInput>
      </LabelledField>
      <InfoContainer v-if="pendingType" class="space-y-3" data-testid="krile-tag-type-pending">
        <p>{{ t('krile.tag.typeLoses', {type: t(TYPES[pendingType])}) }}</p>
        <ButtonRow>
          <PrimaryButton :disabled="disabled" data-testid="krile-tag-type-confirm" @click="switchType(pendingType)">
            {{ t('krile.tag.typeSwitch') }}
          </PrimaryButton>
          <SecondaryButton :disabled="disabled" data-testid="krile-tag-type-keep" @click="pendingType = null">{{ t('krile.tag.typeKeep') }}</SecondaryButton>
        </ButtonRow>
      </InfoContainer>
      <template v-if="type === 'TEXT'">
        <LabelledField :label="t('krile.tag.image')" hint :help="t('krile.tag.imageHelp')" :error="error('image')">
          <TextInput v-model="image" :disabled="disabled" autocomplete="url"/>
        </LabelledField>
        <ToggleSetting v-model="enhanceMarkdown" :label="t('krile.tag.enhanceMarkdown')" :hint="t('krile.tag.enhanceMarkdownHint')" :disabled="disabled"/>
        <LabelledField :label="t('krile.tag.content')" :error="contentError" :help="t('krile.tag.contentHelp')">
          <DiscordMarkdownField v-model="content" :rows="12" :label="t('krile.tag.content')" :invalid="Boolean(contentError)" data-testid="krile-tag-content"/>
        </LabelledField>
        <MutedText v-if="contentError && contentDetail" size="sm" data-testid="krile-tag-content-detail">{{ contentDetail }}</MutedText>
        <fieldset :disabled="disabled" class="space-y-4 rounded-theme border border-(--border) p-4" data-testid="krile-tag-card">
          <SectionLabel>{{ t('krile.tag.cardSection') }}</SectionLabel>
          <ToggleSetting v-model="card" :label="t('krile.tag.card')" :hint="t('krile.tag.cardHint')" :disabled="disabled"/>
          <LabelledField :label="t('krile.tag.accent')" hint :error="error('accent')">
            <div class="flex items-center gap-2">
              <ColorPickerInput v-model="accentPicker" class="h-9 w-12 shrink-0"/>
              <TextInput v-model="accent" :disabled="disabled" :placeholder="t('krile.tag.accentPlaceholder')" autocomplete="off" data-testid="krile-tag-accent"/>
            </div>
          </LabelledField>
          <LabelledField :label="t('krile.tag.images')" hint :help="t('krile.tag.imagesHelp')" :error="error('images')">
            <KrileGalleryField v-model="images" :errors="shownErrors" :disabled="disabled"/>
          </LabelledField>
          <LabelledField :label="t('krile.tag.thumbnail')" hint :help="t('krile.tag.thumbnailHelp')" :error="error('thumbnail')">
            <TextInput v-model="thumbnail" :disabled="disabled" autocomplete="url" data-testid="krile-tag-thumbnail"/>
          </LabelledField>
          <ToggleSetting v-model="steps" :label="t('krile.tag.steps')" :hint="t('krile.tag.stepsHint')" :disabled="disabled"/>
          <p v-if="error('steps')" class="text-sm text-error" role="alert" data-testid="krile-tag-steps-error">{{ error('steps') }}</p>
          <LabelledField v-if="variants.length || tag.defaultVariant" :label="t('krile.tag.defaultVariant')" :error="error('defaultVariant')">
            <SelectInput v-model="defaultVariant" :disabled="disabled" data-testid="krile-tag-default-variant">
              <option value="">{{ t('krile.tag.defaultVariantFirst') }}</option>
              <option v-if="tag.defaultVariant && !variants.includes(tag.defaultVariant)" :value="tag.defaultVariant">{{ tag.defaultVariant }}</option>
              <option v-for="variant in variants" :key="variant" :value="variant">{{ variant }}</option>
            </SelectInput>
          </LabelledField>
          <MutedText v-if="variants.length" size="sm" data-testid="krile-tag-variants">{{ t('krile.tag.variantsFound', {names: variants.join(', ')}) }}</MutedText>
        </fieldset>
      </template>
      <KrileTagContentEditor
          v-else-if="blockType"
          v-model="content"
          :type="blockType"
          :related="related.length > 0"
          :error="contentError"
          :detail="contentDetail"
          :disabled="disabled"
      />
    </div>
    <section class="space-y-3" :aria-label="t('krile.tag.preview')">
      <div class="flex flex-wrap items-center justify-between gap-2">
        <SectionLabel>{{ t('krile.tag.preview') }}</SectionLabel>
        <label class="flex items-center gap-2 text-sm">
          {{ t('krile.tag.previewDark') }}
          <ToggleInput v-model="previewDark" data-testid="krile-tag-preview-dark"/>
        </label>
      </div>
      <template v-if="shownPages">
        <MutedText v-if="type === 'TEXT' && !shownCards?.variants.length" size="sm">{{ t(pageCountKey(shownPages.length), {count: shownPages.length}) }}</MutedText>
        <BrowseTagPreview :type="type" :pages="shownPages" :image="tag.image" :cards="shownCards" :theme="previewTheme" with-buttons/>
      </template>
      <MutedText v-else data-testid="krile-tag-preview-pending">{{ t('krile.tag.previewPending') }}</MutedText>
    </section>
  </div>
</template>
