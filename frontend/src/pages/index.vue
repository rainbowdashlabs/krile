<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {Featured, FooterLinks} from '~/api/types'

/**
 * The start page: what Krile is, the invite, a search that opens the directory, and some public repositories, the
 * most used ones and a random pick. A login that did not finish returns here with `?login=failed`.
 */
const {t} = useI18n()
const route = useRoute()
const loginFailed = computed(() => route.query.login === 'failed')
const search = ref('')

const {data: links} = await useFetch<FooterLinks>('/api/v1/links')
const {data: featured, pending, error} = await useFetch<Featured>('/api/v1/featured')

useSeoMeta({
  description: () => t('home.intro'),
  ogTitle: () => t('app.name'),
  ogDescription: () => t('home.intro'),
})

function openDirectory() {
  const name = search.value.trim()
  return navigateTo({path: '/discover', query: name ? {name} : {}})
}
</script>

<template>
  <ViewContent :title="t('home.title')" :subtitle="t('home.subtitle')">
    <div class="space-y-8">
      <ErrorContainer v-if="loginFailed" data-testid="login-failed">{{ t('home.loginFailed') }}</ErrorContainer>
      <section class="space-y-4">
        <p>{{ t('home.intro') }}</p>
        <ButtonRow>
          <PrimaryButton v-if="links?.invite" :icon="['fas', 'plus']" :to="links.invite" data-testid="invite">
            {{ t('home.invite') }}
          </PrimaryButton>
          <SecondaryButton :icon="['fas', 'compass']" to="/discover">{{ t('nav.discover') }}</SecondaryButton>
        </ButtonRow>
        <form role="search" @submit.prevent="openDirectory">
          <SearchInput v-model="search" :placeholder="t('home.search')" data-testid="home-search"/>
        </form>
      </section>
      <AsyncSection :loading="pending" :error="error ? t('browse.loadFailed') : ''">
        <div class="grid gap-8 md:grid-cols-2">
          <section class="space-y-3" data-testid="popular">
            <SectionHeader>{{ t('home.popular') }}</SectionHeader>
            <EmptyState v-if="!featured?.popular.length" compact :message="t('home.noRepositories')"/>
            <BrowseRepositoryCard v-for="repository in featured?.popular" :key="repository.id" :repository="repository"/>
          </section>
          <section class="space-y-3" data-testid="random">
            <SectionHeader>{{ t('home.random') }}</SectionHeader>
            <EmptyState v-if="!featured?.random.length" compact :message="t('home.noRepositories')"/>
            <BrowseRepositoryCard v-for="repository in featured?.random" :key="repository.id" :repository="repository"/>
          </section>
        </div>
      </AsyncSection>
    </div>
  </ViewContent>
</template>
