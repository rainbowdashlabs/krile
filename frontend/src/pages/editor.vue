<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast} from '@rainbowdashlabs/rainbow-ui'
import type {KrileTagInput, TagDetail} from '~/api/types'
import {newTag} from '~/util/krile'
import {fileErrors, tagFile, tagInputOf} from '~/util/tagFile'

/**
 * The tag editor for tags kept in git: the editors and previews of Krile's own tags, without a repository, a login or
 * saving. The result is the complete tag file to copy into the repository. A link from a tag's page, with
 * `repository` and `tag` in the address, opens that tag as Krile shows it; such an address is kept out of search
 * engines, as it can show a tag of an unlisted repository. Nothing written here leaves the browser except for the
 * check of the content. The rules only the file shows, which the import would refuse, are marked at their fields.
 */
const {t} = useI18n()
const route = useRoute()

const tag = ref<KrileTagInput>(newTag())
const loading = ref(false)
const loadFailed = ref(false)

const file = computed(() => tagFile(tag.value))
const errors = computed(() => fileErrors(tag.value))
const fileName = computed(() => `${tag.value.id.trim() || 'tag'}.md`)

let latestLoad = 0

async function load(repository: string, tagId: string) {
  const request = ++latestLoad
  loading.value = true
  loadFailed.value = false
  try {
    const detail = await $fetch<TagDetail>('/api/v1/repository/tag', {query: {identifier: repository, tag: tagId}})
    if (request === latestLoad) tag.value = tagInputOf(detail)
  } catch {
    if (request === latestLoad) loadFailed.value = true
  } finally {
    if (request === latestLoad) loading.value = false
  }
}

const opened = computed(() => {
  const {repository, tag: tagId} = route.query
  return typeof repository === 'string' && typeof tagId === 'string' && repository && tagId ? {repository, tagId} : null
})

watch(opened, value => {
  if (value) {
    void load(value.repository, value.tagId)
    return
  }
  latestLoad++
  loading.value = false
  loadFailed.value = false
  tag.value = newTag()
}, {immediate: true})

async function copy() {
  try {
    await navigator.clipboard.writeText(file.value)
    showToast(t('editor.copied', {file: fileName.value}), 'success')
  } catch {
    showToast(t('editor.copyFailed'), 'error')
  }
}

useSeoMeta({
  description: () => t('editor.description'),
  ogTitle: () => t('editor.title'),
  ogDescription: () => t('editor.description'),
  robots: () => opened.value ? 'noindex' : undefined,
})
</script>

<template>
  <ViewContent :title="t('editor.title')" :subtitle="t('editor.subtitle')">
    <div class="space-y-6">
      <MutedText>{{ t('editor.description') }}</MutedText>
      <ErrorContainer v-if="loadFailed" data-testid="editor-load-failed">{{ t('editor.loadFailed') }}</ErrorContainer>
      <Spinner v-if="loading"/>
      <KrileTagForm v-else v-model="tag" :errors="errors"/>
      <section class="space-y-3" :aria-label="t('editor.file')">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <SectionLabel>{{ t('editor.file') }}</SectionLabel>
          <PrimaryButton :icon="['fas', 'copy']" data-testid="editor-copy" @click="copy">{{ t('editor.copy') }}</PrimaryButton>
        </div>
        <MutedText size="sm">{{ t('editor.fileHint', {file: fileName}) }}</MutedText>
        <pre class="overflow-x-auto rounded-theme border border-(--border) p-3 font-mono text-xs" data-testid="editor-file">{{ file }}</pre>
      </section>
    </div>
  </ViewContent>
</template>
