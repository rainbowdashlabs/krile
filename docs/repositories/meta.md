---
sidebar_position: 1
sidebar_label: Meta
---

# Repository Meta

The repository meta allows you to add additional data to your repository.
It also allows to control the import process to some extent.

```yaml
name: "My repository"
description: "Cool repository"
category: ["tips", "java", "discord"]
visibility: public
language: en
directory: tags
include: ["included_tag"]
exclude: ["excluded_tag"]
deep: true
owners: [123456789012345678]
guild: 987654321098765432
invite: https://discord.gg/abcdef
docs: ["docs"]
accent: "#7f5af0"
```

## Options

### name

**type:** `text`

A pretty name for your repository. If not set the repository identifier will be used instead.

### description

**type:** `text`

A meaningful description what people can expect to find in this repository.

### category

**type:** `text list`

A list of categories of the tags this repository contains

### visibility

**type:** `public`, `unlisted` or `private`

**default:** `unlisted`

Who finds and imports your repository.

- `public`: the repository appears in the [discovery](../features/discovery.md), and every server can import it.
  To appear there it also needs a name, a description and a language.
- `unlisted`: the repository does not appear in the discovery. Every server can still import it through its
  identifier or URL.
- `private`: the repository does not appear in the discovery, and its page on the web is shown only to its
  [owners](#owners). Only a server where one of its owners is an administrator can import it. Krile refuses it for
  any other server as if the repository did not exist.

The older `public: true` still works and stands for `public`, and `public: false` for `unlisted`. When both keys are
set, `visibility` is used.

### language

**type:** `text`

Set the language of the repo.
Please use a [ISO 639-1](https://en.wikipedia.org/wiki/List_of_ISO_639-1_codes) code like `en`, `fr` or `de`

### directory

**type:** `text`

Change the directory where the tags are located
Default is root
This allows you to include your tags in your project instead of an extra repository.
If this is a [sub repository](create.md#setting-up-a-sub-repository) the path needs to be relative to the repository directory.

### include

**type:** `text list`

This is a list of included tags from the defined directory.
You may only set include or exclude

### exclude

**type:** `text list`

This is a list of excluded tags from the defined directory.
You may only set include or exclude

### deep

**type:** `boolean`

This changes if files in subdirectories of [`directory`](#directory) are processed.
The default is `false`.

### owners

**type:** `number list`

The Discord user ids of the people who own this repository.
Owners can [delete](ownership.md#delete-a-repository) the repository and create [API tokens](api.md) for it.
You can list up to 25 owners.

To copy a user id, turn on the developer mode in the Discord settings and right-click the user.

### guild

**type:** `number`

The id of the Discord server responsible for this repository.
That server can receive [reports](reports.md) when the repository can no longer be updated.

### invite

**type:** `text`

An invite to your Discord server, shown in the repository info.
It has to be a Discord invite link starting with `https://`, like `https://discord.gg/abcdef` or
`https://discord.com/invite/abcdef`.
Other links stop the import with an error.

### docs

**type:** `text list`

Directories of documentation files that contain [tags in documentation](docs-annotations.md).
The paths are relative to the root of the repository, or to the directory of a [sub repository](create.md#setting-up-a-sub-repository).

### accent

**type:** `text`

The accent colour of every [card](../tags/card.md) of this repository that sets no [accent](../tags/meta.md#accent) of
its own, written as `#rrggbb`.
It does not turn plain tags into cards.
An invalid colour stops the import with an error.
