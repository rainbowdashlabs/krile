<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {showToast, useConfirmAction} from '@rainbowdashlabs/rainbow-ui'
import type {ProposalReview} from '~/api/types'
import {proposalKindKey, proposalStatusKey, tagPatch} from '~/util/krile'
import {refusalCodeOf, refusalTextKey} from '~/util/manage'

/**
 * One proposal for the owners of a repository on Krile: what it changes against the revision it started from and,
 * when the tag was saved since, against the tag as it is now. A proposal of a new tag whose id was taken since, or of
 * a change to a tag that is gone, can only be rejected. Accepting sends the revision the owner reviewed against,
 * so a save in between refuses it and the page loads again; rejecting takes an optional message to the author.
 */
definePageMeta({layout: 'owner'})
const {t} = useI18n()
const route = useRoute()
const {client} = useManageApi()

const repositoryId = computed(() => Number(route.params.repositoryId))
const proposalId = computed(() => Number(route.params.proposalId))
const path = computed(() => `/api/v1/krile/repositories/${repositoryId.value}/proposals/${proposalId.value}`)

const {data: review, error, refresh} = await useFetch<ProposalReview>(path)

const proposal = computed(() => review.value?.proposal)
const changes = computed(() => review.value ? tagPatch(review.value.base, review.value.proposed) : '')
const changedSince = computed(() => {
  const value = review.value
  if (!value?.current || value.proposal.baseRevision === null) return false
  return value.current.revision !== value.proposal.baseRevision
})
const sinceNow = computed(() => review.value?.current ? tagPatch(review.value.current.tag, review.value.proposed) : '')
const gone = computed(() => {
  const value = review.value
  return Boolean(value && value.proposal.kind !== 'CREATE' && !value.current)
})
const taken = computed(() => Boolean(review.value?.proposal.kind === 'CREATE' && review.value.current))
const author = computed(() => proposal.value?.author?.name ?? proposal.value?.authorId ?? '')

const busy = ref(false)
const reason = ref('')

async function act(action: () => Promise<unknown>, success: string) {
  busy.value = true
  try {
    await action()
    showToast(t(success), 'success')
    await navigateTo(`/owner/krile/${repositoryId.value}/proposals`)
  } catch (failure) {
    showToast(t(refusalTextKey(refusalCodeOf(failure))), 'error')
    await refresh()
  } finally {
    busy.value = false
  }
}

function accept() {
  return act(() => client.post(`${path.value}/accept`, {revision: review.value?.current?.revision ?? null}),
      'proposals.review.accepted')
}

const rejecting = useConfirmAction<number>({
  onConfirm: async () => act(() => client.post(`${path.value}/reject`, {message: reason.value.trim() || null}),
      'proposals.review.rejected'),
})
</script>

<template>
  <ViewContent
    :title="proposal ? t(proposalKindKey(proposal.kind), {tag: proposal.tagId}) : t('proposals.review.title')"
    :subtitle="proposal ? t('proposals.review.by', {name: author}) : undefined"
  >
    <FailureAlert v-if="error" :message="t('browse.loadFailed')"/>
    <div v-else-if="review && proposal" class="space-y-6" data-testid="proposal-review">
      <div class="flex flex-wrap items-center gap-3">
        <PillBadge data-testid="proposal-review-status">{{ t(proposalStatusKey(proposal.status)) }}</PillBadge>
        <MutedText v-if="proposal.baseRevision !== null">{{ t('proposals.review.against', {revision: proposal.baseRevision}) }}</MutedText>
      </div>
      <section v-if="proposal.message" class="space-y-2">
        <SectionLabel>{{ t('proposals.review.message') }}</SectionLabel>
        <p class="whitespace-pre-wrap" data-testid="proposal-review-message">{{ proposal.message }}</p>
      </section>
      <section class="space-y-2">
        <SectionLabel>{{ t('proposals.review.changes') }}</SectionLabel>
        <DiffView :patch="changes" compact data-testid="proposal-review-diff"/>
      </section>
      <template v-if="proposal.status === 'OPEN'">
        <InfoContainer v-if="gone" data-testid="proposal-review-gone">{{ t('proposals.review.gone') }}</InfoContainer>
        <InfoContainer v-else-if="taken" data-testid="proposal-review-taken">{{ t('proposals.review.taken') }}</InfoContainer>
        <section v-else-if="changedSince && review.current" class="space-y-2" data-testid="proposal-review-changed">
          <Alert variant="info">{{ t('proposals.review.changedSince', {revision: review.current.revision}) }}</Alert>
          <SectionLabel>{{ t('proposals.review.sinceNow') }}</SectionLabel>
          <DiffView :patch="sinceNow" compact/>
        </section>
        <ButtonRow>
          <PrimaryButton :disabled="busy || gone || taken" data-testid="proposal-accept" @click="accept">{{ t('proposals.review.accept') }}</PrimaryButton>
          <ErrorButton :disabled="busy" data-testid="proposal-reject" @click="rejecting.request(proposal.id)">{{ t('proposals.review.reject') }}</ErrorButton>
        </ButtonRow>
      </template>
      <MutedText v-else-if="proposal.reviewMessage">{{ t('proposals.reply', {message: proposal.reviewMessage}) }}</MutedText>
    </div>
    <Spinner v-else size="lg"/>
    <ConfirmDeleteModal
      v-model="rejecting.show.value"
      :title="t('proposals.review.rejectTitle')"
      :confirm-label="t('proposals.review.reject')"
      :message="t('proposals.review.rejectMessage')"
      confirm-test-id="proposal-reject-confirm"
      @confirm="rejecting.confirm"
    >
      <TextAreaInput v-model="reason" :rows="3" :maxlength="1000" :aria-label="t('proposals.review.rejectMessage')" data-testid="proposal-reject-message"/>
    </ConfirmDeleteModal>
  </ViewContent>
</template>
