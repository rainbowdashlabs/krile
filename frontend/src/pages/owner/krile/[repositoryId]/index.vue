<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast} from '@rainbowdashlabs/rainbow-ui'
import type {KrileRepository, KrileRepositorySettings, KrileTagEntry} from '~/api/types'
import {settingsFieldShown} from '~/util/krile'

/**
 * The editor of a repository on Krile: its settings and owners, and the list of its tags, deleted ones included so
 * they can be restored. An owner who saves without themselves among the owners can no longer open it and returns to
 * their repositories. The repository downloads as the files of a git repository, to move it to git.
 */
definePageMeta({layout: 'owner'})
const {t, d} = useI18n()
const route = useRoute()
const {client} = useManageApi()
const {user} = useSession()

const repositoryId = computed(() => Number(route.params.repositoryId))
const base = computed(() => `/api/v1/krile/repositories/${repositoryId.value}`)

const {data: repository, error: loadError, refresh} = await useFetch<KrileRepository>(base)
const {data: tags, pending: tagsPending, error: tagsError} = await useFetch<KrileTagEntry[]>(() => `${base.value}/tags`, {default: () => []})

const settings = ref<KrileRepositorySettings | null>(null)
watch(repository, value => {
  settings.value = value ? structuredClone(toRaw(value.settings)) : null
}, {immediate: true})

const owners = computed({
  get: () => settings.value?.owners ?? [],
  set: (value: string[]) => {
    if (settings.value) settings.value = {...settings.value, owners: value}
  },
})

const {errors, reset, fail} = useFormFailure()
const saving = ref(false)

async function save() {
  if (!settings.value) return
  saving.value = true
  reset()
  try {
    await client.put(base.value, settings.value)
    if (user.value && !user.value.botOwner && !settings.value.owners.includes(user.value.id)) {
      showToast(t('krile.owners.left', {identifier: repository.value?.identifier ?? ''}), 'success')
      await navigateTo('/owner')
      return
    }
    showToast(t('krile.settings.saved'), 'success')
    await refresh()
  } catch (failure) {
    fail(failure, settingsFieldShown('', true))
  } finally {
    saving.value = false
  }
}

const search = ref('')
const shown = computed(() => {
  const term = search.value.trim().toLowerCase()
  if (!term) return tags.value
  return tags.value.filter(tag => tag.id.includes(term) || tag.name.toLowerCase().includes(term))
})

function tagLink(tag: KrileTagEntry) {
  return `/owner/krile/${repositoryId.value}/tags/${encodeURIComponent(tag.id)}`
}

const exporting = ref(false)

async function downloadExport() {
  exporting.value = true
  try {
    const {data, headers} = await client.get<Blob>(`${base.value}/export`, {responseType: 'blob'})
    const name = /filename="([^"]+)"/.exec(String(headers['content-disposition'] ?? ''))?.[1] ?? 'krile.zip'
    const url = URL.createObjectURL(data)
    const link = document.createElement('a')
    link.href = url
    link.download = name
    document.body.append(link)
    link.click()
    link.remove()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  } catch {
    showToast(t('krile.export.failed'), 'error')
  } finally {
    exporting.value = false
  }
}
</script>

<template>
  <ViewContent :title="repository?.settings.name ?? repository?.identifier ?? t('krile.edit')" :subtitle="repository?.identifier">
    <FailureAlert v-if="loadError" :message="t('browse.loadFailed')"/>
    <div v-else-if="repository && settings" class="grid gap-8 xl:grid-cols-2">
      <form class="space-y-6" data-testid="krile-repository-settings" @submit.prevent="save">
        <FormSection :title="t('krile.settings.title')" :open="true">
          <KrileRepositorySettingsForm v-model="settings" :errors="errors" :disabled="saving"/>
        </FormSection>
        <FormSection :title="t('krile.owners.title')" :open="true">
          <KrileOwnerList v-model="owners" :repository-id="repositoryId" :errors="errors" field="owners" :disabled="saving"/>
        </FormSection>
        <PrimaryButton type="submit" :disabled="saving" data-testid="krile-settings-save">{{ t('krile.settings.save') }}</PrimaryButton>
      </form>
      <section class="space-y-4" data-testid="krile-tags">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <SectionHeader>{{ t('krile.tags.title') }}</SectionHeader>
          <div class="flex flex-wrap gap-4">
            <AppLink :href="`/owner/krile/${repositoryId}/proposals`" :icon="['fas', 'inbox']" data-testid="krile-proposals">{{ t('proposals.review.link') }}</AppLink>
            <SecondaryButton :icon="['fas', 'download']" :disabled="exporting" data-testid="krile-export" @click="downloadExport">{{ t('krile.export.download') }}</SecondaryButton>
            <AppLink :href="`/owner/krile/${repositoryId}/tags/new`" :icon="['fas', 'plus']" data-testid="krile-tag-new">{{ t('krile.tags.new') }}</AppLink>
          </div>
        </div>
        <SearchInput v-model="search" :placeholder="t('krile.tags.search')" :aria-label="t('krile.tags.search')"/>
        <AsyncSection
          :loading="tagsPending"
          :error="tagsError ? t('browse.loadFailed') : undefined"
          :empty="shown.length === 0"
          :empty-message="tags.length === 0 ? t('krile.tags.empty') : t('krile.tags.noMatch')"
        >
          <ul class="divide-y divide-(--border) rounded-theme border border-(--border)">
            <li v-for="tag in shown" :key="tag.id" data-testid="krile-tag-entry">
              <NuxtLink :to="tagLink(tag)" class="rui-row-link flex flex-wrap items-baseline justify-between gap-2 px-3 py-2 text-inherit no-underline hover:bg-(--bg-accent) hover:no-underline">
                <span>
                  <span class="font-medium">{{ tag.name }}</span>
                  <span class="ml-2 font-mono text-xs text-(--text-muted)">{{ tag.id }}</span>
                  <ErrorBadge v-if="tag.deleted" class="ml-2">{{ t('krile.tags.deleted') }}</ErrorBadge>
                </span>
                <span class="text-xs text-(--text-muted)">
                  {{ t('krile.tags.revision', {revision: tag.revision}) }} · {{ t('krile.tags.modified', {date: d(new Date(tag.modified), {dateStyle: 'medium'})}) }}
                </span>
              </NuxtLink>
            </li>
          </ul>
        </AsyncSection>
      </section>
    </div>
    <Spinner v-else size="lg"/>
  </ViewContent>
</template>
