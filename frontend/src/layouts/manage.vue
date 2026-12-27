<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {NavEntry} from '@rainbowdashlabs/rainbow-ui'
import type {GuildEntry} from '~/api/types'
import {switchableGuilds} from '~/util/manage'

/**
 * The frame of the pages below `/manage`: the guild switcher above the pages of the guild picked in the address.
 */
const {t} = useI18n()
const route = useRoute()

const guildId = computed(() => typeof route.params.guildId === 'string' ? route.params.guildId : null)
const {data: guilds} = await useFetch<GuildEntry[]>('/api/v1/guilds', {key: 'manage-guilds', default: () => []})
const switchable = computed(() => switchableGuilds(guilds.value))

const entries = computed<NavEntry[]>(() => {
  const servers: NavEntry = {kind: 'link', key: 'manage', label: t('nav.manage'), to: '/manage', icon: ['fas', 'server']}
  const discover: NavEntry = {kind: 'link', key: 'discover', label: t('nav.discover'), to: '/discover', icon: ['fas', 'compass']}
  if (!guildId.value) return [servers, discover]
  const base = `/manage/${guildId.value}`
  return [
    servers,
    {kind: 'link', key: 'repositories', label: t('manage.nav.repositories'), to: base, icon: ['fas', 'book']},
    {kind: 'link', key: 'reports', label: t('manage.nav.reports'), to: `${base}/reports`, icon: ['fas', 'bullhorn']},
    {kind: 'link', key: 'usage', label: t('manage.nav.usage'), to: `${base}/usage`, icon: ['fas', 'chart-simple']},
    discover,
  ]
})

function switchGuild(id: string) {
  const rest = guildId.value ? route.path.slice(`/manage/${guildId.value}`.length) : ''
  return navigateTo(`/manage/${id}${rest}`)
}
</script>

<template>
  <AreaShell :entries="entries">
    <template #sidebar-top="{collapsed}">
      <div v-if="!collapsed" class="px-3 pb-3">
        <GuildSwitcher
          :guilds="switchable"
          :current="guildId"
          :label="t('manage.switcher')"
          :placeholder="t('manage.pick')"
          :empty-label="t('manage.noGuilds')"
          @switch="switchGuild"
        />
      </div>
    </template>
    <slot/>
  </AreaShell>
</template>
