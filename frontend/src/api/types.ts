/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */
import type {components} from './schema'

/**
 * The logged-in user.
 */
export type Me = components['schemas']['Me']

/**
 * The links of the footer.
 */
export type FooterLinks = components['schemas']['FooterLinks']

/**
 * A repository in a list.
 */
export type RepositoryEntry = components['schemas']['RepositoryEntry']

/**
 * One page of a repository search.
 */
export type RepositoryPage = components['schemas']['RepositoryPage']

/**
 * The repositories the start page shows.
 */
export type Featured = components['schemas']['Featured']

/**
 * One repository with its owners and links.
 */
export type RepositoryDetail = components['schemas']['RepositoryDetail']

/**
 * A tag in a list.
 */
export type TagEntry = components['schemas']['TagEntry']

/**
 * One page of a tag search.
 */
export type TagPage = components['schemas']['TagPage']

/**
 * One tag with its pages and metadata.
 */
export type TagDetail = components['schemas']['TagDetail']

/**
 * A refused request, with its stable code.
 */
export type ApiError = components['schemas']['ApiError']

/**
 * A guild the user administrates, with an invite where Krile is missing.
 */
export type GuildEntry = components['schemas']['GuildEntry']

/**
 * A guild with its channels and report channel.
 */
export type GuildDetail = components['schemas']['GuildDetail']

/**
 * A repository of a guild, with its priority and update state.
 */
export type ManagedRepository = components['schemas']['ManagedRepository']

/**
 * A step of adding a repository.
 */
export type ImportStep = components['schemas']['ImportStep']

/**
 * One line of the progress of adding a repository.
 */
export type ImportLine = components['schemas']['ImportLine']

/**
 * A tag a guild uses, with its views there.
 */
export type UsedTagEntry = components['schemas']['UsedTagEntry']

/**
 * A tag name or alias of a guild, and whether `/tag` serves it.
 */
export type GuildTagEntry = components['schemas']['GuildTagEntry']

/**
 * A repository as its owner sees it.
 */
export type OwnedRepository = components['schemas']['OwnedRepository']

/**
 * The guild a repository reports update problems to.
 */
export type ReportGuild = components['schemas']['ReportGuild']

/**
 * A token for update requests, shown once after it was created.
 */
export type CreatedToken = components['schemas']['CreatedToken']

/**
 * The totals of the instance, for the bot owners.
 */
export type AdminOverview = components['schemas']['Overview']

/**
 * A repository of the instance as the bot owners see it.
 */
export type AdminRepository = components['schemas']['AdminRepository']

/**
 * One page of the repositories of the instance.
 */
export type AdminRepositoryPage = components['schemas']['AdminRepositoryPage']

/**
 * Who may find a Krile repository: everyone in the lists, everyone with its address, or only its owners.
 */
export type Visibility = components['schemas']['Visibility']

/**
 * Whether a tag is markdown text or an embed message.
 */
export type TagType = components['schemas']['TagType']

/**
 * A Discord user as Krile shows them, with name and avatar.
 */
export type DiscordUser = components['schemas']['Owner']

/**
 * The settings of a repository on Krile, as its owners edit them.
 */
export type KrileRepositorySettings = components['schemas']['KrileRepositorySettings']

/**
 * A repository on Krile with its settings.
 */
export type KrileRepository = components['schemas']['KrileRepository']

/**
 * A repository on Krile to create.
 */
export type NewKrileRepository = components['schemas']['NewKrileRepository']

/**
 * A tag on Krile as the editor edits it.
 */
export type KrileTagInput = components['schemas']['KrileTagInput']

/**
 * A tag on Krile at one of its revisions.
 */
export type KrileTagState = components['schemas']['KrileTagState']

/**
 * A tag on Krile in the list of its repository, at its latest revision.
 */
export type KrileTagEntry = components['schemas']['KrileTagEntry']

/**
 * A revision of a tag on Krile.
 */
export type KrileTagRevision = components['schemas']['KrileTagRevision']

/**
 * A checked tag as Discord would show it.
 */
export type KrileTagPreview = components['schemas']['KrileTagPreview']

/**
 * What a proposal does to its tag.
 */
export type ProposalKind = components['schemas']['ProposalKind']

/**
 * Where a proposal stands.
 */
export type ProposalStatus = components['schemas']['ProposalStatus']

/**
 * A proposed change to a tag of a repository on Krile, as its author sends it.
 */
export type ProposalInput = components['schemas']['ProposalInput']

/**
 * A proposal in a list.
 */
export type ProposalEntry = components['schemas']['ProposalEntry']

/**
 * A proposal with what its owners compare it against.
 */
export type ProposalReview = components['schemas']['ProposalReview']

/**
 * The content of a tag to check without saving it.
 */
export type TagPreviewInput = components['schemas']['TagPreviewInput']

/**
 * A tag's content as Krile sends it, with the rules it breaks.
 */
export type TagPreview = components['schemas']['TagPreview']

/**
 * One image of the gallery of a card.
 */
export type GalleryImage = components['schemas']['GalleryImage']

/**
 * The cards of a text tag shown as a card, as Components V2 JSON, with its variants.
 */
export type Cards = components['schemas']['Cards']

/**
 * One variant of a tag, below its introduction.
 */
export type TagVariant = components['schemas']['TagVariant']
