---
sidebar_position: 3.5
sidebar_label: Web interface
---

# Web interface

Krile has a web interface next to its commands.
Anyone can browse repositories and tags there.
After logging in with Discord, you also manage your servers and your repositories there.

## Browsing

**Discover** lists the public repositories and their tags, the most viewed first.
Filter by category and language, and for repositories by platform and user.

The page of a repository shows its description, owners, categories and tags.
Its address contains the identifier, for example `/repositories/github/user/repo`.
Only [public](repositories/meta.md#visibility) repositories appear in Discover.
The page of an unlisted repository opens for anyone who knows its address.
The page of a private repository opens only for its owners, after they log in.

## Tag editor

**Editor** in the header opens the tag editor for tags kept in git.
It needs no login and saves nothing.
It has the editors and previews of [repositories on Krile](repositories/krile.md#tags): text with its pages, and
[embed](tags/embed.md) and [components](tags/components.md) tags as blocks or JSON, checked against the rules of the
import while you write.
Text tags have the fields of a [card](tags/card.md), and the preview shows the cards as the bot builds them.

**Tag file** below shows the finished file, its [meta](tags/meta.md) followed by the content.
**Copy file** copies it, to save under its id in the tag directory of your repository.
The editor marks what the import would drop or refuse, such as a line of only `---` in the content.

The page of a tag from git offers **Open in editor**, which opens that tag as Krile shows it.
Krile keeps the finished pages of a text tag, not the file they came from, so such a tag opens with its markdown
already enhanced and with `enhanceMarkdown: false`.
A card keeps its look, and a tag with variants opens with its introduction and the markers of its variants.

## Logging in

**Log in with Discord** opens Discord's authorization page.
Krile asks only for your profile and your list of servers, never your e-mail address.
The [privacy policy](privacy.md) lists what Krile stores about a login and when it is deleted.

## My servers

**My servers** lists the servers where you have the **Administrator** permission.
A server without Krile shows a button to add it.
Krile checks your permission with Discord again before each change, so a removed permission takes effect at once.

For each server you manage:

- **Repositories:** the repositories the server takes its tags from.
  Add one by its link or identifier and follow the import step by step.
  Drag the repositories into order: when two repositories have a tag with the same name, `/tag` shows the one higher
  up.
  Request an update or remove a repository from the server.
  An update can be requested again once the cooldown has passed.
- **Update reports:** the channel Krile [reports](repositories/reports.md) failing updates to.
  Krile needs to send messages and embed links there.
- **Usage:** the most used tags of the server and a search over all of them.

This is the same as `/repository` on Discord.

## My repositories

**My repositories** lists the repositories you are an [owner](repositories/ownership.md) of, failing ones first.
For each one, it shows:

- whether its updates work, and the error when they do not,
- when Krile last checked it and which branch and commit it serves,
- how many servers use it,
- where its update reports go, or why they do not arrive.

From there you request an update, create or revoke the token for the [update API](repositories/api.md), and delete
the repository.
Krile keeps only a hash of the token, so it shows the token once, right after creating it.
Deleting a repository removes it with its tags from every server that uses it.
The confirmation shows how many servers that are.
The card of a [repository on Krile](repositories/krile.md) shows **Edit** in place of the update and token actions.

This is the same as `/repo-owner` on Discord.

## Repositories on Krile

**New repository** under **My repositories** creates a repository that lives on Krile instead of in git.
Its editor holds its settings, owners and tags, the proposals of other users and a download of its tags as git files.
All of it is on [Repositories on Krile](repositories/krile.md).

**My proposals** lists the changes you [proposed](repositories/krile.md#proposals) to repositories on Krile.

## Instance

Owners of the bot, as set in its configuration, see **Instance**: the totals of the instance and every repository, public or not, failing ones
first.
They search the repositories, update one without the cooldown, and delete any of them.
