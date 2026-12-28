<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {OwnedRepository} from '~/api/types'
import {repositoryRoute} from '~/util/browse'
import {isKrileIdentifier} from '~/util/krile'
import {cooldownMinutes, serverCountKey} from '~/util/manage'

/**
 * One repository of its owner: whether its updates work, what Krile serves of it, where it reports, and the actions
 * on it. An update asked for in this visit keeps its button off until the page loads again. A repository on Krile is
 * always current, so it shows no update state and links to its editor instead of the update and token actions.
 */
const props = defineProps<{
  repository: OwnedRepository
  now: number
  busy?: boolean
  queued?: boolean
}>()

const emit = defineEmits<{
  update: []
  createToken: []
  revokeToken: []
  remove: []
}>()

const {t, d, n} = useI18n()

const krile = computed(() => isKrileIdentifier(props.repository.identifier))
const cooldown = computed(() => cooldownMinutes(props.repository.nextUpdate, props.now))
const updateLabel = computed(() => {
  if (props.queued) return t('manage.repositories.updateQueued')
  if (cooldown.value) return t('manage.repositories.cooldown', {minutes: cooldown.value})
  return t('manage.repositories.update')
})

function date(value: string | null) {
  return value ? d(new Date(value), {dateStyle: 'medium', timeStyle: 'short'}) : t('repository.never')
}

const served = computed(() => props.repository.commit
    ? t('owner.served', {branch: props.repository.branch ?? '', commit: props.repository.commit.slice(0, 7)})
    : t('repository.never'))

const reports = computed(() => {
  const guild = props.repository.guild
  if (!guild) return t('owner.reports.noGuild')
  if (!guild.name) return t('owner.reports.krileMissing', {guild: guild.id})
  if (!guild.reportChannel) return t('owner.reports.noChannel', {guild: guild.name})
  if (!guild.canPost) return t('owner.reports.cannotPost', {guild: guild.name, channel: guild.reportChannel})
  return t('owner.reports.channel', {guild: guild.name, channel: guild.reportChannel})
})
</script>

<template>
  <article class="space-y-3 rounded-theme border border-(--border) bg-(--bg-accent) p-4" data-testid="owned-repository">
    <div class="flex flex-wrap items-baseline justify-between gap-2">
      <NuxtLink :to="repositoryRoute(repository.identifier)" class="font-medium hover:text-primary">
        {{ repository.name ?? repository.identifier }}
      </NuxtLink>
      <span class="text-xs text-(--text-muted)">{{ repository.identifier }}</span>
    </div>
    <div v-if="!krile && repository.status" class="space-y-1" data-testid="owned-status">
      <ErrorBadge>{{ t('owner.failing') }}</ErrorBadge>
      <CodeSnippet block>{{ repository.status }}</CodeSnippet>
    </div>
    <SuccessBadge v-else-if="!krile">{{ t('owner.working') }}</SuccessBadge>
    <dl class="grid gap-x-6 gap-y-1 text-sm sm:grid-cols-2">
      <div v-if="!krile"><dt class="inline text-(--text-muted)">{{ t('owner.checked') }}:</dt> <dd class="inline">{{ date(repository.checked) }}</dd></div>
      <div><dt class="inline text-(--text-muted)">{{ t('repository.updated') }}:</dt> <dd class="inline">{{ date(repository.updated) }}</dd></div>
      <div v-if="!krile"><dt class="inline text-(--text-muted)">{{ t('owner.version') }}:</dt> <dd class="inline font-mono">{{ served }}</dd></div>
      <div><dt class="inline text-(--text-muted)">{{ t('owner.usage') }}:</dt> <dd class="inline">{{ t(serverCountKey(repository.guilds), {count: n(repository.guilds)}) }}</dd></div>
      <div class="sm:col-span-2" data-testid="owned-reports"><dt class="inline text-(--text-muted)">{{ t('owner.reports.label') }}:</dt> <dd class="inline">{{ reports }}</dd></div>
    </dl>
    <ButtonRow>
      <AppLink v-if="krile" :href="`/owner/krile/${repository.id}`" :icon="['fas', 'pen']" data-testid="owned-edit">{{ t('krile.edit') }}</AppLink>
      <SecondaryButton v-if="!krile" :icon="['fas', 'arrows-rotate']" :disabled="busy || queued || cooldown !== null" data-testid="owned-update" @click="emit('update')">
        {{ updateLabel }}
      </SecondaryButton>
      <SecondaryButton v-if="!krile" :icon="['fas', 'key']" :disabled="busy" data-testid="owned-token-create" @click="emit('createToken')">
        {{ repository.token ? t('owner.token.replace') : t('owner.token.create') }}
      </SecondaryButton>
      <SecondaryButton v-if="!krile && repository.token" :disabled="busy" data-testid="owned-token-revoke" @click="emit('revokeToken')">
        {{ t('owner.token.revoke') }}
      </SecondaryButton>
      <ErrorButton :icon="['fas', 'trash']" :disabled="busy" data-testid="owned-delete" @click="emit('remove')">
        {{ t('owner.delete') }}
      </ErrorButton>
    </ButtonRow>
  </article>
</template>
