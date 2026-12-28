<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {ManagedRepository} from '~/api/types'
import {refusalTextKey, stepIndex} from '~/util/manage'

/**
 * Adds a repository to a guild by URL or identifier and shows the steps of the import while it runs.
 */
const props = defineProps<{
  guildId: string
  initial?: string | null
}>()

const emit = defineEmits<{
  added: [repository: ManagedRepository]
}>()

const {t} = useI18n()
const {addRepository} = useManageApi()

const source = ref(props.initial ?? '')
const step = ref(0)
const running = ref(false)
const failure = ref('')

const steps = computed(() => [
  {label: t('manage.steps.resolving')},
  {label: t('manage.steps.cloning')},
  {label: t('manage.steps.parsing')},
  {label: t('manage.steps.added')},
])

async function add() {
  if (running.value || source.value.trim() === '') return
  running.value = true
  failure.value = ''
  step.value = 0
  let finished = false
  try {
    await addRepository(props.guildId, source.value, line => {
      if (line.step) step.value = stepIndex(line.step)
      if (line.error) {
        finished = true
        failure.value = t(refusalTextKey(line.error.code))
      }
      if (line.repository) {
        finished = true
        step.value = stepIndex('ADDED')
        source.value = ''
        emit('added', line.repository)
      }
    })
    if (!finished) failure.value = t('manage.refusal.failed')
  } catch {
    failure.value = t('manage.refusal.failed')
  } finally {
    running.value = false
  }
}
</script>

<template>
  <form class="space-y-3" data-testid="add-repository" @submit.prevent="add">
    <LabelledField :label="t('manage.add.label')" :help="t('manage.add.help')" :error="failure || undefined">
      <div class="flex flex-wrap gap-2">
        <TextInput v-model="source" class="min-w-0 flex-1" :placeholder="t('manage.add.placeholder')" :disabled="running" data-testid="add-source"/>
        <PrimaryButton type="submit" :icon="['fas', 'plus']" :disabled="running || source.trim() === ''" data-testid="add-submit">
          {{ t('manage.add.submit') }}
        </PrimaryButton>
      </div>
    </LabelledField>
    <StepProgressBar v-if="running" v-model:current-step="step" :steps="steps"/>
  </form>
</template>
