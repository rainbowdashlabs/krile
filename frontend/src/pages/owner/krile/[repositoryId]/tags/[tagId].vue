<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast, useConfirmDelete} from '@rainbowdashlabs/rainbow-ui'
import type {KrileTagEntry, KrileTagInput, KrileTagRevision, KrileTagState} from '~/api/types'
import {tagFieldShown} from '~/util/krile'
import {refusalCodeOf} from '~/util/manage'

/**
 * Edits a tag on Krile. A save starts from the revision the form was loaded at; when someone saved in between, the
 * page offers to load the latest revision instead of overwriting it. A deleted tag shows only its history, from which
 * a revision brings it back. While the form has unsaved changes, no revision is restored.
 */
definePageMeta({layout: 'owner'})
const {t} = useI18n()
const route = useRoute()
const {client} = useManageApi()

const repositoryId = computed(() => Number(route.params.repositoryId))
const tagId = computed(() => String(route.params.tagId))
const base = computed(() => `/api/v1/krile/repositories/${repositoryId.value}`)
const tagPath = computed(() => `${base.value}/tags/${encodeURIComponent(tagId.value)}`)

const {data: tags} = await useFetch<KrileTagEntry[]>(() => `${base.value}/tags`, {default: () => []})
const {data: revisions, refresh: refreshRevisions} = await useFetch<KrileTagRevision[]>(() => `${tagPath.value}/revisions`, {default: () => []})

const state = ref<KrileTagState | null>(null)
const tag = ref<KrileTagInput | null>(null)
const gone = ref(false)
const loadFailed = ref(false)
const changed = ref(false)
const {errors, reset, fail} = useFormFailure()
const busy = ref(false)

async function load() {
  loadFailed.value = false
  changed.value = false
  reset()
  try {
    const {data} = await client.get<KrileTagState>(tagPath.value)
    state.value = data
    tag.value = structuredClone(data.tag)
    gone.value = false
  } catch (failure) {
    if (refusalCodeOf(failure) !== 'not-found') {
      loadFailed.value = true
      return
    }
    state.value = null
    tag.value = null
    gone.value = true
  }
}

onMounted(load)

async function run(action: () => Promise<void>) {
  busy.value = true
  try {
    await action()
  } catch (failure) {
    if (refusalCodeOf(failure) === 'tag-changed') changed.value = true
    else fail(failure, tag.value ? tagFieldShown(tag.value.type) : () => false)
  } finally {
    busy.value = false
  }
}

function save() {
  return run(async () => {
    if (!state.value || !tag.value) return
    reset()
    const {data} = await client.put<KrileTagState>(tagPath.value, {baseRevision: state.value.revision, tag: tag.value})
    state.value = data
    tag.value = structuredClone(data.tag)
    showToast(t('krile.tag.saved', {revision: data.revision}), 'success')
    await refreshRevisions()
  })
}

function restore(revision: number) {
  return run(async () => {
    const {data} = await client.post<KrileTagState>(`${tagPath.value}/revisions/${revision}/restore`)
    showToast(t('krile.history.restored', {from: revision, revision: data.revision}), 'success')
    await Promise.all([load(), refreshRevisions()])
  })
}

const unsaved = computed(() => Boolean(state.value && tag.value
    && JSON.stringify(state.value.tag) !== JSON.stringify(tag.value)))

const removal = useConfirmDelete<string>({
  onDelete: id => run(async () => {
    await client.delete(tagPath.value)
    showToast(t('krile.tag.deletedToast', {tag: id}), 'success')
    await Promise.all([load(), refreshRevisions()])
  }),
})
</script>

<template>
  <ViewContent :title="state?.tag.name ?? tagId" :subtitle="tagId">
    <div class="space-y-8">
      <Alert v-if="changed" variant="info" data-testid="krile-tag-changed">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <span>{{ t('krile.tag.changed') }}</span>
          <SecondaryButton :disabled="busy" data-testid="krile-tag-reload" @click="load">{{ t('krile.tag.reload') }}</SecondaryButton>
        </div>
      </Alert>
      <FailureAlert v-if="loadFailed" :message="t('browse.loadFailed')"/>
      <InfoContainer v-else-if="gone" data-testid="krile-tag-gone">{{ t('krile.tag.gone') }}</InfoContainer>
      <form v-else-if="tag" class="space-y-6" data-testid="krile-tag-edit" @submit.prevent="save">
        <KrileTagForm v-model="tag" :preview-path="`${base}/tags/preview`" :errors="errors" :tags="tags" id-locked :disabled="busy"/>
        <ButtonRow>
          <PrimaryButton type="submit" :disabled="busy || changed" data-testid="krile-tag-save">{{ t('krile.tag.save') }}</PrimaryButton>
          <SecondaryButton v-if="unsaved" :disabled="busy" data-testid="krile-tag-discard" @click="load">{{ t('krile.tag.discard') }}</SecondaryButton>
          <ErrorButton :icon="['fas', 'trash']" :disabled="busy" data-testid="krile-tag-delete" @click="removal.requestDelete(tagId)">
            {{ t('krile.tag.delete') }}
          </ErrorButton>
        </ButtonRow>
      </form>
      <Spinner v-else size="lg"/>
      <KrileRevisionHistory :repository-id="repositoryId" :tag-id="tagId" :revisions="revisions" :disabled="busy" :unsaved="unsaved" @restore="restore"/>
    </div>
    <ConfirmDeleteModal
      v-model="removal.show.value"
      :title="t('krile.tag.delete')"
      :message="t('krile.tag.deleteConfirm', {tag: tagId})"
      confirm-test-id="krile-tag-delete-confirm"
      @confirm="removal.confirm"
    />
  </ViewContent>
</template>
