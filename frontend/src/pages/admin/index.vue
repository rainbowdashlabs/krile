<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast, useConfirmDelete} from '@rainbowdashlabs/rainbow-ui'
import {refDebounced} from '@vueuse/core'
import type {AdminOverview, AdminRepository, AdminRepositoryPage} from '~/api/types'
import {deleteConfirmText, pageAfterChange} from '~/util/manage'

/**
 * The instance for the bot owners: its totals and every repository, failing ones first, with a forced update and
 * deletion of any of them.
 */
definePageMeta({layout: 'admin'})
const {t, n} = useI18n()
const {client} = useManageApi()

const endpoint = '/api/v1/admin/repositories'
const search = ref('')
const searched = refDebounced(search, 250)
const page = ref(1)
watch(searched, () => {
  page.value = 1
})
const params = computed(() => ({search: searched.value.trim() || undefined, page: page.value - 1}))

const {data: overview, refresh: refreshOverview} = await useFetch<AdminOverview>('/api/v1/admin/overview')
const {data, pending, error, refresh} = await useFetch<AdminRepositoryPage>(endpoint, {query: params})
const repositories = computed(() => data.value?.entries ?? [])
const total = computed(() => data.value?.total ?? 0)
const size = computed(() => data.value?.size ?? 25)

async function reload() {
  await Promise.all([refresh(), refreshOverview()])
  page.value = pageAfterChange(page.value, repositories.value.length)
}

const {busy, queued, run, queueUpdate} = useRepositoryActions(reload)

function update(repository: AdminRepository) {
  return queueUpdate(repository.id, () => client.post(`${endpoint}/${repository.id}/update`))
}

const removal = useConfirmDelete<AdminRepository>({
  onDelete: repository => run(repository.id, async () => {
    await client.delete(`${endpoint}/${repository.id}`)
    showToast(t('owner.deleted', {repository: repository.identifier}), 'success')
  }),
})

const removeMessage = computed(() => removal.target.value ? deleteConfirmText(t, n, removal.target.value) : '')

const totals = computed(() => overview.value
    ? [
        {key: 'repositories', label: t('admin.totals.repositories'), value: overview.value.repositories},
        {key: 'failing', label: t('admin.totals.failing'), value: overview.value.failing},
        {key: 'guilds', label: t('admin.totals.guilds'), value: overview.value.guilds},
        {key: 'sessions', label: t('admin.totals.sessions'), value: overview.value.sessions},
      ]
    : [])
</script>

<template>
  <ViewContent :title="t('admin.title')" :subtitle="t('admin.subtitle')">
    <dl v-if="totals.length" class="mb-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4" data-testid="admin-totals">
      <div v-for="entry in totals" :key="entry.key" class="rounded-theme border border-(--border) bg-(--bg-accent) p-4">
        <dt class="text-sm text-(--text-muted)">{{ entry.label }}</dt>
        <dd class="text-2xl font-semibold" :data-testid="`admin-total-${entry.key}`">{{ n(entry.value) }}</dd>
      </div>
    </dl>
    <SearchInput v-model="search" class="mb-4" :placeholder="t('admin.search')" :aria-label="t('admin.search')" data-testid="admin-search"/>
    <AsyncSection
      :loading="pending"
      :error="error ? t('browse.loadFailed') : undefined"
      :empty="total === 0 && page === 1"
      :empty-message="t('admin.empty')"
    >
      <div class="space-y-4">
        <AdminRepositoryCard
          v-for="repository in repositories"
          :key="repository.id"
          :repository="repository"
          :busy="busy === repository.id"
          :queued="queued.has(repository.id)"
          @update="update(repository)"
          @remove="removal.requestDelete(repository)"
        />
      </div>
      <Pagination
        v-model="page"
        :label="t('admin.pages')"
        :page-count="Math.max(1, Math.ceil(total / size))"
        :page-size="size"
        :total="total"
        class="mt-4"
      />
    </AsyncSection>
    <ConfirmDeleteModal
      v-model="removal.show.value"
      :title="t('owner.delete')"
      :message="removeMessage"
      confirm-test-id="admin-delete-confirm"
      @confirm="removal.confirm"
    />
  </ViewContent>
</template>
