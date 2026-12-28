<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast} from '@rainbowdashlabs/rainbow-ui'
import type {KrileRepository, NewKrileRepository} from '~/api/types'
import {fieldMessage, newSettings, settingsFieldShown} from '~/util/krile'

/**
 * Creates a repository on Krile. Its creator becomes its first owner; the editor of the repository opens afterwards.
 */
definePageMeta({layout: 'owner'})
const {t} = useI18n()
const {client} = useManageApi()

const namespace = ref('')
const name = ref('')
const settings = ref(newSettings())
const {errors, reset, fail} = useFormFailure()
const running = ref(false)

const identifier = computed(() => `krile:${namespace.value || '…'}/${name.value || '…'}`)

async function create() {
  running.value = true
  reset()
  try {
    const body: NewKrileRepository = {namespace: namespace.value, name: name.value, settings: settings.value}
    const {data} = await client.post<KrileRepository>('/api/v1/krile/repositories', body)
    showToast(t('krile.created', {identifier: data.identifier}), 'success')
    await navigateTo(`/owner/krile/${data.id}`)
  } catch (failure) {
    const settingsShown = settingsFieldShown('settings.')
    fail(failure, field => field === 'namespace' || field === 'name' || settingsShown(field))
  } finally {
    running.value = false
  }
}
</script>

<template>
  <ViewContent :title="t('krile.newRepository')" :subtitle="t('krile.newSubtitle')">
    <form class="max-w-xl space-y-4" data-testid="krile-new" @submit.prevent="create">
      <LabelledField :label="t('krile.namespace')" :help="t('krile.namespaceHelp')" :error="fieldMessage(t, errors, 'namespace')">
        <TextInput v-model="namespace" :disabled="running" autocomplete="off" data-testid="krile-new-namespace"/>
      </LabelledField>
      <LabelledField :label="t('krile.repositoryName')" :help="t('krile.repositoryNameHelp')" :error="fieldMessage(t, errors, 'name')">
        <TextInput v-model="name" :disabled="running" autocomplete="off" data-testid="krile-new-name"/>
      </LabelledField>
      <MutedText size="sm" data-testid="krile-new-identifier">{{ t('krile.identifierPreview', {identifier}) }}</MutedText>
      <KrileRepositorySettingsForm v-model="settings" :errors="errors" prefix="settings." :disabled="running"/>
      <PrimaryButton type="submit" :disabled="running" data-testid="krile-new-create">{{ t('krile.create') }}</PrimaryButton>
    </form>
  </ViewContent>
</template>
