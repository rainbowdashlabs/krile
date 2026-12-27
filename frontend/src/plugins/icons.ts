/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {library} from '@fortawesome/fontawesome-svg-core'
import {faBook, faCodeBranch, faCompass, faGear, faRightToBracket, faServer} from '@fortawesome/free-solid-svg-icons'

/**
 * Registers the icons the web interface draws beyond those of the kit.
 */
export default defineNuxtPlugin(() => {
    library.add(faBook, faCodeBranch, faCompass, faGear, faRightToBracket, faServer)
})
