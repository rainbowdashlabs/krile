<!--
  -     SPDX-License-Identifier: AGPL-3.0-only
  -
  -     Copyright (C) RainbowDashLabs and Contributor
  -->
<script lang="ts" setup>
import type {RepositoryPage, TagPage} from '~/api/types'
import {apiParamsOf, FILTERS, pageCountOf, PAGE_SIZE, queryOf, type SearchKind, type SearchState, searchOf} from '~/util/browse'

/**
 * The directory of public repositories and their tags. The address holds the search, so a search can be linked to
 * and the browser's back button returns to the previous one. Filters apply when the form is sent; the page changes
 * at once. A page past the last one, as an old link can hold after results went away, returns to the first page.
 */
const {t} = useI18n()
const route = useRoute()

const search = computed(() => searchOf(route.query))
const draft = reactive<SearchState>({...search.value})
watch(search, value => Object.assign(draft, value))

const tabs = computed(() => [
  {key: 'repositories', label: t('discover.repositories')},
  {key: 'tags', label: t('discover.tags')},
])

const endpoint = computed(() => search.value.kind === 'tags' ? '/api/v1/tags' : '/api/v1/repositories')
const params = computed(() => apiParamsOf(search.value))
const {data, pending, error} = await useFetch<RepositoryPage | TagPage>(endpoint, {query: params})

const repositories = computed(() => search.value.kind === 'repositories' ? (data.value as RepositoryPage | null)?.entries ?? [] : [])
const tags = computed(() => search.value.kind === 'tags' ? (data.value as TagPage | null)?.entries ?? [] : [])
const total = computed(() => data.value?.total ?? 0)

const categorySuggestion = computed(() => draft.kind === 'tags' ? 'tag-category' : 'repository-category')
const {data: categories} = await useFetch<string[]>(() => `/api/v1/suggestions/${categorySuggestion.value}`, {default: () => []})
const {data: languages} = await useFetch<string[]>('/api/v1/suggestions/language', {default: () => []})
const {data: platforms} = await useFetch<string[]>('/api/v1/suggestions/platform', {default: () => []})
const {data: users} = await useFetch<string[]>('/api/v1/suggestions/user', {default: () => []})

function optionsOf(values: string[]) {
  return [{value: '', label: t('discover.any')}, ...values.map(value => ({value, label: value}))]
}

function show(state: SearchState) {
  return navigateTo({path: '/discover', query: queryOf(state)})
}

function apply() {
  return show({...draft, page: 1})
}

function switchKind(kind: string) {
  return show({...searchOf({}), kind: kind as SearchKind, name: draft.name})
}

const page = computed({
  get: () => search.value.page,
  set: value => show({...search.value, page: value}),
})

watch(data, value => {
  if (value && value.total === 0 && search.value.page > 1) {
    return navigateTo({path: '/discover', query: queryOf({...search.value, page: 1})}, {replace: true})
  }
}, {immediate: true})

useSeoMeta({
  description: () => t('discover.subtitle'),
  ogTitle: () => t('discover.title'),
  ogDescription: () => t('discover.subtitle'),
})
</script>

<template>
  <ViewContent :title="t('discover.title')" :subtitle="t('discover.subtitle')">
    <div class="space-y-6">
      <TabBar :model-value="search.kind" :tabs="tabs" @update:model-value="switchKind"/>
      <form class="space-y-4" role="search" data-testid="discover-filters" @submit.prevent="apply">
        <SearchInput v-model="draft.name" :placeholder="t('discover.name')" data-testid="discover-name"/>
        <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <LabelledField :label="t('discover.category')">
            <SearchSelectInput v-model="draft.category" :options="optionsOf(categories)"/>
          </LabelledField>
          <LabelledField :label="t('discover.language')">
            <SearchSelectInput v-model="draft.language" :options="optionsOf(languages)"/>
          </LabelledField>
          <template v-if="FILTERS[draft.kind].includes('platform')">
            <LabelledField :label="t('discover.platform')">
              <SearchSelectInput v-model="draft.platform" :options="optionsOf(platforms)"/>
            </LabelledField>
            <LabelledField :label="t('discover.user')">
              <SearchSelectInput v-model="draft.user" :options="optionsOf(users)"/>
            </LabelledField>
          </template>
        </div>
        <PrimaryButton :icon="['fas', 'magnifying-glass']" type="submit" data-testid="discover-apply">
          {{ t('discover.apply') }}
        </PrimaryButton>
      </form>
      <AsyncSection :loading="pending" :error="error ? t('browse.loadFailed') : ''" :empty="total === 0" :empty-message="t('discover.noResults')">
        <div class="space-y-3" data-testid="discover-results">
          <BrowseRepositoryCard v-for="repository in repositories" :key="repository.id" :repository="repository"/>
          <BrowseTagCard v-for="tag in tags" :key="tag.id" :tag="tag" show-repository/>
        </div>
        <Pagination
            v-model="page"
            :label="t('discover.pages')"
            :page-count="pageCountOf(total)"
            :page-size="PAGE_SIZE"
            :total="total"
            class="mt-4"
        />
      </AsyncSection>
    </div>
  </ViewContent>
</template>
