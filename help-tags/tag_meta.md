# Tag Meta

The tag meta is at the top of the file.
It is optional, but provides further configuration of a tag.
It starts and end with `---`.

After that the [content](https://docs.chojo.dev/krile/tags#content) follows.
If you do not set a meta you can directly start with the content.

A complete meta looks like this:

```yaml
---
id: my tag
tag: my cool tag
alias: ["my tag", "another tag"]
category: ["tutorial", "tags"]
image: https://krile.dev/my_image.png
type: TEXT
---
```

An explanation of the options can be found on the next page.

<new_page>

## Options

### id

**type:** `text`  
**default:** file name without .md

Change the tag id.
By default, the tag id will be the file name without .md
Setting the id here is helpful if you rename the file, but want to stick with the id.
It is not recommended to override this when using the deep option in the `krile.yaml`.
The id is used for e.g. counting statistics.

### tag

**type:** `text`  
**default:** id

The actual tag name.
By default, this will be the id

### alias

**type:** `text list`

A list of aliases this tag will be displayed.
Aliases have a lower priority than the actual tag name.
When a conflict arises the tag using the name directly takes precedence.

### category

**type:** `text list`

The categories of the tag.
This populates the search for tags and is also used in the discovery feature.

### image

**type:** `text`

An image url which should be displayed for the tag.
This has no effect on embed and components tags.
Set the image in the embed, or use a thumbnail or gallery of a components tag.

### type

**type:** `TEXT, EMBED, COMPONENTS`  
**default:** `TEXT`

The type of the tag's content.
Markdown and paginated tags are both of type `TEXT`, which is the default value.
Embed tags hold embeds as JSON, and components tags hold Components V2 as JSON.

<new_page>

## Card options

These options show a text tag as a [card](https://docs.chojo.dev/krile/tags/card).
`accent`, `images`, `thumbnail`, `steps` and variants in the content make a tag a card on their own.
`default` only works on a tag with variants.

### layout

**type:** `card, plain`

`card` shows the tag as a card. `plain` together with a card option stops the import.

### accent

**type:** `text`

The colour of the card, written as `#rrggbb`.

### images

**type:** `list of text or objects`

Up to 10 `https` images below the text on the first page, each an address or an object with `url` and `description`.

### thumbnail

**type:** `text`

An `https` image beside the text on every page.

### steps

**type:** `boolean`

Makes the pages the [steps of a tutorial](https://docs.chojo.dev/krile/tags/steps).

### default

**type:** `text`

The [variant](https://docs.chojo.dev/krile/tags/variants) a variant tag shows first.

<new_page>

## JSON

Instead of using the yaml data format you can also use the json data format.

```json
{
  "$schema": "https://raw.githubusercontent.com/rainbowdashlabs/krile/main/.github/tag_schema.json",
  "id": "my tag",
  "tag": "my cool tag",
  "alias": [
    "my tag",
    "another tag"
  ],
  "category": [
    "tutorial",
    "tags"
  ],
  "image": "https://krile.dev/my_image.png",
  "type": "TEXT"
}
```

