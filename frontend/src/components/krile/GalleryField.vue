<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {DISCORD_LIMITS} from '@rainbowdashlabs/rainbow-ui/discord'
import type {GalleryImage} from '~/api/types'
import {type FieldErrors, fieldMessage} from '~/util/krile'

/**
 * The gallery of a card: up to ten images in the order the gallery shows them, each an https address with a
 * description read out in its place. The broken rules of an image are shown at its row; those of the whole gallery
 * belong to the field around it.
 */
const props = defineProps<{
  /** The broken rules of the form, with paths such as `images.2.url`. */
  errors: FieldErrors
  disabled?: boolean
}>()

const images = defineModel<GalleryImage[]>({required: true})

const {t} = useI18n()

function update(index: number, change: Partial<GalleryImage>) {
  images.value = images.value.map((image, position) => position === index ? {...image, ...change} : image)
}

function move(index: number, by: number) {
  const target = index + by
  if (target < 0 || target >= images.value.length) return
  const reordered = [...images.value]
  const [image] = reordered.splice(index, 1)
  if (image) reordered.splice(target, 0, image)
  images.value = reordered
}

function remove(index: number) {
  images.value = images.value.filter((_, position) => position !== index)
}

function add() {
  images.value = [...images.value, {url: '', description: null}]
}

function error(path: string): string | undefined {
  return props.errors[path] ? fieldMessage(t, props.errors, path) : undefined
}
</script>

<template>
  <div class="space-y-3" data-testid="krile-tag-images">
    <div v-for="(image, index) in images" :key="index" class="grid gap-2 sm:grid-cols-[2fr_1fr_auto_auto_auto] sm:items-start">
      <LabelledField :label="t('krile.tag.imageUrl', {number: index + 1})" :error="error(`images.${index}.url`)">
        <TextInput
            :model-value="image.url"
            :disabled="disabled"
            autocomplete="url"
            :data-testid="`krile-tag-image-url-${index}`"
            @update:model-value="value => update(index, {url: value ?? ''})"
        />
      </LabelledField>
      <LabelledField :label="t('krile.tag.imageDescription')" :error="error(`images.${index}.description`)">
        <TextInput
            :model-value="image.description ?? ''"
            :disabled="disabled"
            @update:model-value="value => update(index, {description: value?.trim() ? value : null})"
        />
      </LabelledField>
      <IconButton
          :icon="['fas', 'arrow-up']"
          :label="t('krile.tag.imageUp')"
          :disabled="disabled || index === 0"
          class="sm:mt-7"
          @click="move(index, -1)"
      />
      <IconButton
          :icon="['fas', 'arrow-down']"
          :label="t('krile.tag.imageDown')"
          :disabled="disabled || index === images.length - 1"
          class="sm:mt-7"
          @click="move(index, 1)"
      />
      <IconButton
          :icon="['fas', 'trash']"
          :label="t('krile.tag.imageRemove')"
          :disabled="disabled"
          class="sm:mt-7"
          @click="remove(index)"
      />
    </div>
    <SecondaryButton
        :icon="['fas', 'plus']"
        :disabled="disabled || images.length >= DISCORD_LIMITS.galleryItems"
        data-testid="krile-tag-image-add"
        @click="add"
    >
      {{ t('krile.tag.imageAdd') }}
    </SecondaryButton>
  </div>
</template>
