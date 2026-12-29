---
sidebar_position: 6
sidebar_label: Card
---

# Card Tag

A card shows a [markdown tag](markdown.md) inside a Discord container instead of a plain message.
You keep writing markdown; a few [meta](meta.md) keys decide how the card looks.

```yaml
---
layout: card
accent: "#7f5af0"
images:
  - https://example.com/one.png
  - url: https://example.com/two.png
    description: The settings page
thumbnail: https://example.com/logo.png
---
```

## Turning a tag into a card

Set `layout: card`.
Every card feature turns a tag into a card on its own, so you only need `layout: card` for a card without any of them:

- [`accent`](meta.md#accent)
- [`images`](meta.md#images)
- [`thumbnail`](meta.md#thumbnail)
- [`steps`](steps.md)
- [variants](variants.md) in the content

A tag without any of them stays a plain message, so existing tags keep their look.
`layout: plain` together with one of these features stops the import with an error.
Only text tags can be cards.

## What a card shows

- The text of the page, with the thumbnail beside it on every page.
- The gallery below the text, on the first page only.
- A small footer with the repository of the tag.
- The info and delete buttons inside the card.

The page buttons and the menu of [related tags](meta.md#related) sit below the card.

A card page holds up to 3800 characters, where a plain message holds 2000.
Longer cards are split into pages like a [paginated tag](paginated.md).

## The accent colour

`accent` colours the bar at the side of the card, written as `#rrggbb`.
An [`accent` in the krile.yml](../repositories/meta.md#accent) sets the colour of every card of the repository that sets none
itself.

## Images

`images` holds up to 10 images, each an `https` address or an object with `url` and `description`.
The description is read out in place of the image.
On a card, the single [`image`](meta.md#image) key becomes a gallery of one image.
A card can set `image` or `images`, not both.

## Limits

Discord takes at most 40 components and 4000 characters of text in one message.
The import builds every page of a card the way the bot sends it and checks both limits, so a tag that imports can always
be shown.
A card that breaks a limit stops the import with an error.

[Example](https://github.com/rainbowdashlabs/krile/blob/main/tags/card_tag.md)
