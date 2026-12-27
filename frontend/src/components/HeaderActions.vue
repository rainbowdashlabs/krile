<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
/**
 * The controls at the right of every header: language, theme and the login or the account of the user.
 */
const {t} = useI18n()
const route = useRoute()
const {user, load, login, logout} = useSession()

onMounted(load)
</script>

<template>
  <LocaleSwitcher/>
  <ThemeToggle/>
  <ClientOnly>
    <AccountMenu v-if="user" :name="user.name" :avatar-url="user.avatarUrl" logout @logout="logout">
      <DropdownMenuItem :icon="['fas', 'server']" to="/manage">{{ t('nav.manage') }}</DropdownMenuItem>
      <DropdownMenuItem :icon="['fas', 'code-branch']" to="/owner">{{ t('nav.owner') }}</DropdownMenuItem>
      <DropdownMenuItem v-if="user.botOwner" :icon="['fas', 'gear']" to="/admin">{{ t('nav.admin') }}</DropdownMenuItem>
    </AccountMenu>
    <PrimaryButton v-else :icon="['fas', 'right-to-bracket']" data-testid="login" @click="login(route.fullPath)">
      {{ t('nav.login') }}
    </PrimaryButton>
  </ClientOnly>
</template>
