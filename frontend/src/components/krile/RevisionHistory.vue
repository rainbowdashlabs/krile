<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {KrileTagRevision, KrileTagState} from '~/api/types'
import {tagPatch} from '~/util/krile'

/**
 * The revisions of a tag, the latest first. Choosing one shows what it changed against the one before, and any but
 * the latest can be restored as a new revision. While the tag has unsaved changes, restoring is held back with a hint,
 * so a restore never drops them.
 */
const props = defineProps<{
  repositoryId: number
  tagId: string
  revisions: readonly KrileTagRevision[]
  disabled?: boolean
  /** Whether the tag has changes that are not saved. */
  unsaved?: boolean
}>()

const emit = defineEmits<{
  restore: [revision: number]
}>()

const {t, d} = useI18n()
const {client} = useManageApi()
const chosen = ref<number | null>(null)
const patch = ref('')
const loading = ref(false)
const failed = ref(false)

const base = computed(() => `/api/v1/krile/repositories/${props.repositoryId}/tags/${encodeURIComponent(props.tagId)}/revisions`)

async function snapshot(revision: number): Promise<KrileTagState> {
  return (await client.get<KrileTagState>(`${base.value}/${revision}`)).data
}

async function choose(revision: KrileTagRevision) {
  if (chosen.value === revision.revision) {
    chosen.value = null
    return
  }
  chosen.value = revision.revision
  loading.value = true
  failed.value = false
  patch.value = ''
  try {
    const index = props.revisions.findIndex(entry => entry.revision === revision.revision)
    const earlier = props.revisions.slice(index + 1).find(entry => !entry.deleted)
    const [after, before] = await Promise.all([
      snapshot(revision.revision),
      earlier ? snapshot(earlier.revision) : Promise.resolve(null),
    ])
    if (chosen.value === revision.revision) patch.value = tagPatch(before?.tag ?? null, after.tag)
  } catch {
    if (chosen.value === revision.revision) failed.value = true
  } finally {
    if (chosen.value === revision.revision) loading.value = false
  }
}

watch(() => props.revisions, () => {
  chosen.value = null
})

function author(revision: KrileTagRevision): string {
  return revision.authorName ?? revision.authorId
}
</script>

<template>
  <section class="space-y-3" data-testid="krile-history">
    <SectionHeader>{{ t('krile.history.title') }}</SectionHeader>
    <EmptyHint v-if="revisions.length === 0">{{ t('krile.history.empty') }}</EmptyHint>
    <MutedText v-else-if="unsaved" size="sm" data-testid="krile-history-unsaved">{{ t('krile.history.unsaved') }}</MutedText>
    <ol class="space-y-2">
      <li v-for="(revision, index) in revisions" :key="revision.revision" class="space-y-2 rounded-theme border border-(--border) p-3" data-testid="krile-revision">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <BareButton class="text-left" :aria-expanded="chosen === revision.revision" @click="choose(revision)">
            <span class="font-medium">{{ t('krile.tags.revision', {revision: revision.revision}) }}</span>
            <span class="text-sm text-(--text-muted)">
              · {{ d(new Date(revision.created), {dateStyle: 'medium', timeStyle: 'short'}) }} · {{ t('krile.history.by', {name: author(revision)}) }}
            </span>
            <ErrorBadge v-if="revision.deleted" class="ml-2">{{ t('krile.history.deleted') }}</ErrorBadge>
          </BareButton>
          <SecondaryButton
              v-if="index > 0 && !revision.deleted"
              :icon="['fas', 'clock-rotate-left']"
              :disabled="disabled || unsaved"
              data-testid="krile-revision-restore"
              @click="emit('restore', revision.revision)"
          >
            {{ t('krile.history.restore') }}
          </SecondaryButton>
        </div>
        <template v-if="chosen === revision.revision && !revision.deleted">
          <Spinner v-if="loading"/>
          <p v-else-if="failed" class="text-sm text-error" role="alert">{{ t('krile.history.loadFailed') }}</p>
          <DiffView v-else :patch="patch" compact data-testid="krile-revision-diff"/>
        </template>
      </li>
    </ol>
  </section>
</template>
