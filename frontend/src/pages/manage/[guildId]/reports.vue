<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {channelsOf, refusalCodeOf, refusalTextKey} from '~/util/manage'

/**
 * The channel Krile posts update problems of the guild's repositories in, or none to post nothing.
 */
definePageMeta({layout: 'manage'})
const {t} = useI18n()
const {client} = useManageApi()
const {guildId, guild, refresh} = await useManagedGuild()

const endpoint = computed(() => `/api/v1/guilds/${guildId.value}/report-channel`)
const channels = computed(() => guild.value ? channelsOf(guild.value) : [])
const channel = ref(guild.value?.reportChannel ?? '')
watch(() => guild.value?.reportChannel, value => {
  channel.value = value ?? ''
})

const {run: save, running, error} = useAsyncAction(async () => {
  try {
    if (channel.value === '') await client.delete(endpoint.value)
    else await client.put(endpoint.value, {channelId: channel.value})
  } catch (cause) {
    throw new Error(t(refusalTextKey(refusalCodeOf(cause))), {cause})
  }
  await refresh()
  showToast(t('manage.reports.saved'), 'success')
}, {formatError: cause => cause instanceof Error ? cause.message : t('manage.refusal.failed')})
</script>

<template>
  <ViewContent :title="guild?.name ?? t('manage.title')" :subtitle="t('manage.reports.subtitle')">
    <form class="max-w-xl space-y-4" data-testid="report-channel" @submit.prevent="save">
      <LabelledField :label="t('manage.reports.channel')" :help="t('manage.reports.help')" :error="error || undefined">
        <ChannelSelect
          v-model="channel"
          :channels="channels"
          :disabled="running"
          :none-label="t('manage.reports.none')"
          :placeholder="t('manage.reports.pick')"
        />
      </LabelledField>
      <PrimaryButton type="submit" :disabled="running" data-testid="report-save">{{ t('manage.reports.save') }}</PrimaryButton>
    </form>
  </ViewContent>
</template>
