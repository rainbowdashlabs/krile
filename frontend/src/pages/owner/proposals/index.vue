<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast, useConfirmAction} from '@rainbowdashlabs/rainbow-ui'
import type {ProposalEntry} from '~/api/types'
import {proposalKindKey, proposalStatusKey} from '~/util/krile'
import {refusalCodeOf, refusalTextKey} from '~/util/manage'
import {repositoryRoute, tagRoute} from '~/util/browse'

/**
 * The proposals of the logged in user, the latest first, with where each stands and the reply of the owners to a
 * rejected one. Open proposals come first and can be withdrawn; finished ones follow in their own section.
 */
definePageMeta({layout: 'owner'})
const {t, d} = useI18n()
const {client} = useManageApi()

const {data: proposals, pending, error, refresh} = await useFetch<ProposalEntry[]>('/api/v1/proposals', {
  default: () => [],
})

const withdrawing = useConfirmAction<ProposalEntry>({
  onConfirm: async proposal => {
    try {
      await client.post(`/api/v1/proposals/${proposal.id}/withdraw`)
      showToast(t('proposals.withdrawn'), 'success')
    } catch (failure) {
      showToast(t(refusalTextKey(refusalCodeOf(failure))), 'error')
    }
    await refresh()
  },
})

const groups = computed(() => [
  {key: 'open', title: t('proposals.open'), entries: proposals.value.filter(proposal => proposal.status === 'OPEN')},
  {key: 'finished', title: t('proposals.finished'), entries: proposals.value.filter(proposal => proposal.status !== 'OPEN')},
].filter(group => group.entries.length > 0))

function target(proposal: ProposalEntry) {
  if (proposal.kind === 'CREATE' && proposal.status !== 'ACCEPTED') return repositoryRoute(proposal.repository)
  if (proposal.kind === 'DELETE' && proposal.status === 'ACCEPTED') return repositoryRoute(proposal.repository)
  return tagRoute(proposal.repository, proposal.tagId)
}
</script>

<template>
  <ViewContent :title="t('proposals.title')" :subtitle="t('proposals.subtitle')">
    <AsyncSection
      :loading="pending"
      :error="error ? t('browse.loadFailed') : undefined"
      :empty="proposals.length === 0"
      :empty-message="t('proposals.empty')"
    >
      <div class="space-y-8">
        <section v-for="group in groups" :key="group.key" class="space-y-3" :data-testid="`proposal-group-${group.key}`">
          <SectionHeader>{{ group.title }}</SectionHeader>
          <ul class="space-y-3" data-testid="proposal-list">
            <li v-for="proposal in group.entries" :key="proposal.id" class="rounded border border-(--border) p-4" data-testid="proposal-entry">
              <div class="flex flex-wrap items-start justify-between gap-3">
                <div class="flex flex-col gap-1">
                  <BaseLink :to="target(proposal)" class="font-medium text-(--link) hover:underline">
                    {{ t(proposalKindKey(proposal.kind), {tag: proposal.tagId}) }}
                  </BaseLink>
                  <MutedText>{{ proposal.repository }} · {{ t('proposals.proposed', {date: d(new Date(proposal.created), {dateStyle: 'medium'})}) }}</MutedText>
                </div>
                <div class="flex items-center gap-3">
                  <PillBadge data-testid="proposal-status">{{ t(proposalStatusKey(proposal.status)) }}</PillBadge>
                  <SecondaryButton
                    v-if="proposal.status === 'OPEN'"
                    data-testid="proposal-withdraw"
                    @click="withdrawing.request(proposal)"
                  >{{ t('proposals.withdraw') }}</SecondaryButton>
                </div>
              </div>
              <MutedText v-if="proposal.reviewMessage" class="mt-2">{{ t('proposals.reply', {message: proposal.reviewMessage}) }}</MutedText>
            </li>
          </ul>
        </section>
      </div>
    </AsyncSection>
    <ConfirmDeleteModal
      v-model="withdrawing.show.value"
      neutral
      :title="t('proposals.withdraw')"
      :confirm-label="t('proposals.withdraw')"
      :message="t(proposalKindKey(withdrawing.target.value?.kind ?? 'CREATE'), {tag: withdrawing.target.value?.tagId ?? ''})"
      confirm-test-id="proposal-withdraw-confirm"
      @confirm="withdrawing.confirm"
    />
  </ViewContent>
</template>
