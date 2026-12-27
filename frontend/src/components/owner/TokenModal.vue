<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {CreatedToken} from '~/api/types'

/**
 * A token that was just created, with the address it requests updates at. Krile keeps only a hash of it, so this is
 * the one time it is visible.
 */
const open = defineModel<boolean>({required: true})

defineProps<{
  identifier: string
  token: CreatedToken | null
}>()

const {t} = useI18n()
</script>

<template>
  <Modal v-model="open">
    <div v-if="token" class="space-y-4" data-testid="token-modal">
      <SubHeader>{{ t('owner.token.title', {repository: identifier}) }}</SubHeader>
      <Alert variant="info">{{ t('owner.token.once') }}</Alert>
      <LabelledField :label="t('owner.token.token')">
        <CodeSnippet block copyable data-testid="token-value">{{ token.token }}</CodeSnippet>
      </LabelledField>
      <LabelledField :label="t('owner.token.url')" :help="t('owner.token.howTo')">
        <CodeSnippet block copyable data-testid="token-url">{{ token.url }}</CodeSnippet>
      </LabelledField>
      <ButtonRow align="end">
        <PrimaryButton data-testid="token-done" @click="open = false">{{ t('owner.token.done') }}</PrimaryButton>
      </ButtonRow>
    </div>
  </Modal>
</template>
