---
sidebar_position: 2
sidebar_label: Tag commands
---

# Tag commands

Server administrators can turn a tag into its own slash command.
Instead of `/tag install`, your members then use `/install`.
Other roles can use `/repository` only if your server allows it under Server Settings > Integrations.

A tag command shows the tag exactly like `/tag` does, with its pages, buttons and related tags.

## Add a tag command

Use `/repository commands add <tag> [name]`.

- `tag` is the tag the command shows. Start typing to get suggestions.
- `name` is the name of the command. Without it, the command gets the name of the tag.
  A tag name with spaces, like `docs install`, then puts the command into a [group](#groups).

Each word of the name has to be a valid Discord command name: up to 32 lowercase letters, numbers, `-` and `_`.
If the tag name is not valid, choose a name yourself.

## Groups

A name with up to three words puts the command into a group.

```text
docs install
docs faq
docs setup linux
```

These names create the commands `/docs install`, `/docs faq` and `/docs setup linux`.
Tag commands that share the first word end up in the same group.

A name cannot be a command and a group at the same time.
If `/docs install` exists, you cannot add a command `/docs`, and the other way round.

## Remove and list tag commands

- `/repository commands remove <command>` removes a tag command. Start typing to get suggestions.
- `/repository commands list` lists the tag commands of your server and the tags they show.

## Limits

Discord allows 100 commands per server and 25 commands per group.
Groups count as one command towards the 100.

The first word of a name cannot be one of Krile's own commands, for example `tag`.

## When tags change

Tag commands follow their tags:

- When a tag changes, its command shows the new content.
- When a tag disappears from its repository, its command is removed.
- When you remove a repository from your server, the commands of its tags are removed.
