---
sidebar_position: 2.5
sidebar_label: On Krile
---

# Repositories on Krile

A repository does not need a git host.
You can create it on Krile's [web interface](../web.md) and write its tags there.
Servers import it like any other repository, and its tags work the same on Discord.

## Creating a repository

Log in, open **My repositories** and choose **New repository**.

- **Namespace:** lowercase letters, digits and dashes, 3 to 32 characters.
  The first repository in a namespace claims it: from then on, only an owner of one of its repositories can create
  another repository in it.
- **Repository name:** lowercase letters, digits and dashes, up to 64 characters.

Together they make the identifier, for example `krile:my-team/handbook`.
Servers [import](add.md#identifier) the repository with `/repository add identifier` and this identifier.

## Settings and owners

**Edit** on the card of the repository under **My repositories** opens its editor.
The editor holds the settings of a `krile.yml` that apply to a repository on Krile: display name, description,
categories, [visibility](meta.md#visibility), language, the [server](meta.md#guild) whose
[report channel](reports.md#pick-the-channel) gets new [proposals](#proposals), and an invite.
A repository on Krile is always current, so it needs no updates and no [API token](api.md).

Add owners by their Discord user id.
Every owner can change the settings, the owners and the tags.
If you remove yourself, you can no longer open the repository.

## Tags

The tag list of the editor shows every tag, deleted ones included, and has a search.
**New tag** opens the tag form:

- **Id:** lowercase letters, digits, `_` and `-`, up to 64 characters. It does not change after the tag is created.
- **Name**, **aliases** and **categories**, as in the [tag meta](../tags/meta.md).
- **Type:** text, [embed](../tags/embed.md) or [components](../tags/components.md). A text tag can have an image and
  turn off [enhanced markdown](../tags/meta.md#enhancemarkdown).
  Switching the type keeps what the other type can hold, and asks first when something would be dropped.
- **Related tags:** up to 25 tags of the same repository, offered in a menu below the tag.
- **Content:** the text of the tag, up to 25 pages. `<new_page>` starts a new [page](../tags/paginated.md).
  An embed or components tag is written as blocks, or as JSON in the **JSON** view of the same editor.
- **Card:** a text tag can be a [card](../tags/card.md) with an accent colour, a gallery, a thumbnail and
  [steps](../tags/steps.md). [Variants](../tags/variants.md) are written in the content with their markers; the form
  lists the variants it finds, to pick the one shown first.

The preview next to the form shows the tag as Discord would, with Krile's buttons below a components tag.
A card shows as the bot builds it, with its pages or steps to switch between, or its variants to pick from.
**Dark Discord** on the preview switches between Discord's light and dark look.
Each save adds a revision.
If someone else saved the tag after you opened it, saving is refused and the form offers to load their version.

The **history** of a tag lists its revisions, who saved them and what each one changed.
Restoring a revision saves it again as the newest revision.
Deleting a tag removes it from every server; restoring it from the history brings it back.

## Visibility

Visibility works as for repositories in git, see [visibility](meta.md#visibility).
It also decides who can propose changes: public and unlisted repositories take proposals, private ones take none.

## Proposals

Anyone logged in can propose a new tag, a change or a deletion to a public or unlisted repository on Krile.
The page of such a tag shows **Propose a change** and **Propose its deletion**, and the page of the repository shows
**Propose a new tag**.

- A change starts from the newest revision of the tag. You can add a message of up to 1000 characters for the owners.
- A tag id has at most one open proposal for a new tag.
- You keep at most 10 proposals open per repository.

**My proposals** lists what you proposed and where each proposal stands.
You can withdraw one while it is open, and a rejected one shows the reply of the owners.

The owners find the proposals under **Proposals** in the editor.
If the repository sets a server with a report channel, Krile posts each new proposal there, with a link to its review.
The review shows what the proposal changes and, if the tag was saved since, what it changes against the tag as it is
now.

- **Accept** saves the proposed tag as a new revision in the name of its author, or deletes the tag for a proposed
  deletion. Related tags deleted since are left out.
  If the tag was saved after the proposal was made, accepting replaces that newer revision, and the review shows a
  notice about it.
  Accepting is refused if the tag was saved again during the review, and the review reloads.
  A proposal can no longer be accepted once its tag is deleted, or once a proposed new tag's id is taken.
- **Reject** takes an optional message to the author.

## Moving to git

**Download as git files** in the editor downloads a zip with:

- a `krile.yml` with the settings of the repository,
- one markdown file per tag in `tags/`, with the [tag meta](../tags/meta.md) at the top.

Push these files to a git repository and [add](add.md) it to Krile to keep the tags in git from then on.
Deleted tags and the revisions of a tag are not part of the download, as git keeps its own history.
The owners, visibility and server of the repository are part of the `krile.yml`.

The git repository is a new repository with its own identifier, and the one on Krile stays as it is.
Servers need to add the git repository themselves.
Once they have moved, delete the repository on Krile under **My repositories** or with `/repo-owner delete`.

When Krile imports a tag file from git, a line that holds only `---` ends the content of the tag.
Check tags that contain such a line before you move them.
