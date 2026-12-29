/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import {library} from '@fortawesome/fontawesome-svg-core'
import {
    faArrowDown,
    faArrowUp,
    faArrowsRotate,
    faBook,
    faChartSimple,
    faClockRotateLeft,
    faCodeBranch,
    faCompass,
    faCopy,
    faDownload,
    faEye,
    faGear,
    faInbox,
    faKey,
    faPen,
    faPlus,
    faRightToBracket,
    faServer,
    faTag,
    faTrash,
    faUpRightFromSquare,
    faUsers,
} from '@fortawesome/free-solid-svg-icons'

/**
 * Registers the icons the web interface draws beyond those of the kit.
 */
export default defineNuxtPlugin(() => {
    library.add(
        faArrowDown,
        faArrowUp,
        faArrowsRotate,
        faBook,
        faChartSimple,
        faClockRotateLeft,
        faCodeBranch,
        faCompass,
        faCopy,
        faDownload,
        faEye,
        faGear,
        faInbox,
        faKey,
        faPen,
        faPlus,
        faRightToBracket,
        faServer,
        faTag,
        faTrash,
        faUpRightFromSquare,
        faUsers,
    )
})
