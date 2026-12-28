/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {showToast} from '@rainbowdashlabs/rainbow-ui'
import {type FieldErrors, fieldLabelKey, formFailure} from '~/util/krile'

/**
 * The broken rules of a form and the handling of a refused save: broken rules are marked at the fields, and whatever
 * the form can not mark is shown as a toast.
 *
 * @returns the broken rules, a reset and the handler of a failure
 */
export function useFormFailure() {
    const {t} = useI18n()
    const errors = ref<FieldErrors>({})

    function reset() {
        errors.value = {}
    }

    function fail(failure: unknown, shown?: (field: string) => boolean) {
        const outcome = formFailure(failure, shown, field => {
            const key = fieldLabelKey(field)
            return key ? t(key) : field
        })
        errors.value = outcome.fields
        if (outcome.text) showToast(t(outcome.text.key, outcome.text.values ?? {}), 'error')
    }

    return {errors, reset, fail}
}
