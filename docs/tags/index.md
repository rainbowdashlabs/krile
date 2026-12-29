# Tags

Tags are always markdown files ending with `.md`.
To create a new tag simply add a new markdown file to the repository directory.
A tag file consists of two different parts.

## Meta

The [meta](meta.md) is located at the top of the file.
It is optional, but allows some deeper configuration of a tag.

## Content

Krile has four different types of tags:

- [Markdown](markdown.md)
- [Paginated Markdown](paginated.md)
- [Embedded](embed.md)
- [Components](components.md)

A markdown tag can also be shown as a [card](card.md), with an accent colour, a gallery and a thumbnail, as a
[step-by-step tutorial](steps.md), or with [variants](variants.md) to pick from.

The [tag editor](../web.md#tag-editor) of the web interface writes every type with a preview, and copies the finished
file to put into your repository.
