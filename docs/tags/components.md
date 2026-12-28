---
sidebar_position: 5
sidebar_label: Components
---

# Components Tag

A components tag is a message built from Discord's Components V2: containers, texts, sections, images and link
buttons.
Set the tag type in the tag meta to `COMPONENTS`, and write the components as a JSON list after the meta.

```yaml
---
type: COMPONENTS
---
[
  {
    "type": 17,
    "components": [
      {"type": 10, "content": "## Install\nRun the installer and follow its steps."}
    ]
  }
]
```

The easiest way to write one is the [tag editor](../web.md#tag-editor) of the web interface.
It builds the components as blocks, shows them as Discord does, and copies the finished tag file.

[Example](https://github.com/rainbowdashlabs/krile/blob/main/tags/components_tag.md)

## Components

| Component    | Type | Holds                                                        |
|--------------|------|--------------------------------------------------------------|
| Container    | 17   | Texts, sections, galleries, separators and rows, with a color |
| Text display | 10   | Markdown text                                                |
| Section      | 9    | Up to three texts with a thumbnail or a link button beside them |
| Thumbnail    | 11   | One image, beside the texts of a section                     |
| Media gallery | 12  | Up to ten images                                             |
| Separator    | 14   | Space between components, with or without a line             |
| Action row   | 1    | Up to five link buttons                                      |
| Button       | 2    | A link button (style `5`) that opens an address              |

Images are addresses. Krile stores no files.
Buttons that send something to the bot, select menus and files are refused, because Krile has nothing to answer
them with.

## Limitations

- A message holds at most 40 components, nested ones included.
  Krile adds its own row of buttons below every tag, which takes 3, so a tag can use 37.
  With [related tags](meta.md#related), the menu of related tags takes 2 more, which leaves 35.
- All text displays together can not exceed 4000 characters.
- A section holds at most three texts, a row at most five buttons, and a gallery at most ten images.
- You can not use pagination.

A tag that breaks one of these rules stops the import with an error.
With a [report channel](../repositories/reports.md), Krile reports the error there.
