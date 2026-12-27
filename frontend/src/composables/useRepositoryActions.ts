/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {showToast} from '@rainbowdashlabs/rainbow-ui'
import {refusalCodeOf, refusalTextKey} from '~/util/manage'

/**
 * Runs actions on repositories of a list: one repository at a time is busy, a refusal shows as a toast, and the list
 * loads again afterwards. Updates asked for in this visit stay marked as queued.
 *
 * @param reload loads the list again after each action
 * @returns the busy repository, the queued ones, and the runners
 */
export function useRepositoryActions(reload: () => Promise<unknown>) {
    const {t} = useI18n()
    const busy = ref<number | null>(null)
    const queued = ref(new Set<number>())

    async function run(id: number, action: () => Promise<void>) {
        busy.value = id
        try {
            await action()
        } catch (cause) {
            showToast(t(refusalTextKey(refusalCodeOf(cause))), 'error')
        } finally {
            busy.value = null
            await reload()
        }
    }

    function queueUpdate(id: number, request: () => Promise<unknown>) {
        return run(id, async () => {
            await request()
            queued.value = new Set(queued.value).add(id)
            showToast(t('manage.repositories.updateQueued'), 'success')
        })
    }

    return {busy, queued, run, queueUpdate}
}
