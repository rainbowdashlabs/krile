<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast, useConfirmAction, useConfirmDelete} from '@rainbowdashlabs/rainbow-ui'
import {useIntervalFn} from '@vueuse/core'
import type {CreatedToken, OwnedRepository} from '~/api/types'
import {refusalCodeOf, refusalTextKey, serverCountKey} from '~/util/manage'

/**
 * The repositories the user owns, failing ones first. Deleting one removes it from every server using it, so the
 * confirmation shows how many that are.
 */
definePageMeta({layout: 'owner'})
const {t, n} = useI18n()
const {client} = useManageApi()

const endpoint = '/api/v1/owned/repositories'
const {data: repositories, pending, error, refresh} = await useFetch<OwnedRepository[]>(endpoint, {default: () => []})

const now = ref(Date.now())
useIntervalFn(() => {
  now.value = Date.now()
}, 30_000)
const busy = ref<number | null>(null)
const queued = ref(new Set<number>())
const token = ref<CreatedToken | null>(null)
const tokenFor = ref('')
const tokenOpen = ref(false)

async function act(repository: OwnedRepository, action: () => Promise<void>) {
  busy.value = repository.id
  try {
    await action()
  } catch (cause) {
    showToast(t(refusalTextKey(refusalCodeOf(cause))), 'error')
  } finally {
    busy.value = null
    await refresh()
  }
}

function update(repository: OwnedRepository) {
  return act(repository, async () => {
    await client.post(`${endpoint}/${repository.id}/update`)
    queued.value = new Set(queued.value).add(repository.id)
    showToast(t('manage.repositories.updateQueued'), 'success')
  })
}

function createToken(repository: OwnedRepository) {
  return act(repository, async () => {
    const {data} = await client.post<CreatedToken>(`${endpoint}/${repository.id}/token`)
    tokenFor.value = repository.identifier
    token.value = data
    tokenOpen.value = true
  })
}

const revoking = useConfirmAction<OwnedRepository>({
  onConfirm: repository => act(repository, async () => {
    await client.delete(`${endpoint}/${repository.id}/token`)
    showToast(t('owner.token.revoked'), 'success')
  }),
})

const removal = useConfirmDelete<OwnedRepository>({
  onDelete: repository => act(repository, async () => {
    await client.delete(`${endpoint}/${repository.id}`)
    showToast(t('owner.deleted', {repository: repository.identifier}), 'success')
  }),
})

const removeMessage = computed(() => {
  const repository = removal.target.value
  if (!repository) return ''
  if (repository.guilds === 0) return t('owner.deleteConfirmUnused', {repository: repository.identifier})
  const servers = t(serverCountKey(repository.guilds), {count: n(repository.guilds)})
  return t('owner.deleteConfirmUsed', {repository: repository.identifier, servers})
})

watch(tokenOpen, open => {
  if (!open) token.value = null
})
</script>

<template>
  <ViewContent :title="t('owner.title')" :subtitle="t('owner.subtitle')">
    <AsyncSection
      :loading="pending"
      :error="error ? t('browse.loadFailed') : undefined"
      :empty="repositories.length === 0"
      :empty-message="t('owner.empty')"
    >
      <div class="space-y-4">
        <OwnerOwnedRepositoryCard
          v-for="repository in repositories"
          :key="repository.id"
          :repository="repository"
          :now="now"
          :busy="busy === repository.id"
          :queued="queued.has(repository.id)"
          @update="update(repository)"
          @create-token="createToken(repository)"
          @revoke-token="revoking.request(repository)"
          @remove="removal.requestDelete(repository)"
        />
      </div>
    </AsyncSection>
    <OwnerTokenModal v-model="tokenOpen" :identifier="tokenFor" :token="token"/>
    <ConfirmDeleteModal
      v-model="revoking.show.value"
      neutral
      :title="t('owner.token.revoke')"
      :confirm-label="t('owner.token.revoke')"
      :message="t('owner.token.revokeConfirm', {repository: revoking.target.value?.identifier ?? ''})"
      @confirm="revoking.confirm"
    />
    <ConfirmDeleteModal
      v-model="removal.show.value"
      :title="t('owner.delete')"
      :message="removeMessage"
      confirm-test-id="owned-delete-confirm"
      @confirm="removal.confirm"
    />
  </ViewContent>
</template>
