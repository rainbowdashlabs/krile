---
sidebar_position: 1
sidebar_label: Meta
---

# Tag Meta

The tag meta is at the top of the file.
It is optional, but provides further configuration of a tag.
It starts and end with `---`.

After that the [content](index.md#content) follows.
If you do not set a meta you can directly start with the content.


## Options

A complete meta looks like this:

```yaml
---
id: my tag
tag: my cool tag
alias: ["my tag", "another tag"]
category: ["tutorial", "tags"]
image: https://krile.dev/my_image.png
type: TEXT
enhanceMarkdown: true
related: ["setup", "faq"]
---
```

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
[Markdown](markdown.md) and [paginated](paginated.md) tags are both of type `TEXT`, which is the default value.
[Embed](embed.md) tags hold embeds as JSON, and [components](components.md) tags hold Components V2 as JSON.

### enhanceMarkdown

**type:** `boolean`  
**default:** `true`

This will attempt to parse the GitHub markdown to a more pleasant discord markdown representation.
It results in a more compressed view for code blocks and also keeps them together.
Additionally, it restores the line break behavior of GitHub markdown, where an explicit linebreak has to be marked with two spaces or a backslash `\`.
A new paragraph is done with two new lines.

### related

**type:** `text list`

The ids of related tags from the same repository, in the order they should be offered.
Krile shows them in a menu below the tag.
Picking one shows that tag only to the person who picked it.

You can list up to 25 tags. More stop the import with an error.
Ids of tags that are not in the repository and the id of the tag itself are left out.
If your repository sets a [`guild`](../repositories/meta.md#guild) with a [report channel](../repositories/reports.md),
Krile reports the left out ids there.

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
  "type": "TEXT",
  "related": [
    "setup",
    "faq"
  ]
}
```

