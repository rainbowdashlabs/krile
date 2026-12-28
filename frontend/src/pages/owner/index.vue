<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast, useConfirmAction, useConfirmDelete} from '@rainbowdashlabs/rainbow-ui'
import {useIntervalFn} from '@vueuse/core'
import type {CreatedToken, OwnedRepository} from '~/api/types'
import {deleteConfirmText} from '~/util/manage'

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
const {busy, queued, run, queueUpdate} = useRepositoryActions(refresh)
const token = ref<CreatedToken | null>(null)
const tokenFor = ref('')
const tokenOpen = ref(false)

function update(repository: OwnedRepository) {
  return queueUpdate(repository.id, () => client.post(`${endpoint}/${repository.id}/update`))
}

function createToken(repository: OwnedRepository) {
  return run(repository.id, async () => {
    const {data} = await client.post<CreatedToken>(`${endpoint}/${repository.id}/token`)
    tokenFor.value = repository.identifier
    token.value = data
    tokenOpen.value = true
  })
}

const revoking = useConfirmAction<OwnedRepository>({
  onConfirm: repository => run(repository.id, async () => {
    await client.delete(`${endpoint}/${repository.id}/token`)
    showToast(t('owner.token.revoked'), 'success')
  }),
})

const removal = useConfirmDelete<OwnedRepository>({
  onDelete: repository => run(repository.id, async () => {
    await client.delete(`${endpoint}/${repository.id}`)
    showToast(t('owner.deleted', {repository: repository.identifier}), 'success')
  }),
})

const removeMessage = computed(() => removal.target.value ? deleteConfirmText(t, n, removal.target.value) : '')

watch(tokenOpen, open => {
  if (!open) token.value = null
})
</script>

<template>
  <ViewContent :title="t('owner.title')" :subtitle="t('owner.subtitle')">
    <div class="mb-4 flex justify-end">
      <AppLink href="/owner/new" :icon="['fas', 'plus']" data-testid="owner-new">{{ t('krile.newRepository') }}</AppLink>
    </div>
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
