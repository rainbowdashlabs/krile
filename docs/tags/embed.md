---
sidebar_position: 4
sidebar_label: Embed
---

# Embed Tag

An embed tag uses a json object to build an embed.
To use an embed tag you need to first set the tag type inside your tag meta to `EMBED`.

```yaml
---
type: EMBED
---
{
  "content": "Cool message",
  "embeds": [...]
}
```

The easiest way to write one is the [tag editor](../web.md#tag-editor) of the web interface.
It builds the embeds as blocks, shows them as Discord does, and copies the finished tag file.
JSON from an external embed builder can be pasted into its JSON view as well.

[Example](https://github.com/rainbowdashlabs/krile/blob/main/tags/embed_tag.md)

## Limitations

Discord refuses a message that breaks these limits.
The editors of the web interface mark them while you write.

- All embeds together can not exceed 6000 characters.
- You can not use pagination
- You can not add more than 10 embeds.
- The message content can not exceed 2000 characters.

An embed tag that breaks one of these limits stops the import with an error, so it never fails when someone uses it.
An embed tag without any content or embed stops the import as well.

For messages that need more than embeds offer, use a [components tag](components.md).

