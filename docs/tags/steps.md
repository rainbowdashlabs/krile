---
sidebar_position: 7
sidebar_label: Steps
---

# Step-by-Step Tag

A step tag is a [card](card.md) whose pages are the steps of a tutorial.
Set `steps: true` and split the steps with a line holding only `<new_page>`.

```md
---
steps: true
---
## Install Java

Download Java 25 and install it.
<new_page>
## Download the plugin

Get the latest release and put it into your plugins folder.
```

## What a step tag shows

The footer shows a progress bar, the step and the title of the step, with the repository of the tag on a line below:

```text
▰▰▱▱▱ Step 2 of 5 · Download the plugin
```

The title is the first heading of the step.
Headings inside code blocks do not count, so a shell comment like `# install java` is never taken for one.
A title longer than 80 characters is cut short.
A step without a heading shows only the bar and the step.

Below the card the buttons ◀️ Back and ▶️ Next move through the steps.
The steps do not wrap around, so Back is off on the first step.
On the last step, ✔️ Done takes the place of Next and removes the step buttons.
Only the person who called the tag moves through its steps.

## Rules

- A step tag needs at least two steps.
- No step can be empty, a step after a last `<new_page>` included.
- Each step has to fit one page of 3800 characters.
  A longer step is not split for you; split it with `<new_page>` yourself.
- A tag has either steps or [variants](variants.md), not both.

A step tag that breaks one of these rules stops the import with an error.

[Example](https://github.com/rainbowdashlabs/krile/blob/main/tags/steps_tag.md)
