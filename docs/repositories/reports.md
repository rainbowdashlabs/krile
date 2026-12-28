---
sidebar_position: 6
sidebar_label: Reports
---

# Update reports

Krile can post a message in your server when one of your repositories can no longer be updated, and again when updates
work again.

Two things have to be set:

1. The `krile.yml` of the repository sets your server as its [`guild`](meta.md#guild).
2. Your server picks a channel with `/repository reports channel`.

A repository cannot send reports to a server that did not pick a channel, and a server only gets reports of
repositories that set it as their guild.

## Pick the channel

Server administrators use:

- `/repository reports channel <channel>` to post reports into a channel.
- `/repository reports disable` to stop the reports.

Krile needs the permissions to send messages and embed links in that channel.
Without them the channel is refused.

## What is reported

Krile reports changes, not every check:

- An update fails after the previous one worked. The report contains the error and the last imported commit.
- An update fails with a different error than before.
- An update works again after failing.

An update that fails with the same error as last time is not reported again.

Krile also reports [related tags](../tags/meta.md#related) it had to leave out during an import or update.

For a [repository on Krile](krile.md), whose server is set in its editor, the channel gets each new
[proposal](krile.md#proposals) instead, with a link to its review.
Such a repository has no updates that could fail.
