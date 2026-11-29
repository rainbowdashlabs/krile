---
sidebar_position: 8
sidebar_label: Tags in documentation
---

# Tags in documentation

Your documentation might already contain the text you want as a tag.
Instead of copying it into a tag file, you can mark the part in your documentation files.
Krile then reads it as a tag.

## Set the directories

List the directories of your documentation in the [`docs`](meta.md#docs) option of your `krile.yml`.

```yaml
docs: ["docs", "wiki/pages"]
```

Krile reads every `.md` file in these directories and their subdirectories.
Every listed directory has to exist, otherwise the import stops with an error.
The paths are relative to the root of the repository, or to the directory of a [sub repository](create.md#setting-up-a-sub-repository).
The options `directory`, `include`, `exclude` and `deep` do not affect them.

## Mark a tag

A tag starts with a `tag-start` comment and ends with a `tag-end` comment.
The start comment contains the [tag meta](../tags/meta.md).

```markdown
<!-- tag-start
tag: install
category: ["setup"]
-->
To install the plugin, put the jar into your plugins folder and restart the server.
<!-- tag-end -->
```

The text between the two comments becomes the tag.
Readers of your documentation do not see the comments.

The meta needs at least a `tag`.
The id of the tag is the `tag`, unless you set an `id` like in tag files.
All other options of the tag meta work as well, for example `alias`, `category` or `related`.

A short meta fits into one line:

```markdown
<!-- tag-start tag: faq -->
```

## Rules

- The tag text starts on the line after the start comment.
  Nothing may follow the closing `-->` on the same line.
- Blocks cannot be nested.
- Every block needs a `tag-end`, and every `tag-end` needs a `tag-start` before it.
- Tag ids and tag names may each be used only once in the repository, in tag files and documentation together.
- Blocks inside code blocks are read as well.
  To show the syntax in your documentation, put that example into a file outside the `docs` directories.

If one of these rules is broken, the import stops with an error.
The error contains the file and the line.

## Authors

The authors of the tag are the people who changed the lines of the block, as git records them.
