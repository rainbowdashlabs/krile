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

The easiest way to write one is the [tag editor](https://docs.chojo.dev/krile/web#tag-editor) of the web interface.
It builds the embeds as blocks, shows them as Discord does, and copies the finished tag file.

[Example](https://github.com/rainbowdashlabs/krile/blob/main/tags/embed_tag.md)

## Limitations

- All embeds together can not exceed 6000 characters.
- You can not use pagination
- You can not add more than 10 embeds.

