---
sidebar_position: 8
sidebar_label: Variants
---

# Variant Tag

A variant tag is a [card](card.md) with several versions of its text, such as one per operating system.
A menu below the card switches between them.

```md
Download the installer for your system.

<variant name="Windows">
Run `krile-setup.exe` and follow the steps.
</variant>

<variant name="Linux">
Run `curl -fsSL https://example.com/install.sh | sh`.
</variant>
```

## Writing variants

- Each variant starts with a line `<variant name="…">` and ends with a line `</variant>`.
  Both markers stand on lines of their own.
- The text above the first variant is the introduction, shown above every variant.
- Below a variant only blank lines or further variants may follow.
- Markers inside code blocks are text, so a tag can show the marker syntax as an example.

The menu shows the first variant first.
[`default`](meta.md#default) in the meta picks another one by its name.

## Who switches

The person who called the tag switches the message in place.
Anyone else gets the variant they picked in a reply only they see, with the menu to switch further.
The menu keeps working after the bot restarts.

## Rules

- Up to 25 variants.
- Every variant needs a name of up to 100 characters, and no two variants share a name, ignoring case.
- No variant can be empty.
- Variants can not be nested.
- A variant tag can not be split with `<new_page>`, and it can not have [steps](steps.md).
- The introduction and each variant together have to fit one page of 3800 characters.

A variant tag that breaks one of these rules stops the import with an error.
For a broken marker, the error shows the line of the content it is on.

[Example](https://github.com/rainbowdashlabs/krile/blob/main/tags/variants_tag.md)
