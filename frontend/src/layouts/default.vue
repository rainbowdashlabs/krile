<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import {createShellState, SHELL_STATE} from '@rainbowdashlabs/rainbow-ui'

/**
 * The frame of the public pages: a header with the page heading, the discovery link and the header controls, and the
 * footer.
 */
const {t} = useI18n()
const shell = createShellState(ref(false))
provide(SHELL_STATE, shell)
</script>

<template>
  <div class="flex min-h-screen flex-col">
    <AppHeader :title="shell.title.value" :subtitle="shell.subtitle.value">
      <nav :aria-label="t('nav.main')" class="flex items-center gap-4">
        <BaseLink to="/discover">{{ t('nav.discover') }}</BaseLink>
        <BaseLink to="/editor">{{ t('nav.editor') }}</BaseLink>
      </nav>
      <HeaderActions/>
    </AppHeader>
    <main class="mx-auto w-full max-w-5xl flex-1">
      <slot/>
    </main>
    <AppFooter>
      <FooterLinks/>
    </AppFooter>
  </div>
</template>
