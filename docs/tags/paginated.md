---
sidebar_position: 3
sidebar_label: Paginated
---

# Paginated Tag

If your [Markdown tag](markdown.md) reaches 2000 characters is will become a paginated tag.
Those tags automatically split up the content into chunks not larger than 2000 characters.
You can control the split yourself by adding a page marker with `<new_page>` to your file.
The bot will first split pages on those markers and afterward in smaller chunks if it is still required.
A [card](card.md) holds up to 3800 characters on a page before it is split.

Below a paginated tag, the buttons ◀️ and ▶️ turn the pages.
The button between them shows the current page and the number of pages, for example `2/5`.

[Example](https://github.com/rainbowdashlabs/krile/blob/main/tags/long%20tag.md)
