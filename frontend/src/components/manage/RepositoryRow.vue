<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {ManagedRepository} from '~/api/types'
import {cooldownMinutes} from '~/util/manage'

/**
 * One repository of a guild in the ordered list: what it holds, when it was updated, and the actions on it. An
 * update asked for in this visit keeps the button off until the page loads again.
 */
const props = defineProps<{
  repository: ManagedRepository
  now: number
  busy?: boolean
  queued?: boolean
}>()

const emit = defineEmits<{
  update: []
  remove: []
}>()

const {t, d, n} = useI18n()

const cooldown = computed(() => cooldownMinutes(props.repository.nextUpdate, props.now))
const updateLabel = computed(() => {
  if (props.queued) return t('manage.repositories.updateQueued')
  if (cooldown.value) return t('manage.repositories.cooldown', {minutes: cooldown.value})
  return t('manage.repositories.update')
})
const updated = computed(() => props.repository.updated
    ? d(new Date(props.repository.updated), {dateStyle: 'medium', timeStyle: 'short'})
    : t('repository.never'))
</script>

<template>
  <div class="flex flex-wrap items-center gap-3" data-testid="managed-repository">
    <div class="min-w-0 flex-1">
      <p class="truncate font-medium">{{ repository.name ?? repository.identifier }}</p>
      <p class="truncate text-xs text-(--text-muted)">{{ repository.identifier }}</p>
    </div>
    <span class="text-xs text-(--text-muted)" :title="t('browse.tags')">
      <AppIcon :icon="['fas', 'tag']" aria-hidden="true"/> {{ n(repository.tags) }}
    </span>
    <span class="text-xs text-(--text-muted)">{{ t('manage.repositories.updated', {date: updated}) }}</span>
    <IconButton
      :icon="['fas', 'arrows-rotate']"
      :label="updateLabel"
      :disabled="busy || queued || cooldown !== null"
      data-testid="update-repository"
      @click="emit('update')"
    />
    <DeleteButton :label="t('manage.repositories.remove')" :disabled="busy" data-testid="remove-repository" @click="emit('remove')"/>
  </div>
</template>
