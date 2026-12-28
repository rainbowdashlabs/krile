<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast} from '@rainbowdashlabs/rainbow-ui'
import type {KrileTagInput, KrileTagState, ProposalEntry, ProposalKind, TagEntry} from '~/api/types'
import {errorsBelow, fieldMessage, isKrileIdentifier, newTag, proposalFieldShown} from '~/util/krile'
import {refusalCodeOf} from '~/util/manage'

/**
 * Proposes a new tag, a change or a deletion to a repository on Krile, for its owners to review. A change starts from
 * the latest revision of the tag; when the tag is saved in between, the page offers to load it again instead of
 * proposing against an old one. A deletion shows the tag as it is and takes only a message.
 */
definePageMeta({layout: 'owner'})
const {t} = useI18n()
const route = useRoute()
const {client} = useManageApi()

const identifier = computed(() => String(route.query.identifier ?? ''))
const kind = computed<ProposalKind>(() => {
  const value = String(route.query.kind ?? 'CREATE')
  return value === 'UPDATE' || value === 'DELETE' ? value : 'CREATE'
})
const tagId = computed(() => String(route.query.tag ?? ''))
const previewPath = computed(() => `/api/v1/proposals/preview?identifier=${encodeURIComponent(identifier.value)}`)

if (!isKrileIdentifier(identifier.value) || (kind.value !== 'CREATE' && !tagId.value)) {
  throw createError({statusCode: 404, fatal: true})
}

const {data: repositoryTags} = await useFetch<TagEntry[]>('/api/v1/repository/tags', {
  query: {identifier},
  default: () => [],
})
const tags = computed(() => repositoryTags.value.map(entry => ({id: entry.tagId, name: entry.tag, deleted: false})))

const base = ref<KrileTagState | null>(null)
const tag = ref<KrileTagInput>(newTag())
const message = ref('')
const loadFailed = ref(false)
const changed = ref(false)
const sending = ref(false)
const {errors, reset, fail} = useFormFailure()
const tagErrors = computed(() => errorsBelow(errors.value, 'tag.'))

async function load() {
  loadFailed.value = false
  changed.value = false
  reset()
  if (kind.value === 'CREATE') return
  try {
    const {data} = await client.get<KrileTagState>('/api/v1/proposals/base', {
      params: {identifier: identifier.value, tag: tagId.value},
    })
    base.value = data
    tag.value = structuredClone(data.tag)
  } catch {
    loadFailed.value = true
  }
}

onMounted(load)

const title = computed(() => {
  if (kind.value === 'CREATE') return t('proposals.new.createTitle')
  return t(kind.value === 'UPDATE' ? 'proposals.new.updateTitle' : 'proposals.new.deleteTitle', {tag: tagId.value})
})

async function send() {
  sending.value = true
  reset()
  try {
    await client.post<ProposalEntry>('/api/v1/proposals', {
      kind: kind.value,
      tagId: kind.value === 'CREATE' ? null : tagId.value,
      baseRevision: base.value?.revision ?? null,
      tag: kind.value === 'DELETE' ? null : tag.value,
      message: message.value.trim() || null,
    }, {params: {identifier: identifier.value}})
    showToast(t('proposals.new.sent'), 'success')
    await navigateTo('/owner/proposals')
  } catch (failure) {
    if (refusalCodeOf(failure) === 'tag-changed') changed.value = true
    else fail(failure, kind.value === 'DELETE' ? field => field === 'message' : proposalFieldShown(tag.value.type))
  } finally {
    sending.value = false
  }
}
</script>

<template>
  <ViewContent :title="title" :subtitle="identifier">
    <form class="space-y-6" data-testid="proposal-form" @submit.prevent="send">
      <MutedText>{{ t('proposals.new.help', {repository: identifier}) }}</MutedText>
      <FailureAlert v-if="loadFailed" :message="t('browse.loadFailed')"/>
      <Alert v-if="changed" variant="info" data-testid="proposal-changed">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <span>{{ t('proposals.new.changed') }}</span>
          <SecondaryButton :disabled="sending" data-testid="proposal-reload" @click="load">{{ t('proposals.new.reload') }}</SecondaryButton>
        </div>
      </Alert>
      <template v-if="kind === 'DELETE'">
        <MutedText>{{ t('proposals.new.deleteHelp') }}</MutedText>
        <BrowseTagPreview v-if="base" :type="base.tag.type" :pages="[base.tag.content]" :image="base.tag.image ?? null"/>
      </template>
      <KrileTagForm
          v-else-if="kind === 'CREATE' || base"
          v-model="tag"
          :preview-path="previewPath"
          :errors="tagErrors"
          :tags="tags"
          :id-locked="kind === 'UPDATE'"
          :disabled="sending"
      />
      <LabelledField :label="t('proposals.new.message')" hint :help="t('proposals.new.messageHelp')" :error="fieldMessage(t, errors, 'message')">
        <TextAreaInput v-model="message" :rows="4" :maxlength="1000" :disabled="sending" data-testid="proposal-message"/>
      </LabelledField>
      <PrimaryButton type="submit" :disabled="sending || loadFailed || (kind !== 'CREATE' && !base)" data-testid="proposal-send">{{ t('proposals.new.send') }}</PrimaryButton>
    </form>
  </ViewContent>
</template>
