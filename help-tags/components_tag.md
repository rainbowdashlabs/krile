# Components Tag

A components tag is a message built from Discord's Components V2: containers, texts, sections, images and link
buttons.
To use a components tag, set the tag type inside your tag meta to `COMPONENTS` and write the components as JSON.

```yaml
---
type: COMPONENTS
---
[
  {"type": 10, "content": "## Install\nRun the installer and follow its steps."}
]
```

The easiest way to write one is the [tag editor](https://docs.chojo.dev/krile/web#tag-editor) of the web interface.

[Example](https://github.com/rainbowdashlabs/krile/blob/main/tags/components_tag.md)

## Limitations

- A tag can use 37 components, or 35 with related tags, nested ones included.
- All texts together can not exceed 4000 characters.
- Only link buttons. Buttons that send something to the bot, select menus and files are refused.
- You can not use pagination.

[More](https://docs.chojo.dev/krile/tags/components)
