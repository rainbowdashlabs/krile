---
sidebar_position: 4
sidebar_label: Update
---

# Update a repository

Repositories are checked regularly for updates.
If a change is detected the tags will be updated.
Deleted tags will be removed and new tags added.
If you don't want to wait until it is checked again you can use `/repository update` to queue the update of a repository right away.

Owners of a repository can also let their CI request an update after every push with an [API token](api.md).

A [repository on Krile](krile.md) is always current: every save takes effect at once, so it is never updated.
