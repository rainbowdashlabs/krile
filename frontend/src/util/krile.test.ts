/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {AxiosError, AxiosHeaders} from 'axios'
import {describe, expect, it} from 'vitest'
import {
    errorsBelow, fieldErrorsOf, fieldLabelKey, fieldRuleKey, formFailure, isKrileIdentifier, listError, newTag, pageCountKey,
    settingsFieldShown, tagFieldShown, tagPatch,
} from './krile'

function refusal(data: unknown): AxiosError {
    const headers = new AxiosHeaders()
    return new AxiosError('refused', 'ERR_BAD_REQUEST', undefined, undefined, {
        status: 400, statusText: 'Bad Request', headers, config: {headers}, data,
    })
}

describe('krile', () => {
    it('distinguishes repositories on Krile from Git ones by their identifier', () => {
        expect(isKrileIdentifier('krile:docs/faq')).toBe(true)
        expect(isKrileIdentifier('github:krile/docs')).toBe(false)
    })

    it('reads the broken rules of a refused save', () => {
        expect(fieldErrorsOf(refusal({code: 'invalid-fields', fields: {name: 'required'}}))).toEqual({name: 'required'})
        expect(fieldErrorsOf(refusal({code: 'not-found'}))).toBeNull()
        expect(fieldErrorsOf(new Error('down'))).toBeNull()
    })

    it('picks the rules below a path', () => {
        expect(errorsBelow({'settings.name': 'too-long', namespace: 'taken'}, 'settings.')).toEqual({name: 'too-long'})
    })

    it('names a text key for every rule, and a general one for unknown rules', () => {
        expect(fieldRuleKey('unknown-tag')).toBe('krile.field.unknownTag')
        expect(fieldRuleKey('required')).toBe('krile.field.required')
        expect(fieldRuleKey('something-new')).toBe('krile.field.invalid')
    })

    it('finds the first broken rule of a list or its entries', () => {
        expect(listError({related: 'too-many', 'related.0': 'self'}, 'related')).toEqual({rule: 'too-many', entry: null})
        expect(listError({'related.3': 'duplicate', 'related.1': 'self'}, 'related')).toEqual({rule: 'self', entry: 1})
        expect(listError({name: 'required'}, 'related')).toBeNull()
    })

    it('compares two revisions line by line', () => {
        const first = {...newTag(), id: 'install', name: 'Install', content: 'First'}
        const second = {...first, aliases: ['setup'], content: 'Second'}

        const patch = tagPatch(first, second)

        expect(patch).toContain('-aliases: -')
        expect(patch).toContain('+aliases: setup')
        expect(patch).toContain('-First')
        expect(patch).toContain('+Second')
        expect(tagPatch(null, first)).toContain('+name: Install')
    })

    it('marks broken rules at shown fields and names the others in a text', () => {
        const failure = refusal({code: 'invalid-fields', fields: {name: 'required', image: 'not-https'}})

        expect(formFailure(failure, tagFieldShown('TEXT'))).toEqual({fields: {name: 'required', image: 'not-https'}, text: null})
        expect(formFailure(failure, tagFieldShown('EMBED')).text).toEqual({key: 'krile.field.notShown', values: {fields: 'image'}})
        expect(formFailure(refusal({code: 'not-found'}))).toEqual({fields: {}, text: {key: 'manage.refusal.notFound'}})
    })

    it('names hidden fields by their labels where they have one', () => {
        const failure = refusal({code: 'invalid-fields', fields: {'settings.owners.0': 'invalid-format', 'settings.owners.1': 'duplicate'}})

        expect(fieldLabelKey('settings.owners.0')).toBe('krile.owners.title')
        expect(fieldLabelKey('image')).toBe('krile.tag.image')
        expect(fieldLabelKey('namespace')).toBeNull()
        expect(formFailure(failure, () => false, () => 'Owners').text?.values).toEqual({fields: 'Owners'})
    })

    it('knows which fields the settings form shows', () => {
        expect(settingsFieldShown('settings.')('settings.invite')).toBe(true)
        expect(settingsFieldShown('settings.')('settings.owners.0')).toBe(false)
        expect(settingsFieldShown('', true)('owners.0')).toBe(true)
        expect(settingsFieldShown('settings.')('namespace')).toBe(false)
    })

    it('picks the text for one page or several', () => {
        expect(pageCountKey(1)).toBe('krile.tag.pageOne')
        expect(pageCountKey(3)).toBe('krile.tag.pageMany')
    })
})
