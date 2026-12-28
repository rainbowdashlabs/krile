<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {useConfirmAction} from '@rainbowdashlabs/rainbow-ui'
import type {DiscordUser} from '~/api/types'
import {type FieldErrors, fieldMessage} from '~/util/krile'
import {refusalCodeOf, refusalTextKey} from '~/util/manage'

/**
 * The owners of a repository on Krile, by their Discord user ids, with the name and avatar of each. A new owner is
 * added by id once Discord knows the user. Removing oneself asks first, since an owner who is no longer one can not
 * open the repository again; bot owners can, so they are not asked.
 */
const props = defineProps<{
  repositoryId: number
  errors: FieldErrors
  /** The path of the owners in the errors, such as `owners` or `settings.owners`. */
  field: string
  disabled?: boolean
}>()

const owners = defineModel<string[]>({required: true})

const {t} = useI18n()
const {client} = useManageApi()
const {user} = useSession()
const users = ref<Record<string, DiscordUser | null>>({})
const adding = ref('')
const addError = ref('')
const looking = ref(false)

/**
 * Looks a user up once per visit. Only a user Discord does not know is remembered as missing; a failed lookup is
 * tried again next time.
 *
 * @param id the Discord id of the user
 * @returns the user, null when Discord does not know them
 * @throws the failure of a lookup that went wrong for another reason
 */
async function lookUp(id: string): Promise<DiscordUser | null> {
  if (id in users.value) return users.value[id] ?? null
  try {
    const {data} = await client.get<DiscordUser>(`/api/v1/krile/repositories/${props.repositoryId}/users/${id}`)
    users.value = {...users.value, [id]: data}
    return data
  } catch (failure) {
    if (refusalCodeOf(failure) !== 'not-found') throw failure
    users.value = {...users.value, [id]: null}
    return null
  }
}

watch(owners, ids => {
  for (const id of ids) lookUp(id).catch(() => undefined)
}, {immediate: true})

async function add() {
  const id = adding.value.trim()
  addError.value = ''
  if (!/^\d{1,20}$/.test(id)) {
    addError.value = t('krile.field.invalidFormat')
    return
  }
  if (owners.value.includes(id)) {
    addError.value = t('krile.field.duplicate')
    return
  }
  looking.value = true
  try {
    if (!await lookUp(id)) {
      addError.value = t('krile.owners.unknown')
      return
    }
    owners.value = [...owners.value, id]
    adding.value = ''
  } catch (failure) {
    const code = refusalCodeOf(failure)
    addError.value = code === 'rate-limited' ? t(refusalTextKey(code)) : t('krile.owners.lookupFailed')
  } finally {
    looking.value = false
  }
}

function drop(id: string) {
  owners.value = owners.value.filter(owner => owner !== id)
}

const leaving = useConfirmAction<string>({
  onConfirm: async id => drop(id),
})

function remove(id: string) {
  if (id === user.value?.id && !user.value.botOwner) leaving.request(id)
  else drop(id)
}

function nameOf(id: string): string {
  if (id === user.value?.id) return t('krile.owners.you')
  return users.value[id]?.name ?? id
}

const listMessage = computed(() => fieldMessage(t, props.errors, props.field))
</script>

<template>
  <div class="space-y-3" data-testid="krile-owners">
    <MutedText>{{ t('krile.owners.help') }}</MutedText>
    <ul class="space-y-2">
      <li v-for="id in owners" :key="id" class="flex items-center gap-3" data-testid="krile-owner">
        <img v-if="users[id]?.avatarUrl" :src="users[id]?.avatarUrl" alt="" class="h-8 w-8 rounded-full"/>
        <span class="min-w-0 flex-1">
          <span class="block truncate">{{ nameOf(id) }}</span>
          <span class="block font-mono text-xs text-(--text-muted)">{{ id }}</span>
        </span>
        <MutedIconButton
            :icon="['fas', 'xmark']"
            :label="t('krile.owners.remove', {name: nameOf(id)})"
            :disabled="disabled || owners.length === 1"
            @click="remove(id)"
        />
      </li>
    </ul>
    <p v-if="listMessage" class="text-sm text-error" role="alert" data-testid="krile-owners-error">{{ listMessage }}</p>
    <form class="flex flex-wrap items-end gap-2" @submit.prevent="add">
      <LabelledField :label="t('krile.owners.userId')" :error="addError || undefined" class="min-w-0 flex-1">
        <TextInput v-model="adding" :disabled="disabled || looking" autocomplete="off" data-testid="krile-owner-id"/>
      </LabelledField>
      <SecondaryButton type="submit" :icon="['fas', 'plus']" :disabled="disabled || looking || !adding.trim()" data-testid="krile-owner-add">
        {{ t('krile.owners.add') }}
      </SecondaryButton>
    </form>
    <ConfirmDeleteModal
        v-model="leaving.show.value"
        :title="t('krile.owners.leaveTitle')"
        :confirm-label="t('krile.owners.leaveConfirmLabel')"
        :message="t('krile.owners.leaveConfirm')"
        confirm-test-id="krile-owner-leave-confirm"
        @confirm="leaving.confirm"
    />
  </div>
</template>
