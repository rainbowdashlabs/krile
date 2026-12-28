<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast} from '@rainbowdashlabs/rainbow-ui'
import type {KrileTagEntry, KrileTagState} from '~/api/types'
import {newTag, tagFieldShown} from '~/util/krile'

/**
 * Creates a tag in a repository on Krile. An id whose tag was deleted continues its revisions.
 */
definePageMeta({layout: 'owner'})
const {t} = useI18n()
const route = useRoute()
const {client} = useManageApi()

const repositoryId = computed(() => Number(route.params.repositoryId))
const base = computed(() => `/api/v1/krile/repositories/${repositoryId.value}`)
const {data: tags} = await useFetch<KrileTagEntry[]>(() => `${base.value}/tags`, {default: () => []})

const tag = ref(newTag())
const {errors, reset, fail} = useFormFailure()
const saving = ref(false)

async function save() {
  saving.value = true
  reset()
  try {
    const {data} = await client.post<KrileTagState>(`${base.value}/tags`, tag.value)
    showToast(t('krile.tag.saved', {revision: data.revision}), 'success')
    await navigateTo(`/owner/krile/${repositoryId.value}/tags/${encodeURIComponent(data.tag.id)}`)
  } catch (failure) {
    fail(failure, tagFieldShown(tag.value.type))
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <ViewContent :title="t('krile.tag.newTitle')">
    <form class="space-y-6" data-testid="krile-tag-create" @submit.prevent="save">
      <KrileTagForm v-model="tag" :preview-path="`${base}/tags/preview`" :errors="errors" :tags="tags" :disabled="saving"/>
      <PrimaryButton type="submit" :disabled="saving" data-testid="krile-tag-save">{{ t('krile.tag.save') }}</PrimaryButton>
    </form>
  </ViewContent>
</template>
