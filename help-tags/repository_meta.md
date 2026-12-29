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
```

An explanation for those is on the next page

<new_page>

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

- `public`: appears in the [discovery](https://docs.chojo.dev/krile/features/discovery), and every server can import
  it. To appear there it also needs a name, a description and a language.
- `unlisted`: does not appear in the discovery. Every server can still import it through its identifier or URL.
- `private`: does not appear in the discovery, and its web page shows only to its owners. Only a server where one of
  its owners is an administrator can import it; Krile refuses it for any other server as if it did not exist.

The older `public: true` still works and stands for `public`, and `public: false` for `unlisted`.

### language

**type:** `text`

Set the language of the repo.
Please use a [ISO 639-1](https://en.wikipedia.org/wiki/List_of_ISO_639-1_codes) code like `en`, `fr` or `de`

### directory

**type:** `text`

Change the directory where the tags are located
Default is root
This allows you to include your tags in your project instead of an extra repository.
If this is a [sub repository](https://docs.chojo.dev/krile/repositories/create#setting-up-a-sub-repository) the path needs to be relative to the repository directory.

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

This changes if files in subdirectories of [`directory`](https://docs.chojo.dev/krile/repositories/meta#directory) are processed.
The default is `false`.

### accent

**type:** `text`

The accent colour of every [card](https://docs.chojo.dev/krile/tags/card) of the repository that sets none of its own,
written as `#rrggbb`.
