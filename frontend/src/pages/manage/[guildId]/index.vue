<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast, useConfirmDelete} from '@rainbowdashlabs/rainbow-ui'
import {useIntervalFn} from '@vueuse/core'
import type {ManagedRepository} from '~/api/types'
import {moved, refusalCodeOf, refusalTextKey} from '~/util/manage'

/**
 * The repositories of a guild. Their order is the priority `/tag` uses when two repositories hold the same name,
 * the first winning; dragging changes it at once.
 */
definePageMeta({layout: 'manage'})
const {t} = useI18n()
const route = useRoute()
const {client} = useManageApi()
const {guildId, guild} = await useManagedGuild()

const endpoint = computed(() => `/api/v1/guilds/${guildId.value}/repositories`)
const {data: repositories, pending, error, refresh} = await useFetch<ManagedRepository[]>(endpoint, {default: () => []})
const initial = computed(() => typeof route.query.repository === 'string' ? route.query.repository : null)
const now = ref(Date.now())
useIntervalFn(() => {
  now.value = Date.now()
}, 30_000)
const busy = ref<number | null>(null)
const queued = ref(new Set<number>())

function failed(cause: unknown) {
  showToast(t(refusalTextKey(refusalCodeOf(cause))), 'error')
}

async function reorder(from: number, to: number) {
  const previous = repositories.value
  repositories.value = moved(previous, from, to)
  try {
    await client.put(`${endpoint.value}/order`, {repositories: repositories.value.map(repository => repository.id)})
  } catch (cause) {
    repositories.value = previous
    failed(cause)
  }
}

async function update(repository: ManagedRepository) {
  busy.value = repository.id
  try {
    await client.post(`${endpoint.value}/${repository.id}/update`)
    queued.value = new Set(queued.value).add(repository.id)
    showToast(t('manage.repositories.updateQueued'), 'success')
  } catch (cause) {
    failed(cause)
  } finally {
    busy.value = null
    await refresh()
  }
}

const removal = useConfirmDelete<ManagedRepository>({
  onDelete: repository => client.delete(`${endpoint.value}/${repository.id}`).then(() => undefined),
  onSuccess: () => refresh(),
})

async function added() {
  showToast(t('manage.add.done'), 'success')
  await refresh()
}
</script>

<template>
  <ViewContent :title="guild?.name ?? t('manage.title')" :subtitle="t('manage.repositories.subtitle')">
    <div class="space-y-6">
      <ManageAddRepository :guild-id="guildId" :initial="initial" @added="added"/>
      <AsyncSection
        :loading="pending"
        :error="error ? t('browse.loadFailed') : undefined"
        :empty="repositories.length === 0"
        :empty-message="t('manage.repositories.empty')"
      >
        <p class="mb-2 text-sm text-(--text-muted)">{{ t('manage.repositories.orderHint') }}</p>
        <DragList
          :items="repositories"
          :key-fn="repository => repository.id"
          :move-up-label="t('manage.repositories.moveUp')"
          :move-down-label="t('manage.repositories.moveDown')"
          @reorder="reorder"
        >
          <template #default="{item}">
            <ManageRepositoryRow
              :repository="item"
              :now="now"
              :busy="busy === item.id"
              :queued="queued.has(item.id)"
              @update="update(item)"
              @remove="removal.requestDelete(item)"
            />
          </template>
        </DragList>
      </AsyncSection>
    </div>
    <ConfirmDeleteModal
      v-model="removal.show.value"
      :message="t('manage.repositories.removeConfirm', {repository: removal.target.value?.identifier ?? ''})"
      @confirm="removal.confirm"
    />
  </ViewContent>
</template>
