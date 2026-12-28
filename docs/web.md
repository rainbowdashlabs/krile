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

This is the same as `/repo-owner` on Discord.

## Moving a repository on Krile to git

The editor of a repository that lives on Krile has **Download as git files**.
It downloads a zip with a `krile.yml` of the repository's settings and one markdown file per tag in `tags/`, with
the tag's meta at the top.
Push these files to a git repository and add it to Krile to keep the tags in git from then on.
Deleted tags and the revisions of a tag are not part of the download.
A line that holds only `---` ends the content of a tag when it is imported from git, so check tags that use one.

## Proposals

A tag of a repository that lives on Krile shows **Propose a change** and **Propose its deletion** instead of a link
to Git, and the repository page shows **Propose a new tag**.
Anyone logged in can propose to a public or unlisted repository; a private one takes no proposals.
A change starts from the latest revision of the tag, and you can add a message for the owners.
You keep at most 10 proposals open per repository.

**My proposals** lists what you proposed and where each proposal stands.
You can withdraw one while it is open, and a rejected one shows the reply of the owners.

The owners find the proposals of their repository under **Proposals** in its editor.
Krile posts each new proposal into the report channel of the repository's server, with a link to its review.
The review shows what the proposal changes and, when the tag was saved since, what it changes against the tag as it
is now.
Accepting it saves the proposed tag as a new revision in the name of its author.
Rejecting it takes an optional message to the author.

## Instance

Owners of the bot, as set in its configuration, see **Instance**: the totals of the instance and every repository, public or not, failing ones
first.
They search the repositories, update one without the cooldown, and delete any of them.
