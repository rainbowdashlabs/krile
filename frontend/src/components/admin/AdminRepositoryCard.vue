<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {AdminRepository} from '~/api/types'
import {repositoryRoute} from '~/util/browse'
import {serverCountKey} from '~/util/manage'

/**
 * One repository of the instance as the bot owners see it: whether its updates work, how much it is used, and the
 * forced update and deletion. A forced update ignores the cooldown, so only a running request keeps its button off.
 */
defineProps<{
  repository: AdminRepository
  busy?: boolean
  queued?: boolean
}>()

const emit = defineEmits<{
  update: []
  remove: []
}>()

const {t, d, n} = useI18n()

function date(value: string | null) {
  return value ? d(new Date(value), {dateStyle: 'medium', timeStyle: 'short'}) : t('repository.never')
}
</script>

<template>
  <article class="space-y-3 rounded-theme border border-(--border) bg-(--bg-accent) p-4" data-testid="admin-repository">
    <div class="flex flex-wrap items-baseline justify-between gap-2">
      <NuxtLink :to="repositoryRoute(repository.identifier)" class="font-medium hover:text-primary">
        {{ repository.name ?? repository.identifier }}
      </NuxtLink>
      <span class="text-xs text-(--text-muted)">{{ repository.identifier }}</span>
    </div>
    <div class="flex flex-wrap gap-2">
      <ErrorBadge v-if="repository.status">{{ t('owner.failing') }}</ErrorBadge>
      <SuccessBadge v-else>{{ t('owner.working') }}</SuccessBadge>
      <span v-if="!repository.listed" class="text-xs text-(--text-muted)">{{ t('admin.unlisted') }}</span>
    </div>
    <CodeSnippet v-if="repository.status" block data-testid="admin-status">{{ repository.status }}</CodeSnippet>
    <dl class="grid gap-x-6 gap-y-1 text-sm sm:grid-cols-2">
      <div><dt class="inline text-(--text-muted)">{{ t('owner.checked') }}:</dt> <dd class="inline">{{ date(repository.checked) }}</dd></div>
      <div><dt class="inline text-(--text-muted)">{{ t('repository.updated') }}:</dt> <dd class="inline">{{ date(repository.updated) }}</dd></div>
      <div><dt class="inline text-(--text-muted)">{{ t('owner.usage') }}:</dt> <dd class="inline" data-testid="admin-usage">{{ t(serverCountKey(repository.guilds), {count: n(repository.guilds)}) }}</dd></div>
      <div><dt class="inline text-(--text-muted)">{{ t('admin.tags') }}:</dt> <dd class="inline" data-testid="admin-tags">{{ n(repository.tags) }}</dd></div>
      <div><dt class="inline text-(--text-muted)">{{ t('admin.views') }}:</dt> <dd class="inline" data-testid="admin-views">{{ n(repository.views) }}</dd></div>
    </dl>
    <ButtonRow>
      <SecondaryButton :icon="['fas', 'arrows-rotate']" :disabled="busy || queued" data-testid="admin-update" @click="emit('update')">
        {{ queued ? t('manage.repositories.updateQueued') : t('admin.forceUpdate') }}
      </SecondaryButton>
      <ErrorButton :icon="['fas', 'trash']" :disabled="busy" data-testid="admin-delete" @click="emit('remove')">
        {{ t('owner.delete') }}
      </ErrorButton>
    </ButtonRow>
  </article>
</template>
