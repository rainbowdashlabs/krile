<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {KrileRepositorySettings, Visibility} from '~/api/types'
import {type FieldErrors, fieldMessage} from '~/util/krile'

/**
 * The fields of a repository on Krile, except its owners. An empty text field stores nothing.
 */
const props = defineProps<{
  errors: FieldErrors
  /** What precedes the names of these fields in the errors, such as `settings.` on creation. */
  prefix?: string
  disabled?: boolean
}>()

const settings = defineModel<KrileRepositorySettings>({required: true})

const {t} = useI18n()

type TextField = 'name' | 'description' | 'language' | 'guild' | 'invite'

function text(field: TextField) {
  return computed({
    get: () => settings.value[field] ?? '',
    set: value => {
      settings.value = {...settings.value, [field]: value.trim() ? value : null}
    },
  })
}

const name = text('name')
const description = text('description')
const language = text('language')
const guild = text('guild')
const invite = text('invite')

const visibility = computed({
  get: () => settings.value.visibility,
  set: (value: Visibility) => {
    settings.value = {...settings.value, visibility: value}
  },
})

const categories = computed({
  get: () => settings.value.categories,
  set: (value: string[]) => {
    settings.value = {...settings.value, categories: value}
  },
})

function error(field: string): string | undefined {
  return fieldMessage(t, props.errors, (props.prefix ?? '') + field)
}

const VISIBILITIES: Readonly<Record<Visibility, string>> = {
  PUBLIC: 'krile.settings.public',
  UNLISTED: 'krile.settings.unlisted',
  PRIVATE: 'krile.settings.private',
}
</script>

<template>
  <div class="space-y-4" data-testid="krile-settings">
    <LabelledField :label="t('krile.settings.name')" hint :error="error('name')">
      <TextInput v-model="name" :disabled="disabled" data-testid="krile-settings-name"/>
    </LabelledField>
    <LabelledField :label="t('krile.settings.description')" hint :error="error('description')">
      <TextAreaInput v-model="description" :rows="3" :disabled="disabled" data-testid="krile-settings-description"/>
    </LabelledField>
    <LabelledField :label="t('krile.settings.visibility')" :help="t('krile.settings.visibilityHelp')" :error="error('visibility')">
      <SelectInput v-model="visibility" :disabled="disabled" data-testid="krile-settings-visibility">
        <option v-for="(key, value) in VISIBILITIES" :key="value" :value="value">{{ t(key) }}</option>
      </SelectInput>
    </LabelledField>
    <LabelledField :label="t('krile.settings.language')" hint :error="error('language')">
      <TextInput v-model="language" :disabled="disabled" data-testid="krile-settings-language"/>
    </LabelledField>
    <LabelledField :label="t('krile.settings.categories')" hint :error="error('categories')">
      <TagPicker v-model="categories" :disabled="disabled"/>
    </LabelledField>
    <LabelledField :label="t('krile.settings.guild')" hint :help="t('krile.settings.guildHelp')" :error="error('guild')">
      <TextInput v-model="guild" :disabled="disabled" autocomplete="off"/>
    </LabelledField>
    <LabelledField :label="t('krile.settings.invite')" hint :error="error('invite')">
      <TextInput v-model="invite" :disabled="disabled" autocomplete="url"/>
    </LabelledField>
  </div>
</template>
