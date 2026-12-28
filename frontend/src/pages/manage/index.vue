<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {GuildEntry} from '~/api/types'

/**
 * The servers the user administrates. A server with Krile opens its management, keeping a repository picked on a
 * public page; a server without Krile offers the invite.
 */
definePageMeta({layout: 'manage'})
const {t} = useI18n()
const route = useRoute()

const {data: guilds, pending, error} = await useFetch<GuildEntry[]>('/api/v1/guilds', {key: 'manage-guilds', default: () => []})
const repository = computed(() => typeof route.query.repository === 'string' ? route.query.repository : null)

function manageLink(guild: GuildEntry) {
  return {path: `/manage/${guild.id}`, query: repository.value ? {repository: repository.value} : {}}
}
</script>

<template>
  <ViewContent :title="t('manage.title')" :subtitle="t('manage.subtitle')">
    <InfoContainer v-if="repository" class="mb-4">{{ t('manage.pickFor', {repository}) }}</InfoContainer>
    <AsyncSection
      :loading="pending"
      :error="error ? t('browse.loadFailed') : undefined"
      :empty="guilds.length === 0"
      :empty-message="t('manage.noAdministrated')"
    >
      <ul class="grid gap-3 sm:grid-cols-2">
        <li v-for="guild in guilds" :key="guild.id" class="flex items-center gap-3 rounded-theme border border-(--border) bg-(--bg-accent) p-3">
          <ManageGuildIcon :guild="guild"/>
          <span class="min-w-0 flex-1 truncate font-medium">{{ guild.name }}</span>
          <PrimaryButton v-if="guild.krile" :to="manageLink(guild)" :data-testid="`manage-${guild.id}`">{{ t('manage.open') }}</PrimaryButton>
          <SecondaryButton v-else-if="guild.invite" :to="guild.invite" :icon="['fas', 'plus']" :data-testid="`invite-${guild.id}`">
            {{ t('manage.invite') }}
          </SecondaryButton>
        </li>
      </ul>
    </AsyncSection>
  </ViewContent>
</template>
