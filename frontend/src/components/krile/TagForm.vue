<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {useDebounceFn} from '@vueuse/core'
import type {KrileTagEntry, KrileTagInput, KrileTagPreview, TagType} from '~/api/types'
import {type FieldErrors, fieldMessage, pageCountKey} from '~/util/krile'

/**
 * The fields of a tag on Krile with a preview of it as Discord shows it. The backend checks the tag for the preview as
 * a save would, so a text tag shows the very pages Discord gets, and no preview while a rule is broken; an embed or
 * components tag shows what its JSON describes at once, and the backend checks it while it is written. Only the answer
 * to the latest preview request is shown. Only a text tag has an image, so switching to another type drops the image
 * address.
 */
const props = defineProps<{
  /** Where the preview of the tag is requested, which checks it for the repository it belongs to. */
  previewPath: string
  errors: FieldErrors
  /** The other tags of the repository, for the related tags. */
  tags: readonly Pick<KrileTagEntry, 'id' | 'name' | 'deleted'>[]
  /** Whether the id is fixed, as it is once the tag exists. */
  idLocked?: boolean
  disabled?: boolean
}>()

const tag = defineModel<KrileTagInput>({required: true})

const {t} = useI18n()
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
const type = computed({
  get: () => tag.value.type,
  set: (value: TagType) => {
    tag.value = value === 'TEXT' ? {...tag.value, type: value} : {...tag.value, type: value, image: null}
  },
})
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

const relatedOptions = computed(() => props.tags
    .filter(entry => !entry.deleted && entry.id !== tag.value.id)
    .map(entry => ({value: entry.id, label: entry.name === entry.id ? entry.id : `${entry.name} (${entry.id})`})))

const TYPES: Readonly<Record<TagType, string>> = {
  TEXT: 'krile.tag.text',
  EMBED: 'krile.tag.embed',
  COMPONENTS: 'krile.tag.components',
}

function error(path: string): string | undefined {
  return fieldMessage(t, props.errors, path)
}

const pages = ref<string[] | null>(null)
let latestPreview = 0

const refreshPreview = useDebounceFn(async (input: KrileTagInput) => {
  const request = ++latestPreview
  if (input.type !== 'TEXT') {
    pages.value = input.content.trim() ? [input.content] : null
    return
  }
  try {
    const {data} = await client.post<KrileTagPreview>(props.previewPath, input)
    if (request === latestPreview) pages.value = data.pages
  } catch {
    if (request === latestPreview) pages.value = null
  }
}, 400)

watch(tag, input => {
  void refreshPreview(input)
}, {immediate: true, deep: true})

const {checked} = useTagCheck(() => tag.value.type === 'TEXT' || !tag.value.content.trim()
    ? null
    : {type: tag.value.type, content: tag.value.content, related: tag.value.related.length > 0})

const contentError = computed(() => error('content') ?? (checked.value ? fieldMessage(t, checked.value.errors, 'content') : undefined))
const contentDetail = computed(() => error('content') ? null : checked.value?.detail ?? null)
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
          <MultiSelectInput v-model="related" :options="relatedOptions" :placeholder="t('krile.tag.relatedPick')"/>
        </LabelledField>
      </fieldset>
      <LabelledField :label="t('krile.tag.type')" :error="error('type')">
        <SelectInput v-model="type" :disabled="disabled" data-testid="krile-tag-type">
          <option v-for="(key, value) in TYPES" :key="value" :value="value">{{ t(key) }}</option>
        </SelectInput>
      </LabelledField>
      <template v-if="type === 'TEXT'">
        <LabelledField :label="t('krile.tag.image')" hint :help="t('krile.tag.imageHelp')" :error="error('image')">
          <TextInput v-model="image" :disabled="disabled" autocomplete="url"/>
        </LabelledField>
        <ToggleSetting v-model="enhanceMarkdown" :label="t('krile.tag.enhanceMarkdown')" :hint="t('krile.tag.enhanceMarkdownHint')" :disabled="disabled"/>
        <LabelledField :label="t('krile.tag.content')" :error="error('content')">
          <DiscordMarkdownField v-model="content" :rows="12" :label="t('krile.tag.content')" :invalid="Boolean(error('content'))" data-testid="krile-tag-content"/>
        </LabelledField>
      </template>
      <LabelledField v-else :label="t('krile.tag.embedContent')" :error="contentError">
        <TextAreaInput v-model="content" :rows="16" :disabled="disabled" class="font-mono" data-testid="krile-tag-content"/>
        <MutedText v-if="contentDetail" size="sm" class="font-mono" data-testid="krile-tag-content-detail">{{ contentDetail }}</MutedText>
      </LabelledField>
    </div>
    <section class="space-y-3" :aria-label="t('krile.tag.preview')">
      <SectionLabel>{{ t('krile.tag.preview') }}</SectionLabel>
      <template v-if="pages">
        <MutedText v-if="type === 'TEXT'" size="sm">{{ t(pageCountKey(pages.length), {count: pages.length}) }}</MutedText>
        <BrowseTagPreview :type="type" :pages="pages" :image="tag.image"/>
      </template>
      <MutedText v-else data-testid="krile-tag-preview-pending">{{ t('krile.tag.previewPending') }}</MutedText>
    </section>
  </div>
</template>
