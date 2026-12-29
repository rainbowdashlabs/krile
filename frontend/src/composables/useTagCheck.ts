/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {useDebounceFn} from '@vueuse/core'
import {createClient} from '~/api/client'
import type {TagPreview, TagPreviewInput} from '~/api/types'

/**
 * Checks the content of a tag on the backend while it is written, by the rules of the import and of saving, so an
 * editor shows what Discord or the import would refuse before anyone saves. The check needs no login. Requests wait
 * until typing pauses, and only the answer to the latest one is kept; a change of the type drops the answer for the
 * type before, so it is not shown for the new one. A card comes back with the bot's words in the page's language.
 *
 * @param input the content to check, or null while there is nothing to check
 * @returns the latest result, null while none has arrived or the backend could not be reached
 */
export function useTagCheck(input: () => TagPreviewInput | null) {
    const client = createClient(() => {})
    const {locale} = useI18n()
    const checked = ref<TagPreview | null>(null)
    let latest = 0

    const run = useDebounceFn(async (value: TagPreviewInput, request: number) => {
        try {
            const {data} = await client.post<TagPreview>('/api/v1/preview', value, {params: {language: locale.value}})
            if (request === latest) checked.value = data
        } catch {
            if (request === latest) checked.value = null
        }
    }, 400)

    watch(input, (value, previous) => {
        const request = ++latest
        if (value?.type !== previous?.type) checked.value = null
        if (!value) {
            checked.value = null
            return
        }
        void run(value, request)
    }, {immediate: true, deep: true})

    return {checked}
}
